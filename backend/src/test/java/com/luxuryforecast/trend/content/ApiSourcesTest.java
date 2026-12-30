package com.luxuryforecast.trend.content;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** YouTube, Reddit and Wikimedia clients against stubbed responses. */
class ApiSourcesTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);

	private final ContentProperties props = TestContentProperties.create();

	private RestClient.Builder builder;

	private MockRestServiceServer server;

	@BeforeEach
	void setUp() {
		this.builder = RestClient.builder();
		this.server = MockRestServiceServer.bindTo(this.builder).build();
	}

	@Test
	void youtubeStopsAtTheSearchLimitAndSurvivesOneFailure() {
		this.server.expect(queryParam("q", "q%20one")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
		this.server.expect(queryParam("q", "q%20two"))
			.andExpect(requestTo(startsWith("https://yt.test/youtube/v3/search?")))
			.andExpect(requestTo(not(containsString("yt-key"))))
			.andExpect(header("X-Goog-Api-Key", "yt-key"))
			.andExpect(queryParam("maxResults", "5"))
			.andRespond(json("""
					{"items":[{"id":{"kind":"youtube#channel"}},
					{"id":{"videoId":"abc"},"snippet":{"title":"Gucci &amp; co","description":"d",
					"publishedAt":"2026-12-28T10:00:00Z"}}]}"""));

		List<FetchedArticle> videos = new YouTubeContentSource(this.props, JSON, this.builder).fetch(null);

		this.server.verify();
		assertThat(videos).containsExactly(new FetchedArticle("https://www.youtube.com/watch?v=abc", "Gucci &amp; co",
				"d", Instant.parse("2026-12-28T10:00:00Z")));
	}

	@Test
	void redditSignsInThenReadsEachSubreddit() {
		this.server.expect(requestTo("https://auth.test/api/v1/access_token"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("Authorization", startsWith("Basic ")))
			.andExpect(header("User-Agent", TestContentProperties.USER_AGENT))
			.andExpect(content().string("grant_type=client_credentials"))
			.andRespond(json("{\"access_token\":\"tok\"}"));
		this.server.expect(requestTo("https://oauth.test/r/fashion/new?raw_json=1&limit=5"))
			.andExpect(header("Authorization", "Bearer tok"))
			.andRespond(json("""
					{"data":{"children":[
					{"data":{"permalink":"/r/fashion/1","title":"One","selftext":"text","created_utc":1798459200.0}},
					{"data":{"permalink":"/r/fashion/2","title":"Two","selftext":"[removed]"}},
					{"data":{"permalink":"/r/fashion/3","title":"Three","over_18":true}}]}}"""));
		this.server.expect(requestTo("https://oauth.test/r/handbags/new?raw_json=1&limit=5"))
			.andRespond(withStatus(HttpStatus.FORBIDDEN));

		List<FetchedArticle> posts = new RedditContentSource(this.props, JSON, this.builder).fetch(null);

		this.server.verify();
		assertThat(posts).containsExactly(
				new FetchedArticle("https://www.reddit.com/r/fashion/1", "One", "text",
						Instant.ofEpochSecond(1798459200)),
				new FetchedArticle("https://www.reddit.com/r/fashion/2", "Two", "", null));
	}

	@Test
	void redditFailsWithoutAToken() {
		this.server.expect(anything()).andRespond(json("{\"error\":\"invalid_grant\"}"));
		assertThatExceptionOfType(ContentSourceException.class)
			.isThrownBy(() -> new RedditContentSource(this.props, JSON, this.builder).fetch(null));
	}

	@Test
	void sourcesWithoutCredentialsAreDisabled() {
		ContentProperties blank = TestContentProperties.create(" ", "id", "");
		assertThat(new YouTubeContentSource(blank, JSON, this.builder).enabled()).isFalse();
		assertThat(new RedditContentSource(blank, JSON, this.builder).enabled()).isFalse();
		assertThat(new YouTubeContentSource(this.props, JSON, this.builder).enabled()).isTrue();
	}

	@Test
	void wikimediaReadsDailyViews() {
		this.server
			.expect(requestTo("https://wiki.test/api/rest_v1/metrics/pageviews/per-article/en.wikipedia/all-access/user/"
					+ "H%26M/daily/2026120100/2026120200"))
			.andExpect(header("User-Agent", TestContentProperties.USER_AGENT))
			.andRespond(json("""
					{"items":[{"timestamp":"2026120100","views":1227},{"timestamp":"2026120200","views":855}]}"""));
		assertThat(wikimedia().dailyViews("H&M", FROM, FROM.plusDays(1)))
			.isEqualTo(Map.of(FROM, 1227L, FROM.plusDays(1), 855L));
		this.server.verify();
	}

	@Test
	void wikimediaBrandWithoutAPageHasNoViewsButOtherErrorsFail() {
		this.server.expect(anything()).andRespond(withStatus(HttpStatus.NOT_FOUND));
		this.server.expect(anything()).andRespond(withException(new IOException("down")));
		WikimediaPageviews source = wikimedia();
		assertThat(source.dailyViews("Maison Example", FROM, FROM)).isEmpty();
		assertThatExceptionOfType(ContentSourceException.class).isThrownBy(() -> source.dailyViews("Gucci", FROM, FROM))
			.withMessage("Request failed: IOException");
	}

	@Test
	void wikimediaPageTitles() {
		assertThat(WikimediaPageviews.pageTitle("louis  vuitton")).isEqualTo("Louis_Vuitton");
		assertThat(WikimediaPageviews.pageTitle("Bottega Veneta")).isEqualTo("Bottega_Veneta");
		assertThat(WikimediaPageviews.pageTitle("The Row")).isEqualTo("The_Row");
	}

	private WikimediaPageviews wikimedia() {
		return new WikimediaPageviews(this.props, JSON, this.builder);
	}

	private static ResponseCreator json(String body) {
		return withSuccess(body, MediaType.APPLICATION_JSON);
	}

}
