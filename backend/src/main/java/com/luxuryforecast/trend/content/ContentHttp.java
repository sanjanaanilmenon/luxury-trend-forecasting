package com.luxuryforecast.trend.content;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** What the source clients share: timeouts, the User-Agent, a response size cap and partial failures. */
final class ContentHttp {

	private static final Logger log = LoggerFactory.getLogger(ContentHttp.class);

	private ContentHttp() {
	}

	/** @param followRedirects only for requests that carry no credentials */
	static RestClient.Builder builder(ContentProperties props, boolean followRedirects) {
		var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
			.connectTimeout(props.connectTimeout())
			.followRedirects(followRedirects ? HttpClient.Redirect.NORMAL : HttpClient.Redirect.NEVER)
			.build());
		factory.setReadTimeout(props.readTimeout());
		return RestClient.builder().requestFactory(factory);
	}

	static RestClient build(RestClient.Builder builder, ContentProperties props) {
		return builder.defaultHeader(HttpHeaders.USER_AGENT, props.userAgent()).build();
	}

	static byte[] read(RestClient.RequestHeadersSpec<?> request, ContentProperties props) {
		int max = Math.toIntExact(props.maxResponseSize().toBytes());
		try {
			return request.exchange((req, response) -> {
				int status = response.getStatusCode().value();
				if (status < 200 || status > 299) {
					throw new ContentSourceException("HTTP " + status, status);
				}
				InputStream body = response.getBody();
				byte[] bytes = body.readNBytes(max);
				if (bytes.length == max && body.read() != -1) {
					body.close(); // stops the download; otherwise the rest would be drained
					throw new ContentSourceException("Response is larger than " + props.maxResponseSize());
				}
				return bytes;
			});
		}
		catch (RestClientException ex) {
			Throwable cause = (ex.getCause() instanceof IOException io) ? io : ex;
			throw new ContentSourceException("Request failed: " + cause.getClass().getSimpleName());
		}
	}

	static JsonNode readJson(RestClient.RequestHeadersSpec<?> request, ContentProperties props, JsonMapper mapper) {
		try {
			return mapper.readTree(read(request, props));
		}
		catch (JacksonException ex) {
			throw new ContentSourceException("Response is not valid JSON");
		}
	}

	/** Runs one request per item. A failed item does not lose the others; fails only when nothing was read. */
	static List<FetchedArticle> fetchEach(List<String> items, Function<String, List<FetchedArticle>> request) {
		List<FetchedArticle> articles = new ArrayList<>();
		ContentSourceException failure = null;
		for (String item : items) {
			try {
				articles.addAll(request.apply(item));
			}
			catch (ContentSourceException ex) {
				log.warn("Could not read '{}': {}", item, ex.getMessage());
				failure = ex;
			}
		}
		if (articles.isEmpty() && failure != null) {
			throw failure;
		}
		return articles;
	}

}
