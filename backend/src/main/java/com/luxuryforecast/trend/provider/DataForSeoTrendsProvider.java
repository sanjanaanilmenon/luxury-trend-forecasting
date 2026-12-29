package com.luxuryforecast.trend.provider;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import com.luxuryforecast.trend.config.AppProperties;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Google Trends through DataForSEO's live explore endpoint, the paid upgrade path (requirements section 9.1). It bills
 * per request of up to 5 keywords; values are scaled 0-100 within each request, so an anchor term is needed.
 *
 * @see <a href="https://docs.dataforseo.com/v3/keywords_data/google_trends/explore/live/">DataForSEO Google Trends
 * Explore</a>
 */
@Component
@ConditionalOnTrendsProvider("dataforseo")
class DataForSeoTrendsProvider implements TrendsProvider {

	private static final String BASE_PATH = "/v3/keywords_data/google_trends";

	private static final int OK = 20000;

	private static final int NO_RESULTS = 40102;

	/** Login, balance, cost-limit and access errors: every further request would fail the same way. */
	private static final Set<Integer> ACCOUNT_ERRORS = Set.of(40100, 40104, 40200, 40201, 40203, 40204, 40207, 40208,
			40210);

	/** Characters the API refuses in keywords, apart from the hyphen, and the comma it silently drops. */
	private static final Pattern FORBIDDEN = Pattern.compile("[<>|\\\\\"+=~!:*()\\[\\]{},]");

	private final AppProperties.DataForSeo settings;

	private final JsonMapper jsonMapper;

	private final RestClient http;

	private final Map<String, Integer> locationCodes = new ConcurrentHashMap<>();

	@Autowired
	DataForSeoTrendsProvider(AppProperties props, JsonMapper jsonMapper) {
		// Live tasks may take up to 120 seconds before DataForSEO gives up on them.
		this(props.trends().dataforseo(), jsonMapper,
				RestClient.builder().requestFactory(ProviderHttp.requestFactory(Duration.ofSeconds(130))));
	}

	DataForSeoTrendsProvider(AppProperties.DataForSeo settings, JsonMapper jsonMapper, RestClient.Builder http) {
		if (!StringUtils.hasText(settings.login()) || !StringUtils.hasText(settings.password())) {
			throw new IllegalStateException(
					"Set DATAFORSEO_LOGIN and DATAFORSEO_PASSWORD to use the dataforseo trends provider");
		}
		this.settings = settings;
		this.jsonMapper = jsonMapper;
		this.http = http.baseUrl(settings.baseUrl())
			.defaultHeaders(headers -> headers.setBasicAuth(settings.login(), settings.password()))
			.build();
	}

	@Override
	public String name() {
		return "dataforseo";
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
		List<String> keywords = query.terms().stream().map(DataForSeoTrendsProvider::keyword).toList();
		// The query names the first day of the last week; ask through its Saturday so that week is complete.
		Map<String, Object> task = Map.of("keywords", keywords, "location_code", locationCode(query.region()), "type",
				"web", "date_from", query.from().toString(), "date_to", query.to().plusDays(6).toString(),
				"item_types", List.of("google_trends_graph"));
		JsonNode response = read(call(() -> this.http.post()
			.uri(BASE_PATH + "/explore/live")
			.contentType(MediaType.APPLICATION_JSON)
			.body(List.of(task))
			.retrieve()
			.body(String.class)));
		task(response);
		// The response only knows the cleaned keywords, so keep the tracked terms next to it.
		return this.jsonMapper.writeValueAsString(new Payload(query.terms(), response));
	}

	/** Returns no series when Google has no data for the request. */
	@Override
	public TrendsResult parse(String rawPayload) {
		Payload payload;
		try {
			payload = this.jsonMapper.readValue(rawPayload, Payload.class);
		}
		catch (JacksonException ex) {
			throw new IllegalStateException("Stored DataForSEO response is not readable");
		}
		JsonNode task = task(payload.response());
		if (task.path("status_code").asInt() == NO_RESULTS) {
			return new TrendsResult(Map.of());
		}
		for (JsonNode item : task.path("result").path(0).path("items")) {
			if (item.path("type").asString("").equals("google_trends_graph")) {
				return new TrendsResult(series(item, payload.terms()));
			}
		}
		return new TrendsResult(Map.of());
	}

