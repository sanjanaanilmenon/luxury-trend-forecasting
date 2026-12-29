package com.luxuryforecast.trend.provider;

import java.time.LocalDate;
import java.util.List;

import com.luxuryforecast.trend.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SerpApiTrendsProviderTest {

	private static final String KEY = "test-key";

	private static final TrendsQuery QUERY = new TrendsQuery(List.of("quiet luxury", "fashion"), "US",
			LocalDate.of(2024, 12, 29), LocalDate.of(2025, 1, 5));

	private MockRestServiceServer server;

	private SerpApiTrendsProvider provider;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		this.server = MockRestServiceServer.bindTo(builder).build();
		this.provider = new SerpApiTrendsProvider(settings(KEY), JsonMapper.builder().build(), builder);
	}

	@Test
	void requestsWholeWeeksAndReadsTheSeries() {
		this.server.expect(queryParam("engine", "google_trends"))
			.andExpect(queryParam("data_type", "TIMESERIES"))
			.andExpect(queryParam("q", "quiet%20luxury%2Cfashion"))
			.andExpect(queryParam("geo", "US"))
			.andExpect(queryParam("date", "2024-12-29%202025-01-11"))
			.andExpect(queryParam("api_key", KEY))
			.andRespond(withSuccess(timeline(entry(1735430400, "<1", 0, false), entry(1736035200, "8", 8, false),
					entry(1736640000, "3", 3, true)), MediaType.APPLICATION_JSON));

		TrendsResult result = this.provider.parse(this.provider.fetchRaw(QUERY));

		this.server.verify();
		assertThat(result.series().get("quiet luxury")).containsExactly(
				new WeeklyPoint(LocalDate.of(2024, 12, 29), 0.5), new WeeklyPoint(LocalDate.of(2025, 1, 5), 8));
		assertThat(result.series().get("fashion")).hasSize(2);
	}

	@Test
	void noResultsIsAnEmptySeries() {
		String body = "{\"error\":\"Google Trends hasn't returned any results for this query.\"}";
		this.server.expect(anything()).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
		assertThat(this.provider.parse(this.provider.fetchRaw(QUERY)).series()).isEmpty();
	}

	@Test
	void otherErrorsInASuccessfulResponseFail() {
		this.server.expect(anything())
			.andRespond(withSuccess("{\"error\":\"Proxy timeout\"}", MediaType.APPLICATION_JSON));
		assertThatIllegalStateException().isThrownBy(() -> this.provider.fetchRaw(QUERY)).withMessageContaining("Proxy");
	}

	@Test
	void rejectedKeyOrQuotaMeansUnavailable() {
		this.server.expect(manyTimes(), anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		assertThatExceptionOfType(ProviderUnavailableException.class).isThrownBy(() -> this.provider.fetchRaw(QUERY));
	}

	@Test
	void connectionFailureDoesNotExposeTheKey() {
		this.server.expect(anything()).andRespond(withException(new java.io.IOException("x?api_key=" + KEY)));
		assertThatIllegalStateException().isThrownBy(() -> this.provider.fetchRaw(QUERY))
			.withNoCause()
			.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(KEY));
	}

	@Test
	void rejectsDataThatIsNotWeekly() {
		String daily = timeline(entry(1735430400, "5", 5, false), entry(1735516800, "8", 8, false));
		assertThatIllegalStateException().isThrownBy(() -> this.provider.parse(daily))
			.withMessageContaining("not weekly");
	}

	@Test
	void requiresAKey() {
		assertThatIllegalStateException()
			.isThrownBy(() -> new SerpApiTrendsProvider(settings(" "), JsonMapper.builder().build(),
					RestClient.builder()))
			.withMessageContaining("SERPAPI_API_KEY");
	}

	private static AppProperties.SerpApi settings(String key) {
		return new AppProperties.SerpApi(key, "https://serpapi.test", 250, 180, 50);
	}

	private static String timeline(String... entries) {
		return "{\"interest_over_time\":{\"timeline_data\":[" + String.join(",", entries) + "]}}";
	}

	private static String entry(long timestamp, String value, int extracted, boolean partial) {
		return """
				{"timestamp":"%d",%s"values":[
				{"query":"quiet luxury","value":"%s","extracted_value":%d},
				{"query":"fashion","value":"80","extracted_value":80}]}
				""".formatted(timestamp, partial ? "\"partial_data\":true," : "", value, extracted);
	}

}
