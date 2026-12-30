package com.luxuryforecast.trend.region;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import com.jayway.jsonpath.JsonPath;
import com.luxuryforecast.trend.TestcontainersConfiguration;
import com.luxuryforecast.trend.ingest.IngestionService;
import com.luxuryforecast.trend.ingest.SerpApiStub;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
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

/**
 * The on-demand policy as the dashboard sees it. Each test uses its own countries, because failures are remembered.
 * Six terms per region mean two requests.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "app.trends.provider=serpapi", "app.trends.serpapi.api-key=test-key",
		"app.trends.serpapi.monthly-limit=100", "app.trends.serpapi.on-demand-monthly-limit=50",
		"app.trends.on-demand-term-limit=6" })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OnDemandRegionTests {

	private static final SerpApiStub stub = new SerpApiStub();

	private static int users;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private IngestionService ingestion;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private CacheManager caches;

	@DynamicPropertySource
	static void stubUrl(DynamicPropertyRegistry registry) {
		registry.add("app.trends.serpapi.base-url", stub::url);
	}

	@AfterAll
	static void stopStub() {
		stub.stop();
	}

	@BeforeEach
	void reset() {
		stub.reset();
		this.jdbc.update("delete from provider_usage");
	}

	@Test
	void showsFetchingThenTheData() {
		stub.gate = new CountDownLatch(1);
		String token = register();

		String fetching = trends("ES", token);
		assertThat(JsonPath.<String>read(fetching, "$.regionStatus.state")).isEqualTo("FETCHING");
		assertThat(JsonPath.<Object>read(fetching, "$.regionStatus.message")).isNull();
		assertThat(JsonPath.<Integer>read(fetching, "$.regionStatus.termLimit")).isEqualTo(6);
		assertThat(JsonPath.<List<Object>>read(fetching, "$.trends.items")).isEmpty();
		assertThat(state("ES", register())).isEqualTo("FETCHING");
		stub.gate.countDown();

		awaitReady("ES", token);
		String ready = trends("ES", token);
		assertThat(JsonPath.<List<Object>>read(ready, "$.trends.items[?(@.score != null)]")).hasSize(6);
		assertThat(JsonPath.<Integer>read(ready, "$.trends.totalElements")).isEqualTo(6);
		assertThat(JsonPath.<Object>read(ready, "$.dataLastUpdated")).isNotNull();
		assertThat(JsonPath.<List<String>>read(get("/api/regions", token), "$[*].code")).contains("ES");
		assertThat(stub.calls).hasValue(2);
	}

	@Test
	void oneNewRegionPerUserPerDay() {
		String token = register();
		awaitReady("PT", token);

		String second = trends("BE", token);
		assertThat(JsonPath.<String>read(second, "$.regionStatus.state")).isEqualTo("UNAVAILABLE");
		assertThat(JsonPath.<String>read(second, "$.regionStatus.message")).contains("Portugal").contains("tomorrow");
		assertThat(stub.calls).hasValue(2);

		// Reports resolve regions too and must not get around the limit.
		assertThat(this.mvc.post()
			.uri("/api/reports")
			.header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"region\":\"BE\"}")).hasStatus(HttpStatus.ACCEPTED);
		assertThat(state("BE", token)).isEqualTo("UNAVAILABLE");
		assertThat(stub.calls).hasValue(2);

		// Regions that already have data stay free, and another user has their own allowance.
		assertThat(state("PT", token)).isEqualTo("READY");
		awaitReady("BE", register());
	}

	@Test
	void stopsNearTheMonthlyLimit() {
		this.jdbc.update("insert into provider_usage values ('serpapi', "
				+ "date_trunc('month', now() at time zone 'UTC')::date, 49)");
		String token = register();
		String body = trends("NL", token);
		assertThat(JsonPath.<String>read(body, "$.regionStatus.state")).isEqualTo("UNAVAILABLE");
		assertThat(JsonPath.<String>read(body, "$.regionStatus.message")).contains("monthly limit");
		assertThat(stub.calls).hasValue(0);

		// The refusal did not use up the user's region for today.
		this.jdbc.update("delete from provider_usage");
		awaitReady("NL", token);
	}

	@Test
	void failedRegionIsNotRetriedOnEveryRequest() {
		stub.failCall = call -> true;
		String token = register();
		assertThat(state("KR", token)).isEqualTo("FETCHING");
		await().atMost(Duration.ofSeconds(20)).until(() -> state("KR", token).equals("UNAVAILABLE"));
		assertThat(JsonPath.<String>read(trends("KR", token), "$.regionStatus.message")).contains("Korea")
			.contains("failed");
		assertThat(stub.calls).hasValue(2);
	}

	@Test
	void regionWithoutSearchInterestIsUnavailable() {
		stub.empty = true;
		String token = register();
		await().atMost(Duration.ofSeconds(20)).until(() -> state("NR", token).equals("UNAVAILABLE"));
		assertThat(JsonPath.<String>read(trends("NR", token), "$.regionStatus.message")).contains("no search interest");
	}

	@Test
	void refreshesAfterAWeekWhileShowingTheOldData() {
		String token = register();
		awaitReady("SE", token);
		assertThat(stub.calls).hasValue(2);
		this.jdbc.update("update region_data set updated_at = now() - interval '6 days' where region = 'SE'");
		this.caches.getCache("regionData").clear();
		assertThat(state("SE", token)).isEqualTo("READY");
		assertThat(stub.calls).hasValue(2);

		this.jdbc.update("update region_data set updated_at = now() - interval '8 days' where region = 'SE'");
		this.jdbc.update("delete from provider_responses where region = 'SE'");
		this.caches.getCache("regionData").clear();
		assertThat(state("SE", token)).isEqualTo("READY");
		await().atMost(Duration.ofSeconds(20))
			.untilAsserted(() -> assertThat(this.jdbc.queryForObject(
					"select updated_at > now() - interval '1 day' from region_data where region = 'SE'", Boolean.class))
				.isTrue());
		assertThat(stub.calls).hasValue(4);
	}

	@Test
	void partlyFetchedRegionSaysSoAndIsRetriedAfterSomeHours() {
		stub.failCall = call -> call == 2;
		String token = register();
		awaitReady("FI", token);
		assertThat(JsonPath.<String>read(trends("FI", token), "$.regionStatus.message")).contains("Finland");
		assertThat(stub.calls).hasValue(2);

		age("FI", 7);
		assertThat(state("FI", token)).isEqualTo("READY");
		await().atMost(Duration.ofSeconds(20))
			.until(() -> JsonPath.read(trends("FI", token), "$.regionStatus.message") == null);
		assertThat(stub.calls).hasValue(3);
		assertThat(JsonPath.<Integer>read(trends("FI", token), "$.trends.totalElements")).isEqualTo(6);
	}

	@Test
	void partlyFetchedPresetIsRetriedToo() {
		stub.failCall = call -> call == 2;
		this.ingestion.ingestRegion("FR", false);
		String token = register();
		assertThat(JsonPath.<String>read(trends("FR", token), "$.regionStatus.message")).contains("France");
		assertThat(stub.calls).hasValue(3);

		age("FR", 7);
		await().atMost(Duration.ofSeconds(20))
			.until(() -> JsonPath.read(trends("FR", token), "$.regionStatus.message") == null);
		assertThat(stub.calls).hasValue(4);
	}

	private void age(String region, int hours) {
		this.jdbc.update("update region_data set updated_at = now() - make_interval(hours => ?) where region = ?", hours,
				region);
		this.caches.getCache("regionData").clear();
	}

	@Test
	void presetRegionsHaveNoTermLimitAndAreNotPulledOnDemand() {
		String body = trends("IT", register());
		assertThat(JsonPath.<String>read(body, "$.regionStatus.state")).isEqualTo("UNAVAILABLE");
		assertThat(JsonPath.<String>read(body, "$.regionStatus.message")).contains("weekly update");
		assertThat(JsonPath.<Object>read(body, "$.regionStatus.termLimit")).isNull();
		assertThat(stub.calls).hasValue(0);
	}

	@Test
	void listsCountriesByNameAndRejectsUnknownOnes() {
		String token = register();
		String body = get("/api/regions/countries", token);
		assertThat(JsonPath.<List<String>>read(body, "$[?(@.code == 'ES')].name")).containsExactly("Spain");
		assertThat(JsonPath.<List<String>>read(body, "$[*].name")).hasSizeGreaterThan(200)
			.startsWith("Afghanistan")
			.containsSubsequence("France", "Italy", "Spain", "United States");
		assertThat(this.mvc.get().uri("/api/trends?region=ZZ").header("Authorization", "Bearer " + token))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(this.mvc.get().uri("/api/trends?size=1000").header("Authorization", "Bearer " + token))
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	private void awaitReady(String region, String token) {
		await().atMost(Duration.ofSeconds(20)).until(() -> state(region, token).equals("READY"));
	}

	private String state(String region, String token) {
		return JsonPath.read(trends(region, token), "$.regionStatus.state");
	}

	private String trends(String region, String token) {
		return get("/api/trends?region=" + region, token);
	}

	private String get(String uri, String token) {
		MvcTestResult result = this.mvc.get().uri(uri).header("Authorization", "Bearer " + token).exchange();
		assertThat(result).hasStatusOk();
		return body(result);
	}

	private String register() {
		MvcTestResult result = this.mvc.post()
			.uri("/api/auth/register")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"region" + users++ + "@example.com\",\"password\":\"password123\"}")
			.exchange();
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return JsonPath.read(body(result), "$.accessToken");
	}

	private static String body(MvcTestResult result) {
		return new String(result.getResponse().getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
	}

}
