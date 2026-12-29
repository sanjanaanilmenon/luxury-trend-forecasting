package com.luxuryforecast.trend.content;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import com.jayway.jsonpath.JsonPath;
import com.luxuryforecast.trend.TestcontainersConfiguration;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** The whole run against a local stub of every source: fetch, store, count mentions, serve them. */
@Import({ TestcontainersConfiguration.class, ContentIngestionTests.Events.class })
@SpringBootTest(properties = { "app.content.rss.enabled=true", "app.content.wikimedia.enabled=true",
		"app.content.youtube.api-key=test-key", "app.content.reddit.client-id=id",
		"app.content.reddit.client-secret=secret", "app.content.reddit.subreddits=fashion",
		"app.content.youtube.max-searches-per-run=1", "app.content.max-content-length=50" })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContentIngestionTests {

	private static final Map<String, String> responses = new ConcurrentHashMap<>();

	private static final List<String> requests = new CopyOnWriteArrayList<>();

	private static volatile CountDownLatch gate = new CountDownLatch(0);

	private static final HttpServer stub = startStub();

	private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ContentIngestionService ingestion;

	@Autowired
	private Events events;

	@DynamicPropertySource
	static void stubUrls(DynamicPropertyRegistry registry) {
		for (String name : List.of("youtube.base-url", "reddit.base-url", "reddit.auth-url", "wikimedia.base-url")) {
			registry.add("app.content." + name, ContentIngestionTests::stubUrl);
		}
	}

	@AfterAll
	static void stopStub() {
		stub.stop(0);
	}

	/** Replaces the seeded feeds before anything runs, so the real ones are never requested. */
	@BeforeEach
	void reset() {
		for (String table : List.of("articles", "users", "brand_attention")) {
			this.jdbc.update("delete from " + table);
		}
		this.jdbc.update("delete from sources where type = 'RSS'");
		for (String feed : List.of("a", "broken", "c")) {
			this.jdbc.update("insert into sources (name, type, url) values (?, 'RSS', ?)", feed, stubUrl() + "/" + feed);
		}
		responses.clear();
		requests.clear();
		this.events.received.clear();
	}

	@Test
	void storesCleanDeduplicatedArticlesAndPublishesTheResult() {
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		responses.put("/a",
				feed(item("https://x.test/1?utm_source=rss", "Gucci opens", "&lt;p&gt;" + "word ".repeat(30), now),
						item("https://x.test/1#again", "Another title", "", now),
						item("javascript:alert(1)", "Bad link", "", now),
						item("https://x.test/old", "Too old", "", now.minus(Duration.ofDays(200))),
						item("https://x.test/future", "Embargoed", "", now.plus(Duration.ofDays(3)))));
		responses.put("/c", feed(item("https://y.test/1", "GUCCI opens!", "syndicated copy", now)));
		responses.put("/youtube/v3/search", """
				{"items":[{"id":{"videoId":"v"},"snippet":{"title":"Runway","description":"","publishedAt":"%s"}}]}"""
			.formatted(now));
		responses.put("/api/v1/access_token", "{\"access_token\":\"t\"}");
		responses.put("/r/fashion/new", """
				{"data":{"children":[{"data":{"permalink":"/r/fashion/9","title":"Post","created_utc":%d}}]}}"""
			.formatted(now.getEpochSecond()));

		this.ingestion.run();

		assertThat(this.jdbc.queryForList("select url from articles", String.class)).containsExactlyInAnyOrder(
				"https://x.test/1", "https://x.test/future", "https://www.youtube.com/watch?v=v",
				"https://www.reddit.com/r/fashion/9");
		assertThat(this.jdbc.queryForObject("select content from articles where url = 'https://x.test/1'", String.class))
			.startsWith("word word")
			.hasSizeLessThanOrEqualTo(50);
		assertThat(count("select count(*) from articles where published_at > now()")).isZero();
		assertThat(requests).contains("/broken").containsOnlyOnce("/youtube/v3/search");
		assertThat(this.events.received).containsExactly(new ContentIngestedEvent(4));

		this.ingestion.run();
		assertThat(count("select count(*) from articles")).isEqualTo(4);
		assertThat(this.events.received).last().isEqualTo(new ContentIngestedEvent(0));
	}

	@Test
	void deletesArticlesPastTheRetention() {
		insertArticle("old", TODAY.minusDays(130), TODAY.minusDays(130));
		insertArticle("undated", null, TODAY.minusDays(130));
		insertArticle("kept", TODAY.minusDays(100), TODAY.minusDays(100));
		this.ingestion.run();
		assertThat(this.jdbc.queryForList("select title from articles", String.class)).containsExactly("kept");
	}

	@Test
	void overlappingRunsAreRefused() {
		gate = new CountDownLatch(1);
		try {
			assertThat(JsonPath.<String>read(trigger(), "$.status")).isEqualTo("started");
			assertThat(JsonPath.<String>read(trigger(), "$.status")).isEqualTo("already running");
		}
		finally {
			gate.countDown();
		}
		await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(this.events.received).hasSize(1));
		await().atMost(Duration.ofSeconds(20))
			.untilAsserted(() -> assertThat(JsonPath.<String>read(trigger(), "$.status")).isEqualTo("started"));
		await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(this.events.received).hasSize(2));
	}

	@Test
	void addingACompetitorBackfillsFromStoredArticles() {
		insertArticle("Collection starts", TODAY.minusDays(20), TODAY.minusDays(20));
		insertArticle("Before collection, Gucci", TODAY.minusDays(30), TODAY.minusDays(20));
		for (int i = 0; i < 5; i++) {
			insertArticle("Gucci and gucci again " + i, TODAY.minusDays(2), TODAY.minusDays(2));
		}
		insertArticle("Gucci early", TODAY.minusDays(10), TODAY.minusDays(10));
		String token = register("backfill@example.com");
		int id = addCompetitor(token, "Gucci");

		String activity = awaitActivity(token, id, 21);

		assertThat(JsonPath.<String>read(activity, "$.activity[0].date")).isEqualTo(TODAY.minusDays(20).toString());
		assertThat(JsonPath.<Integer>read(activity, "$.activity[0].mentionCount")).isZero();
		assertThat(JsonPath.<Object>read(activity, "$.activity[0].zScore")).isNull();
		assertThat(JsonPath.<Integer>read(activity, "$.activity[10].mentionCount")).isEqualTo(1);
		assertThat(JsonPath.<Integer>read(activity, "$.activity[18].mentionCount")).isEqualTo(5);
		assertThat(JsonPath.<Boolean>read(activity, "$.activity[18].spike")).isTrue();
		assertThat(JsonPath.<Integer>read(activity, "$.activity[20].mentionCount")).isZero();
		assertThat(requests).noneMatch(r -> r.contains("Gucci"));
	}

	@Test
	void aRunCountsMentionsAndFetchesEachBrandOnce() {
		insertArticle("Collection starts", TODAY.minusDays(3), TODAY.minusDays(3));
		String alice = register("alice.content@example.com");
		String bob = register("bob.content@example.com");
		int alicesId = addCompetitor(alice, "Louis Vuitton");
		int bobsId = addCompetitor(bob, "louis vuitton");
		awaitActivity(alice, alicesId, 4);
		awaitActivity(bob, bobsId, 4);

		String page = "/api/rest_v1/metrics/pageviews/per-article/en.wikipedia/all-access/user/Louis_Vuitton/daily/";
		responses.put(page, "{\"items\":[{\"timestamp\":\"%s00\",\"views\":3000}]}"
			.formatted(DateTimeFormatter.BASIC_ISO_DATE.format(TODAY.minusDays(1))));
		responses.put("/a", feed(item("https://x.test/lv", "Louis Vuitton cruise", "", Instant.now())));
		trigger();

		for (Map.Entry<String, Integer> user : Map.of(alice, alicesId, bob, bobsId).entrySet()) {
			await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
				String activity = activity(user.getKey(), user.getValue());
				assertThat(JsonPath.<Integer>read(activity, "$.activity[3].mentionCount")).isEqualTo(1);
				assertThat(JsonPath.<Integer>read(activity, "$.activity[2].mentionCount")).isZero();
				assertThat(JsonPath.<Integer>read(activity, "$.activity[2].pageViews")).isEqualTo(3000);
				assertThat(JsonPath.<Object>read(activity, "$.activity[3].pageViews")).isNull();
			});
		}
		assertThat(requests).filteredOn(r -> r.startsWith(page)).hasSize(1);
	}

	@Test
	void recountKeepsDaysWhoseArticlesArePruned() {
		insertArticle("Collection starts", TODAY.minusDays(5), TODAY.minusDays(5));
		String token = register("history@example.com");
		int id = addCompetitor(token, "Prada");
		awaitActivity(token, id, 6);
		this.jdbc.update("insert into competitor_activity (competitor_id, date, mention_count) values (?, ?, 7)", id,
				TODAY.minusDays(60));
		insertArticle("Prada today", TODAY, TODAY);

		trigger();

		await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(count(
				"select mention_count from competitor_activity where competitor_id = " + id + " and date = '" + TODAY + "'"))
			.isEqualTo(1));
		assertThat(count("select sum(mention_count) from competitor_activity where competitor_id = " + id)).isEqualTo(8);
	}

	private void insertArticle(String title, LocalDate published, LocalDate fetched) {
		this.jdbc.update("""
				insert into articles (source_id, url, title, published_at, fetched_at)
				select min(id), ?, ?, cast(? as timestamptz), cast(? as timestamptz) from sources
				""", "https://stored.test/" + title.replace(' ', '-'), title,
				(published != null) ? published + "T00:00:00Z" : null, fetched + "T00:00:00Z");
	}

	private String trigger() {
		MvcTestResult result = this.mvc.post()
			.uri("/internal/ingest/content")
			.header("X-Internal-Secret", "test-internal-secret")
			.exchange();
		assertThat(result).hasStatus(HttpStatus.ACCEPTED);
		return body(result);
	}

	private String register(String email) {
		MvcTestResult result = this.mvc.post()
			.uri("/api/auth/register")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")
			.exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return JsonPath.read(body(result), "$.accessToken");
	}

	private int addCompetitor(String token, String brand) {
		MvcTestResult result = this.mvc.post()
			.uri("/api/competitors")
			.header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"brandName\":\"" + brand + "\"}")
			.exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return JsonPath.read(body(result), "$.id");
	}

	private String awaitActivity(String token, int id, int days) {
		return await().atMost(Duration.ofSeconds(20))
			.until(() -> activity(token, id),
					body -> JsonPath.<List<Object>>read(body, "$.activity").size() == days);
	}

	private String activity(String token, int id) {
		MvcTestResult result = this.mvc.get()
			.uri("/api/competitors/" + id + "/activity")
			.header("Authorization", "Bearer " + token)
			.exchange();
		assertThat(result).hasStatusOk();
		return body(result);
	}

	private int count(String sql) {
		return this.jdbc.queryForObject(sql, Integer.class);
	}

	private static String body(MvcTestResult result) {
		return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
	}

	private static String feed(String... items) {
		return "<rss version=\"2.0\"><channel><title>t</title><link>https://x.test</link><description>d</description>"
				+ String.join("", items) + "</channel></rss>";
	}

	private static String item(String link, String title, String description, Instant published) {
		return "<item><title>" + title + "</title><link>" + link + "</link><description>" + description
				+ "</description><pubDate>" + DateTimeFormatter.RFC_1123_DATE_TIME.format(published.atOffset(ZoneOffset.UTC))
				+ "</pubDate></item>";
	}

	private static String stubUrl() {
		return "http://127.0.0.1:" + stub.getAddress().getPort();
	}

	private static HttpServer startStub() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
			server.createContext("/", ContentIngestionTests::respond);
			server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** Serves the response registered for the path, or for its start when that ends in a slash; otherwise 404. */
	private static void respond(HttpExchange exchange) throws IOException {
		String path = exchange.getRequestURI().getPath();
		requests.add(path);
		try (exchange) {
			gate.await();
			String response = responses.entrySet()
				.stream()
				.filter(e -> e.getKey().endsWith("/") ? path.startsWith(e.getKey()) : path.equals(e.getKey()))
				.map(Map.Entry::getValue)
				.findFirst()
				.orElse(null);
			if (response == null) {
				exchange.sendResponseHeaders(404, -1);
				return;
			}
			byte[] body = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, body.length);
			exchange.getResponseBody().write(body);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	@TestConfiguration
	static class Events {

		final List<ContentIngestedEvent> received = new CopyOnWriteArrayList<>();

		@EventListener
		void on(ContentIngestedEvent event) {
			this.received.add(event);
		}

	}

}
