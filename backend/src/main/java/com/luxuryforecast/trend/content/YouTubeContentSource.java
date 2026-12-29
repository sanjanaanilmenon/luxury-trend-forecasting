package com.luxuryforecast.trend.content;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Recent videos for the configured searches, through the YouTube Data API v3. The searches are general rather than
 * one per tracked brand: that would exceed the quota and make a brand look busier just because it was searched for.
 */
@Component
class YouTubeContentSource implements ContentSource {

	/** Identifies the {@code sources} row. */
	static final String SOURCE_URL = "https://www.youtube.com";

	private final ContentProperties props;

	private final ContentProperties.Youtube settings;

	private final JsonMapper jsonMapper;

	private final RestClient http;

	@Autowired
	YouTubeContentSource(ContentProperties props, JsonMapper jsonMapper) {
		this(props, jsonMapper, ContentHttp.builder(props, false));
	}

	YouTubeContentSource(ContentProperties props, JsonMapper jsonMapper, RestClient.Builder http) {
		this.props = props;
		this.settings = props.youtube();
		this.jsonMapper = jsonMapper;
		this.http = ContentHttp.build(http.baseUrl(this.settings.baseUrl()), props);
	}

	@Override
	public boolean supports(Source source) {
		return SOURCE_URL.equals(source.getUrl());
	}

	@Override
	public boolean enabled() {
		return this.settings.enabled();
	}

	@Override
	public List<FetchedArticle> fetch(Source source) {
		List<String> queries = this.settings.queries().stream().limit(this.settings.maxSearchesPerRun()).toList();
		return ContentHttp.fetchEach(queries, this::search);
	}

	private List<FetchedArticle> search(String query) {
		Instant after = Instant.now()
			.minus(Duration.ofDays(this.settings.lookbackDays()))
			.truncatedTo(ChronoUnit.SECONDS);
		// The key goes in a header so that it cannot end up in a logged URL.
		JsonNode root = ContentHttp.readJson(this.http.get()
			.uri(uri -> uri.path("/youtube/v3/search")
				.queryParam("part", "snippet")
				.queryParam("type", "video")
				.queryParam("order", "date")
				.queryParam("maxResults", this.settings.resultsPerSearch())
				.queryParam("publishedAfter", "{after}")
				.queryParam("q", "{q}")
				.build(after.toString(), query))
			.header("X-Goog-Api-Key", this.settings.apiKey()), this.props, this.jsonMapper);
		List<FetchedArticle> videos = new ArrayList<>();
		for (JsonNode item : root.path("items")) {
			String videoId = item.path("id").path("videoId").asString("");
			if (videoId.isEmpty()) {
				continue;
			}
			JsonNode snippet = item.path("snippet");
			videos.add(new FetchedArticle(SOURCE_URL + "/watch?v=" + videoId, snippet.path("title").asString(""),
					snippet.path("description").asString(""), instant(snippet.path("publishedAt").asString(""))));
		}
		return videos;
	}

	private static Instant instant(String value) {
		try {
			return Instant.parse(value);
		}
		catch (DateTimeParseException ex) {
			return null;
		}
	}

}
