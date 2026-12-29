package com.luxuryforecast.trend;

import java.time.Duration;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** End-to-end flow against a Testcontainers Postgres with the mock trends provider. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void securityRules() {
		assertThat(this.mvc.get().uri("/api/trends")).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.post().uri("/internal/ingest")).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.post().uri("/internal/ingest").header("X-Internal-Secret", "wrong"))
			.hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.get().uri("/actuator/health")).hasStatusOk();
		String token = register("rules@example.com");
		assertThat(this.mvc.post().uri("/api/admin/trends/import").header("Authorization", "Bearer " + token))
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.mvc.get().uri("/api/admin/backtest").header("Authorization", "Bearer " + token))
			.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void frontendOnAnotherOriginCanReadRetryAfter() {
		assertThat(this.mvc.get().uri("/api/trends").header("Origin", "http://localhost:5173")).headers()
			.hasValue("Access-Control-Allow-Origin", "http://localhost:5173")
			.hasValue("Access-Control-Expose-Headers", "Retry-After");
	}

	@Test
	void ingestScoreAndReport() {
		String token = register("strategist@example.com");

		assertThat(this.mvc.post().uri("/internal/ingest").header("X-Internal-Secret", "test-internal-secret"))
			.hasStatus(HttpStatus.ACCEPTED);
		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
			String body = getBody("/api/trends?region=US", token);
			assertThat(JsonPath.<List<Object>>read(body, "$.trends.items[?(@.score != null)]")).hasSize(10);
		});

		String trends = getBody("/api/trends?region=US&category=AESTHETIC", token);
		assertThat(JsonPath.<String>read(trends, "$.source")).isEqualTo("Source: Google Trends");
		assertThat(JsonPath.<Object>read(trends, "$.dataLastUpdated")).isNotNull();
		Integer trendId = JsonPath.read(trends, "$.trends.items[0].id");

		String history = getBody("/api/trends/" + trendId + "/history?region=US", token);
		assertThat(JsonPath.<List<Object>>read(history, "$.interest")).isNotEmpty();
		assertThat(JsonPath.<Object>read(getBody("/api/trends/" + trendId + "?region=US", token), "$.latestScore"))
			.isNotNull();
		assertThat(JsonPath.<List<String>>read(getBody("/api/regions", token), "$[*].code")).contains("US", "IN");

		MvcTestResult created = this.mvc.post()
			.uri("/api/reports")
			.header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"region\":\"US\"}")
			.exchange();
		assertThat(created).hasStatus(HttpStatus.ACCEPTED);
		Integer reportId = JsonPath.read(body(created), "$.id");
		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
			String report = getBody("/api/reports/" + reportId, token);
			assertThat(JsonPath.<String>read(report, "$.status")).isEqualTo("COMPLETED");
			assertThat(JsonPath.<String>read(report, "$.content")).contains("Trend report: US", "without AI");
		});
	}

	@Test
	void competitorsAreScopedToTheirOwner() {
		String alice = register("alice@example.com");
		String bob = register("bob@example.com");

		MvcTestResult created = this.mvc.post()
			.uri("/api/competitors")
			.header("Authorization", "Bearer " + alice)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"brandName\":\"Maison Example\",\"aliases\":[\"ME\"]}")
			.exchange();
		assertThat(created).hasStatus(HttpStatus.CREATED);
		Integer id = JsonPath.read(body(created), "$.id");

		assertThat(JsonPath.<Integer>read(getBody("/api/competitors", alice), "$.totalElements")).isEqualTo(1);
		assertThat(JsonPath.<Integer>read(getBody("/api/competitors", bob), "$.totalElements")).isZero();
		assertThat(this.mvc.get().uri("/api/competitors/" + id + "/activity").header("Authorization", "Bearer " + bob))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.mvc.get().uri("/api/competitors/compare?ids=" + id).header("Authorization", "Bearer " + alice))
			.hasStatusOk();
		assertThat(this.mvc.delete().uri("/api/competitors/" + id).header("Authorization", "Bearer " + alice))
			.hasStatus(HttpStatus.NO_CONTENT);
	}

	@Test
	void adminImportsCsvAndRejectsMismatchedRegion() {
		register("admin@example.com");
		this.jdbc.update("update users set role = 'ADMIN' where email = ?", "admin@example.com");
		String token = login("admin@example.com");

		StringBuilder csv = new StringBuilder("Category: All categories\n\n");
		csv.append("Week,linen: (United Kingdom),burgundy: (United Kingdom),fashion: (United Kingdom)\n");
		java.time.LocalDate week = java.time.LocalDate.of(2025, 1, 5);
		for (int i = 0; i < 12; i++) {
			csv.append(week.plusWeeks(i)).append(',').append(10 + i * 3).append(",<1,").append(70).append('\n');
		}
		String end = week.plusWeeks(11).toString();

		MvcTestResult ok = importCsv(token, csv.toString(), "GB", end);
		assertThat(ok).hasStatusOk();
		assertThat(JsonPath.<List<String>>read(body(ok), "$.termsImported"))
			.containsExactlyInAnyOrder("linen", "burgundy");

		assertThat(importCsv(token, csv.toString(), "FR", end)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void adminRunsABacktest() {
		register("backtest@example.com");
		this.jdbc.update("update users set role = 'ADMIN' where email = ?", "backtest@example.com");
		String token = login("backtest@example.com");
		// A term that grows 6% a week, in a region no other test uses.
		this.jdbc.update("""
				insert into trend_interest (trend_id, week_start, region, interest)
				select t.id, date '2025-01-05' + 7 * w, 'AT', 10 * power(1.06, w)
				from trends t, generate_series(0, 29) w where t.label = 'linen'
				""");

		String body = getBody("/api/admin/backtest?region=AT&horizonWeeks=4", token);
		assertThat(JsonPath.<Integer>read(body, "$.observations")).isEqualTo(19);
		assertThat(JsonPath.<Double>read(body, "$.hitRate")).isEqualTo(1.0);
		assertThat(JsonPath.<Double>read(body, "$.baseRate")).isEqualTo(1.0);
		assertThat(JsonPath.<Double>read(body, "$.parameters.minGrowth")).isEqualTo(0.15);
		assertThat(JsonPath.<String>read(getBody("/api/admin/backtest", token), "$.region")).isEqualTo("US");
		assertThat(this.mvc.get()
			.uri("/api/admin/backtest?horizonWeeks=0")
			.header("Authorization", "Bearer " + token)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private MvcTestResult importCsv(String token, String csv, String region, String endDate) {
		return this.mvc.post()
			.uri("/api/admin/trends/import")
			.header("Authorization", "Bearer " + token)
			.multipart()
			.file(new MockMultipartFile("file", "gb.csv", "text/csv", csv.getBytes()))
			.param("region", region)
			.param("anchorTerm", "fashion")
			.param("startDate", "2025-01-05")
			.param("endDate", endDate)
			.exchange();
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

	private String login(String email) {
		MvcTestResult result = this.mvc.post()
			.uri("/api/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")
			.exchange();
		assertThat(result).hasStatusOk();
		return JsonPath.read(body(result), "$.accessToken");
	}

	private String getBody(String uri, String token) {
		MvcTestResult result = this.mvc.get().uri(uri).header("Authorization", "Bearer " + token).exchange();
		assertThat(result).hasStatusOk();
		return body(result);
	}

	private static String body(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString();
		}
		catch (java.io.UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
