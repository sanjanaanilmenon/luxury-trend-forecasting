package com.luxuryforecast.trend.content;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Wikimedia Pageviews API: human views of the Wikipedia article titled like the brand. A brand whose article has
 * another title (for example with a disambiguation suffix) gets the views of whatever page has its name, or none.
 */
@Component
class WikimediaPageviews implements BrandAttentionSource {

	private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;

	private final ContentProperties props;

	private final ContentProperties.Wikimedia settings;

	private final JsonMapper jsonMapper;

	private final RestClient http;

	@Autowired
	WikimediaPageviews(ContentProperties props, JsonMapper jsonMapper) {
		this(props, jsonMapper, ContentHttp.builder(props, false));
	}

	WikimediaPageviews(ContentProperties props, JsonMapper jsonMapper, RestClient.Builder http) {
		this.props = props;
		this.settings = props.wikimedia();
		this.jsonMapper = jsonMapper;
		this.http = ContentHttp.build(http.baseUrl(this.settings.baseUrl()), props);
	}

	@Override
	public boolean enabled() {
		return this.settings.enabled();
	}

	@Override
	public Map<LocalDate, Long> dailyViews(String brand, LocalDate from, LocalDate to) {
		JsonNode root;
		try {
			root = ContentHttp.readJson(this.http.get()
				.uri(uri -> uri
					.path("/api/rest_v1/metrics/pageviews/per-article/{project}/all-access/user/{title}/daily/{from}/{to}")
					.build(this.settings.project(), pageTitle(brand), DAY.format(from) + "00", DAY.format(to) + "00")),
					this.props, this.jsonMapper);
		}
		catch (ContentSourceException ex) {
			if (ex.status() == 404) {
				return Map.of(); // no such page, or no data for these days yet
			}
			throw ex;
		}
		Map<LocalDate, Long> views = new TreeMap<>();
		for (JsonNode item : root.path("items")) {
			String timestamp = item.path("timestamp").asString("");
			if (timestamp.length() < 8 || !item.path("views").isNumber()) {
				continue;
			}
			try {
				views.put(LocalDate.parse(timestamp.substring(0, 8), DAY), item.path("views").asLong());
			}
			catch (DateTimeParseException ex) {
				throw new ContentSourceException("Invalid timestamp in the page view data");
			}
		}
		return views;
	}

	/** Titles are case-sensitive after the first letter, so a brand typed in lower case is capitalized. */
	static String pageTitle(String brand) {
		String[] words = brand.trim().split("\\s+");
		if (brand.equals(brand.toLowerCase(Locale.ROOT))) {
			for (int i = 0; i < words.length; i++) {
				words[i] = StringUtils.capitalize(words[i]);
			}
		}
		return StringUtils.capitalize(String.join("_", words));
	}

}
