package com.luxuryforecast.trend.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the {@code app.*} settings in application.yaml. */
@ConfigurationProperties("app")
public record AppProperties(Jwt jwt, Internal internal, Cors cors, Trends trends) {

	public record Jwt(String secret, Duration ttl) {
	}

	public record Internal(String secret) {
	}

	public record Cors(List<String> allowedOrigins) {
	}

	/**
	 * @param provider active {@code TrendsProvider} name
	 * @param anchorTerm shared term added to every request of a provider that scales per request
	 * @param defaultRegion region used when a request names none
	 * @param presetRegions regions pulled on the weekly schedule
	 * @param historyWeeks length of the weekly window requested from the provider
	 * @param responseCacheTtl lifetime of rows in {@code provider_responses}
	 */
	public record Trends(String provider, String anchorTerm, String defaultRegion, List<String> presetRegions,
			int historyWeeks, Duration responseCacheTtl) {
	}

}
