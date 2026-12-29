package com.luxuryforecast.trend.content;

import java.time.Duration;
import java.util.List;

import org.springframework.util.unit.DataSize;

/** Settings for client tests: every source on, small limits. */
final class TestContentProperties {

	static final String USER_AGENT = "test-agent/1.0";

	private TestContentProperties() {
	}

	static ContentProperties create() {
		return create("yt-key", "reddit-id", "reddit-secret");
	}

	static ContentProperties create(String youtubeKey, String redditId, String redditSecret) {
		return new ContentProperties(USER_AGENT, Duration.ofSeconds(2), Duration.ofSeconds(2), DataSize.ofKilobytes(4),
				10, 100, 120, 14, new ContentProperties.Rss(true),
				new ContentProperties.Youtube(youtubeKey, "https://yt.test", List.of("q one", "q two", "q three"), 2, 5, 7),
				new ContentProperties.Reddit(redditId, redditSecret, "https://auth.test", "https://oauth.test",
						List.of("fashion", "handbags"), 5),
				new ContentProperties.Wikimedia(true, "https://wiki.test", "en.wikipedia", 30, 10));
	}

}
