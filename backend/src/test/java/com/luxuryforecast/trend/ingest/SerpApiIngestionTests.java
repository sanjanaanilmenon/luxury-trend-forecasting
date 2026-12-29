package com.luxuryforecast.trend.ingest;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;

import com.luxuryforecast.trend.TestcontainersConfiguration;
import com.luxuryforecast.trend.provider.ProviderUnavailableException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;

/** Ingestion through the SerpApi provider against a local stub, with the quota kept in Postgres. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "app.trends.provider=serpapi", "app.trends.serpapi.api-key=test-key",
		"app.trends.serpapi.monthly-limit=8", "app.trends.serpapi.on-demand-monthly-limit=5",
		"app.trends.on-demand-term-limit=6" })
@ActiveProfiles("test")
class SerpApiIngestionTests {

	private static final AtomicInteger calls = new AtomicInteger();

	private static volatile IntPredicate failCall = call -> false;

	private static final HttpServer stub = startStub();

	@Autowired
	private IngestionService ingestion;

	@Autowired
	private JdbcTemplate jdbc;

	@DynamicPropertySource
	static void stubUrl(DynamicPropertyRegistry registry) {
		registry.add("app.trends.serpapi.base-url", () -> "http://127.0.0.1:" + stub.getAddress().getPort());
	}

	@AfterAll
	static void stopStub() {
		stub.stop(0);
	}

	@BeforeEach
	void reset() {
		calls.set(0);
		failCall = call -> false;
		for (String table : List.of("provider_usage", "provider_responses", "trend_interest", "trend_scores")) {
			this.jdbc.update("delete from " + table);
		}
	}

	@Test
	void storesAndScoresEveryTermThenUsesTheCache() {
		this.ingestion.ingestRegion("US", false);

		assertThat(calls).hasValue(3);
		assertThat(usage()).isEqualTo(3);
		assertThat(termsStored("US")).isEqualTo(10);
		assertThat(count("select count(*) from trend_interest where region = 'US'")).isEqualTo(10 * 52);
		assertThat(count("select count(*) from trend_scores where region = 'US'")).isEqualTo(10);

		this.ingestion.ingestRegion("US", false);
		assertThat(calls).hasValue(3);
	}

	@Test
	void oneFailedBatchKeepsTheOthers() {
		failCall = call -> call == 2;
		this.ingestion.ingestRegion("US", false);
		assertThat(calls).hasValue(3);
		assertThat(termsStored("US")).isEqualTo(6);
	}

	@Test
	void onDemandPullsTopTermsAndLeavesQuotaForTheWeeklyRun() {
		this.ingestion.ingestRegion("DE", true);
		assertThat(termsStored("DE")).isEqualTo(6);
		this.ingestion.ingestRegion("ES", true);
		assertThat(calls).hasValue(4);

		// One on-demand request is left, then the cap applies; the weekly run can still use the rest.
		this.ingestion.ingestRegion("JP", true);
		assertThat(termsStored("JP")).isEqualTo(4);
		assertThatExceptionOfType(ProviderUnavailableException.class)
			.isThrownBy(() -> this.ingestion.ingestRegion("BR", true));
		assertThat(calls).hasValue(5);
		this.ingestion.ingestRegion("US", false);
		assertThat(calls).hasValue(8);
		assertThatExceptionOfType(ProviderUnavailableException.class)
			.isThrownBy(() -> this.ingestion.ingestRegion("FR", false));
		assertThat(usage()).isEqualTo(8);
	}

	@Test
	void failedOnDemandRegionIsNotRetriedOnEveryRequest() {
		failCall = call -> true;
		this.ingestion.ingestOnDemandAsync("KR");
		await().atMost(Duration.ofSeconds(10)).untilAtomic(calls, org.hamcrest.Matchers.equalTo(2));
		this.ingestion.ingestOnDemandAsync("KR");
		await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).untilAsserted(() -> assertThat(calls).hasValue(2));
	}

	private int usage() {
		return count("select coalesce(sum(request_count), 0) from provider_usage");
	}

	private int termsStored(String region) {
		return count("select count(distinct trend_id) from trend_interest where region = '" + region + "'");
	}

	private int count(String sql) {
		return this.jdbc.queryForObject(sql, Integer.class);
	}

	private static HttpServer startStub() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
			server.createContext("/search.json", SerpApiIngestionTests::respond);
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static void respond(HttpExchange exchange) throws IOException {
		boolean fail = failCall.test(calls.incrementAndGet());
		var params = UriComponentsBuilder.fromUriString("?" + exchange.getRequestURI().getQuery()).build().getQueryParams();
		String[] terms = params.getFirst("q").split(",");
		String[] dates = params.getFirst("date").split(" ");
		List<String> entries = new ArrayList<>();
		for (LocalDate week = LocalDate.parse(dates[0]); !week.isAfter(LocalDate.parse(dates[1])); week = week.plusWeeks(1)) {
			List<String> values = new ArrayList<>();
			for (String term : terms) {
				values.add("{\"query\":\"" + term + "\",\"value\":\"40\",\"extracted_value\":40}");
			}
			entries.add("{\"timestamp\":\"" + week.atStartOfDay().toEpochSecond(ZoneOffset.UTC) + "\",\"values\":["
					+ String.join(",", values) + "]}");
		}
		byte[] body = ("{\"interest_over_time\":{\"timeline_data\":[" + String.join(",", entries) + "]}}")
			.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(fail ? 500 : 200, body.length);
		try (exchange) {
			exchange.getResponseBody().write(body);
		}
	}

}