	private static Map<String, List<WeeklyPoint>> series(JsonNode graph, List<String> terms) {
		// values[i] belongs to keywords[i]; match by name in case the order differs from the request.
		List<String> keywords = new ArrayList<>();
		graph.path("keywords").forEach(k -> keywords.add(k.asString("").toLowerCase(Locale.ROOT)));
		Map<String, Integer> columns = new LinkedHashMap<>();
		for (String term : terms) {
			int column = keywords.indexOf(keyword(term).toLowerCase(Locale.ROOT));
			if (column < 0) {
				throw new IllegalStateException("DataForSEO response has no values for '" + term + "'");
			}
			columns.put(term, column);
		}
		Map<String, List<WeeklyPoint>> series = new LinkedHashMap<>();
		LocalDate previous = null;
		for (JsonNode point : graph.path("data")) {
			if (point.path("missing_data").asBoolean(false)) {
				continue;
			}
			LocalDate week = date(point.path("date_from").asString(""));
			if (previous != null && !week.equals(previous.plusWeeks(1))) {
				throw new IllegalStateException("DataForSEO data is not weekly: " + previous + " is followed by " + week);
			}
			previous = week;
			JsonNode values = point.path("values");
			if (values.size() != keywords.size()) {
				throw new IllegalStateException("DataForSEO returned " + values.size() + " values for "
						+ keywords.size() + " keywords");
			}
			columns.forEach((term, column) -> series.computeIfAbsent(term, t -> new ArrayList<>())
				.add(new WeeklyPoint(week, interest(values.path(column)))));
		}
		return series;
	}

	/** Null means Google had too little data for that week, which it otherwise reports as 0. */
	private static double interest(JsonNode value) {
		if (value.isNull()) {
			return 0;
		}
		if (!value.isNumber()) {
			throw new IllegalStateException("DataForSEO value is not a number");
		}
		return value.asDouble();
	}

	private static LocalDate date(String text) {
		try {
			return LocalDate.parse(text);
		}
		catch (DateTimeException ex) {
			throw new IllegalStateException("DataForSEO entry has an invalid date '" + text + "'");
		}
	}

	/** Hyphens are refused in keywords, so "wide-leg" is searched as "wide leg". */
	private static String keyword(String term) {
		if (FORBIDDEN.matcher(term).find()) {
			throw new IllegalArgumentException("DataForSEO does not accept the term '" + term + "'");
		}
		return term.replace('-', ' ').trim().replaceAll("\\s+", " ");
	}

	/** DataForSEO uses its own location codes. The lookup is free of charge and kept for the life of the process. */
	private int locationCode(String region) {
		Integer known = this.locationCodes.get(region);
		if (known != null) {
			return known;
		}
		String country = region.substring(0, 2).toLowerCase(Locale.ROOT);
		JsonNode task = task(read(call(
				() -> this.http.get().uri(BASE_PATH + "/locations/{country}", country).retrieve().body(String.class))));
		for (JsonNode location : task.path("result")) {
			if (location.path("geo_id").asString("").equalsIgnoreCase(region)
					&& location.path("location_code").isNumber()) {
				int code = location.path("location_code").asInt();
				this.locationCodes.put(region, code);
				return code;
			}
		}
		throw new ProviderUnavailableException("DataForSEO has no Google Trends location for " + region);
	}

	private static String call(Supplier<String> request) {
		try {
			return request.get();
		}
		catch (RestClientResponseException ex) {
			int status = ex.getStatusCode().value();
			String message = "DataForSEO returned HTTP " + status;
			if (status == 401 || status == 402 || status == 403 || status == 429) {
				throw new ProviderUnavailableException(message + " (login rejected or out of funds)");
			}
			throw new IllegalStateException(message);
		}
		catch (RestClientException ex) {
			throw new IllegalStateException("DataForSEO request failed: " + ex.getClass().getSimpleName());
		}
	}

	private JsonNode read(String raw) {
		try {
			return this.jsonMapper.readTree(raw == null ? "" : raw);
		}
		catch (JacksonException ex) {
			throw new IllegalStateException("DataForSEO response is not valid JSON");
		}
	}

	/** Returns the only task of a response. Errors come back as HTTP 200 with a status code in the body. */
	private static JsonNode task(JsonNode response) {
		check(response);
		JsonNode task = response.path("tasks").path(0);
		check(task);
		return task;
	}

	private static void check(JsonNode node) {
		int code = node.path("status_code").asInt(0);
		if (code == OK || code == NO_RESULTS) {
			return;
		}
		String message = "DataForSEO error " + code + ": " + node.path("status_message").asString("no message");
		if (ACCOUNT_ERRORS.contains(code)) {
			throw new ProviderUnavailableException(message);
		}
		throw new IllegalStateException(message);
	}

	/** What is stored in {@code provider_responses.payload}. */
	record Payload(List<String> terms, JsonNode response) {
	}

}
