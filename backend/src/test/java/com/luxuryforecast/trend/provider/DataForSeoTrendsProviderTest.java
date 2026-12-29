package com.luxuryforecast.trend.provider;

import java.time.LocalDate;
import java.util.List;

import com.luxuryforecast.trend.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Response shapes follow the samples in DataForSEO's documentation. */
class DataForSeoTrendsProviderTest {

	private static final String BASE = "https://dataforseo.test/v3/keywords_data/google_trends";

	private static final TrendsQuery QUERY = new TrendsQuery(List.of("wide-leg", "fashion"), "US",
			LocalDate.of(2024, 12, 29), LocalDate.of(2025, 1, 5));

	private MockRestServiceServer server;

	private DataForSeoTrendsProvider provider;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		this.server = MockRestServiceServer.bindTo(builder).build();
		this.provider = new DataForSeoTrendsProvider(settings("user", "test-pass"), JsonMapper.builder().build(),
				builder);
	}

	@Test
	void sendsOneTaskAndReadsTheSeries() {
		expectLocations();
		this.server.expect(requestTo(BASE + "/explore/live"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("Authorization", "Basic dXNlcjp0ZXN0LXBhc3M="))
			.andExpect(content().json("""
					[{"keywords": ["wide leg", "fashion"], "location_code": 2840, "type": "web",
					"date_from": "2024-12-29", "date_to": "2025-01-11", "item_types": ["google_trends_graph"]}]
					"""))
			.andRespond(json(graph("[\"fashion\", \"wide leg\"]", point("2024-12-29", "[80, null]", false),
					point("2025-01-05", "[82, 7]", false), point("2025-01-12", "[1, 1]", true))));

		TrendsResult result = this.provider.parse(this.provider.fetchRaw(QUERY));

		this.server.verify();
		assertThat(result.series().get("wide-leg")).containsExactly(new WeeklyPoint(LocalDate.of(2024, 12, 29), 0),
				new WeeklyPoint(LocalDate.of(2025, 1, 5), 7));
		assertThat(result.series().get("fashion")).extracting(WeeklyPoint::value).containsExactly(80.0, 82.0);
	}

	@Test
	void looksUpALocationOnlyOnce() {
		expectLocations();
		String body = graph("[\"wide leg\", \"fashion\"]", point("2024-12-29", "[1, 2]", false));
		this.server.expect(requestTo(BASE + "/explore/live")).andRespond(json(body));
		this.server.expect(requestTo(BASE + "/explore/live")).andRespond(json(body));
		this.provider.fetchRaw(QUERY);
		this.provider.fetchRaw(QUERY);
		this.server.verify();
	}

	@Test
	void unknownLocationMeansUnavailable() {
		this.server.expect(requestTo(BASE + "/locations/us")).andRespond(json(task(20000, "[]")));
		assertThatExceptionOfType(ProviderUnavailableException.class).isThrownBy(() -> this.provider.fetchRaw(QUERY))
			.withMessageContaining("US");
	}

	@Test
	void noResultsIsAnEmptySeries() {
		expectLocations();
		this.server.expect(requestTo(BASE + "/explore/live")).andRespond(json(task(40102, "null")));
		assertThat(this.provider.parse(this.provider.fetchRaw(QUERY)).series()).isEmpty();
	}

	@Test
	void accountErrorsInASuccessfulResponseMeanUnavailable() {
		expectLocations();
		this.server.expect(requestTo(BASE + "/explore/live")).andRespond(json(task(40210, "null")));
		assertThatExceptionOfType(ProviderUnavailableException.class).isThrownBy(() -> this.provider.fetchRaw(QUERY))
			.withMessageContaining("40210");
	}

	@Test
	void otherTaskErrorsFailOnlyThisRequest() {
		expectLocations();
		this.server.expect(requestTo(BASE + "/explore/live")).andRespond(json(task(50401, "null")));
		assertThatIllegalStateException().isThrownBy(() -> this.provider.fetchRaw(QUERY)).withMessageContaining("50401");
	}

	@Test
	void rejectedLoginMeansUnavailable() {
		this.server.expect(requestTo(BASE + "/locations/us")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
		assertThatExceptionOfType(ProviderUnavailableException.class).isThrownBy(() -> this.provider.fetchRaw(QUERY));
	}

	@Test
	void connectionFailureIsReportedWithoutDetails() {
		this.server.expect(requestTo(BASE + "/locations/us")).andRespond(withException(new java.io.IOException("secret")));
		assertThatIllegalStateException().isThrownBy(() -> this.provider.fetchRaw(QUERY))
			.withNoCause()
			.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("secret"));
	}

	@Test
	void rejectsDataThatIsNotWeekly() {
		expectLocations();
		this.server.expect(requestTo(BASE + "/explore/live"))
			.andRespond(json(graph("[\"wide leg\", \"fashion\"]", point("2024-12-29", "[1, 2]", false),
					point("2024-12-30", "[1, 2]", false))));
		String raw = this.provider.fetchRaw(QUERY);
		assertThatIllegalStateException().isThrownBy(() -> this.provider.parse(raw)).withMessageContaining("not weekly");
	}

	@Test
	void rejectsTermsTheApiWouldChange() {
		TrendsQuery query = new TrendsQuery(List.of("red, white"), "US", QUERY.from(), QUERY.to());
		assertThatIllegalArgumentException().isThrownBy(() -> this.provider.fetchRaw(query));
	}

	@Test
	void requiresCredentials() {
		assertThatIllegalStateException()
			.isThrownBy(() -> new DataForSeoTrendsProvider(settings("user", " "), JsonMapper.builder().build(),
					RestClient.builder()))
			.withMessageContaining("DATAFORSEO_PASSWORD");
	}

	private void expectLocations() {
		this.server.expect(requestTo(BASE + "/locations/us")).andRespond(json(task(20000, """
				[{"location_code": 21137, "location_name": "California,United States", "geo_id": "US-CA"},
				{"location_code": 2840, "location_name": "United States", "geo_id": "US"}]
				""")));
	}

	private static org.springframework.test.web.client.ResponseCreator json(String body) {
		return withSuccess(body, MediaType.APPLICATION_JSON);
	}

	private static AppProperties.DataForSeo settings(String login, String password) {
		return new AppProperties.DataForSeo(login, password, "https://dataforseo.test", 800, 700, 500);
	}

	private static String task(int status, String result) {
		return """
				{"status_code": 20000, "status_message": "Ok.",
				"tasks": [{"status_code": %d, "status_message": "message", "result": %s}]}
				""".formatted(status, result);
	}

	private static String graph(String keywords, String... points) {
		return task(20000, "[{\"items\": [{\"type\": \"google_trends_graph\", \"keywords\": " + keywords + ", \"data\": ["
				+ String.join(",", points) + "]}]}]");
	}

	private static String point(String date, String values, boolean missing) {
		return "{\"date_from\": \"" + date + "\", \"missing_data\": " + missing + ", \"values\": " + values + "}";
	}

}
