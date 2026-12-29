package com.luxuryforecast.trend.content;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RssContentSourceTest {

	private static final String URL = "https://feed.test/rss?outputType=xml";

	private static final Source FEED = new Source("Feed", SourceType.RSS, URL, 1);

	private MockRestServiceServer server;

	private RssContentSource source;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		this.server = MockRestServiceServer.bindTo(builder).build();
		this.source = new RssContentSource(TestContentProperties.create(), builder);
	}

	@Test
	void readsRssPreferringTheFullText() {
		respond("""
				<?xml version="1.0" encoding="UTF-8"?>
				<rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel>
				<title>t</title><link>https://feed.test</link><description>d</description>
				<item><title>Chlo\u00E9 bag</title><link>https://feed.test/a</link>
				<pubDate>Tue, 29 Dec 2026 08:00:00 +0000</pubDate><description>Excerpt</description>
				<content:encoded><![CDATA[<p>Full</p>]]></content:encoded></item>
				<item><title>Second</title><link>https://feed.test/b</link><description>Excerpt</description></item>
				</channel></rss>
				""");

		List<FetchedArticle> articles = this.source.fetch(FEED);

		this.server.verify();
		assertThat(articles).containsExactly(
				new FetchedArticle("https://feed.test/a", "Chlo\u00E9 bag", "<p>Full</p>",
						Instant.parse("2026-12-29T08:00:00Z")),
				new FetchedArticle("https://feed.test/b", "Second", "Excerpt", null));
	}

	@Test
	void refusesADoctype() {
		respond("""
				<?xml version="1.0"?><!DOCTYPE rss [<!ENTITY x SYSTEM "file:///etc/hostname">]>
				<rss version="2.0"><channel><title>&x;</title><link>https://feed.test</link><description>d</description>
				<item><title>&x;</title><link>https://feed.test/a</link></item></channel></rss>
				""");
		assertThatExceptionOfType(ContentSourceException.class).isThrownBy(() -> this.source.fetch(FEED))
			.withMessageContaining("Not a readable feed");
	}

	@Test
	void refusesALargeResponse() {
		respond("x".repeat(5000));
		assertThatExceptionOfType(ContentSourceException.class).isThrownBy(() -> this.source.fetch(FEED))
			.withMessageContaining("larger than");
	}

	@Test
	void refusesSomethingThatIsNotAFeed() {
		respond("<html><body>Just a moment</body></html>");
		assertThatExceptionOfType(ContentSourceException.class).isThrownBy(() -> this.source.fetch(FEED));
	}

	@Test
	void reportsHttpErrors() {
		this.server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));
		assertThatExceptionOfType(ContentSourceException.class).isThrownBy(() -> this.source.fetch(FEED))
			.withMessage("HTTP 403");
	}

	/** The size cap and redirects depend on the real HTTP client, which the mock server replaces. */
	@Test
	void stopsAnEndlessDownloadAndFollowsRedirects() throws IOException {
		HttpServer stub = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
		stub.createContext("/moved", exchange -> {
			exchange.getResponseHeaders().add("Location", "/endless");
			exchange.sendResponseHeaders(301, -1);
			exchange.close();
		});
		stub.createContext("/endless", exchange -> {
			exchange.sendResponseHeaders(200, 0);
			byte[] chunk = "x".repeat(1024).getBytes(StandardCharsets.UTF_8);
			try (exchange) {
				while (true) {
					exchange.getResponseBody().write(chunk);
				}
			}
			catch (IOException ex) {
				// the client hung up, as it should
			}
		});
		stub.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
		stub.start();
		try {
			Source moved = new Source("Moved", SourceType.RSS,
					"http://127.0.0.1:" + stub.getAddress().getPort() + "/moved", 1);
			RssContentSource real = new RssContentSource(TestContentProperties.create());
			assertThatExceptionOfType(ContentSourceException.class).isThrownBy(() -> real.fetch(moved))
				.withMessageContaining("larger than");
		}
		finally {
			stub.stop(0);
		}
	}

	private void respond(String body) {
		this.server.expect(requestTo(URL))
			.andExpect(header("User-Agent", TestContentProperties.USER_AGENT))
			.andRespond(withSuccess(body.getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_OCTET_STREAM));
	}

}
