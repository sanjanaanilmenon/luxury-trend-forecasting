package com.luxuryforecast.trend.provider;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.luxuryforecast.trend.config.AppProperties;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Google Trends through SerpApi's {@code google_trends} engine (requirements section 9.1). Values are scaled 0-100
 * within each request, so an anchor term is needed.
 *
 * @see <a href="https://serpapi.com/google-trends-api">SerpApi Google Trends API</a>
 */
@Component
@ConditionalOnProperty(name = "app.trends.provider", havingValue = "serpapi")
class SerpApiTrendsProvider implements TrendsProvider {

	private static final String NO_RESULTS = "returned any results";

	private final AppProperties.SerpApi settings;

	private final JsonMapper jsonMapper;

	private final RestClient http;

	@Autowired
	SerpApiTrendsProvider(AppProperties props, JsonMapper jsonMapper) {
		this(props.trends().serpapi(), jsonMapper, RestClient.builder().requestFactory(requestFactory()));
	}

	SerpApiTrendsProvider(AppProperties.SerpApi settings, JsonMapper jsonMapper, RestClient.Builder http) {
		if (!StringUtils.hasText(settings.apiKey())) {
			throw new IllegalStateException("Set SERPAPI_API_KEY to use the serpapi trends provider");
		}
		this.settings = settings;
		this.jsonMapper = jsonMapper;
		this.http = http.baseUrl(settings.baseUrl()).build();
	}

	private static JdkClientHttpRequestFactory requestFactory() {
		var factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
		factory.setReadTimeout(Duration.ofSeconds(60));
		return factory;
	}

	@Override
	public String name() {
		return "serpapi";
	}

	@Override
	public boolean requiresAnchor() {
		return true;
	}

	@Override
	public int maxTermsPerRequest() {
		return 5;
	}

	@Override
	public Optional<RequestLimits> requestLimits() {
		return Optional.of(new RequestLimits(this.settings.monthlyLimit(), this.settings.onDemandMonthlyLimit(),
				this.settings.hourlyLimit()));
	}

	@Override
	public String fetchRaw(TrendsQuery query) {
		if (query.terms().stream().anyMatch(t -> t.contains(","))) {
			throw new IllegalArgumentException("SerpApi separates terms with commas, so a term cannot contain one");
		}
		// The query names the first day of the last week; ask through its Saturday so that week is complete.
		String dates = query.from() + " " + query.to().plusDays(6);
		String raw;
		try {
			raw = this.http.get()
				.uri(uri -> uri.path("/search.json")
					.queryParam("engine", "google_trends")
					.queryParam("data_type", "TIMESERIES")
					.queryParam("q", "{q}")
					.queryParam("geo", "{geo}")
					.queryParam("date", "{date}")
					.queryParam("tz", "0")
					.queryParam("api_key", "{key}")
					.build(String.join(",", query.terms()), query.region(), dates, this.settings.apiKey()))
				.retrieve()
				.body(String.class);
		}
		catch (RestClientResponseException ex) {
			int status = ex.getStatusCode().value();
			String message = "SerpApi returned HTTP " + status;
			if (status == 401 || status == 403 || status == 429) {
				throw new ProviderUnavailableException(message + " (key rejected or out of searches)");
			}
			throw new IllegalStateException(message);
		}
		catch (RestClientException ex) {
			// The cause is left out because the request URL contains the API key.
			throw new IllegalStateException("SerpApi request failed: " + ex.getClass().getSimpleName());
		}
		String error = read(raw).path("error").asString("");
		if (!error.isEmpty() && !error.contains(NO_RESULTS)) {
			throw new IllegalStateException("SerpApi error: " + error);
		}
		return raw;
	}

	/** Returns no series when Google has no data for the request. */
	@Override
	public TrendsResult parse(String rawPayload) {
		JsonNode root = read(rawPayload);
		if (root.path("error").asString("").contains(NO_RESULTS)) {
			return new TrendsResult(Map.of());
		}
		Map<String, List<WeeklyPoint>> series = new LinkedHashMap<>();
		LocalDate previous = null;
		for (JsonNode entry : root.path("interest_over_time").path("timeline_data")) {
			if (entry.path("partial_data").asBoolean(false)) {
				continue;
			}
			LocalDate week = weekStart(entry);
			if (previous != null && !week.equals(previous.plusWeeks(1))) {
				throw new IllegalStateException("SerpApi data is not weekly: " + previous + " is followed by " + week);
			}
			previous = week;
			for (JsonNode value : entry.path("values")) {
				series.computeIfAbsent(value.path("query").asString(""), q -> new ArrayList<>())
					.add(new WeeklyPoint(week, interest(value)));
			}
		}
		if (series.isEmpty()) {
			throw new IllegalStateException("SerpApi response has no interest_over_time data");
		}
		return new TrendsResult(series);
	}

	private JsonNode read(String raw) {
		try {
			return this.jsonMapper.readTree(raw == null ? "" : raw);
		}
		catch (JacksonException ex) {
			throw new IllegalStateException("SerpApi response is not valid JSON");
		}
	}

	private static LocalDate weekStart(JsonNode entry) {
		String timestamp = entry.path("timestamp").asString("");
		try {
			return LocalDate.ofInstant(Instant.ofEpochSecond(Long.parseLong(timestamp)), ZoneOffset.UTC);
		}
		catch (NumberFormatException ex) {
			throw new IllegalStateException("SerpApi entry has an invalid timestamp '" + timestamp + "'");
		}
	}

	private static double interest(JsonNode value) {
		if (value.path("value").asString("").trim().equals("<1")) {
			return GoogleTrendsCsvParser.BELOW_ONE;
		}
		JsonNode extracted = value.path("extracted_value");
		if (!extracted.isNumber()) {
			throw new IllegalStateException("SerpApi value is not a number");
		}
		return extracted.asDouble();
	}

}
