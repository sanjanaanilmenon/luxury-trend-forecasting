package com.luxuryforecast.trend.content;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Newest posts of the configured subreddits, through the Reddit API with application-only OAuth. */
@Component
class RedditContentSource implements ContentSource {

	/** Identifies the {@code sources} row, and is the base of post links. */
	static final String SOURCE_URL = "https://www.reddit.com";

	private static final Set<String> DELETED = Set.of("[removed]", "[deleted]");

	private final ContentProperties props;

	private final ContentProperties.Reddit settings;

	private final JsonMapper jsonMapper;

	private final RestClient http;

	@Autowired
	RedditContentSource(ContentProperties props, JsonMapper jsonMapper) {
		this(props, jsonMapper, ContentHttp.builder(props, false));
	}

	RedditContentSource(ContentProperties props, JsonMapper jsonMapper, RestClient.Builder http) {
		this.props = props;
		this.settings = props.reddit();
		this.jsonMapper = jsonMapper;
		this.http = ContentHttp.build(http, props);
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
		// Tokens last longer than a run and runs are a day apart, so there is nothing to gain from keeping one.
		String token = accessToken();
		return ContentHttp.fetchEach(this.settings.subreddits(), subreddit -> newest(subreddit, token));
	}

	private String accessToken() {
		JsonNode root = ContentHttp.readJson(this.http.post()
			.uri(this.settings.authUrl() + "/api/v1/access_token")
			.headers(h -> h.setBasicAuth(this.settings.clientId(), this.settings.clientSecret()))
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body("grant_type=client_credentials"), this.props, this.jsonMapper);
		String token = root.path("access_token").asString("");
		if (token.isEmpty()) {
			throw new ContentSourceException("Reddit returned no access token");
		}
		return token;
	}

	private List<FetchedArticle> newest(String subreddit, String token) {
		JsonNode root = ContentHttp.readJson(this.http.get()
			.uri(this.settings.baseUrl() + "/r/{subreddit}/new?raw_json=1&limit={limit}", subreddit,
					this.settings.postsPerSubreddit())
			.headers(h -> h.setBearerAuth(token)), this.props, this.jsonMapper);
		List<FetchedArticle> posts = new ArrayList<>();
		for (JsonNode child : root.path("data").path("children")) {
			JsonNode post = child.path("data");
			String permalink = post.path("permalink").asString("");
			if (!permalink.startsWith("/") || post.path("over_18").asBoolean(false)) {
				continue;
			}
			String text = post.path("selftext").asString("");
			JsonNode created = post.path("created_utc");
			posts.add(new FetchedArticle(SOURCE_URL + permalink, post.path("title").asString(""),
					DELETED.contains(text) ? "" : text,
					created.isNumber() ? Instant.ofEpochSecond((long) created.asDouble()) : null));
		}
		return posts;
	}

}
