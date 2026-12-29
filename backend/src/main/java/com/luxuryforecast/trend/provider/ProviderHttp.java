package com.luxuryforecast.trend.provider;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.client.JdkClientHttpRequestFactory;

/** HTTP timeouts shared by the providers, so a hanging API cannot block ingestion. */
final class ProviderHttp {

	private ProviderHttp() {
	}

	static JdkClientHttpRequestFactory requestFactory(Duration readTimeout) {
		var factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
		factory.setReadTimeout(readTimeout);
		return factory;
	}

}
