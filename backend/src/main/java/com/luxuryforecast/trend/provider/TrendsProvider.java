package com.luxuryforecast.trend.provider;

import java.util.Optional;

/**
 * Source of weekly Google Trends search interest (requirements section 9.1). The active implementation is chosen
 * with {@code app.trends.provider} and {@code app.trends.fallback-provider}: {@code mock}, {@code csv},
 * {@code serpapi} or {@code dataforseo}. Use them through {@link TrendsProviders}.
 * <p>
 * Fetching and parsing are separate so the raw response can be cached in {@code provider_responses} and parsed
 * again from the cache.
 */
public interface TrendsProvider {

	/** Stored in {@code provider_responses.provider}. */
	String name();

	/**
	 * True for web-based providers that scale 0-100 within each request; their requests must include the anchor
	 * term. False for a provider that scales consistently across requests.
	 */
	boolean requiresAnchor();

	/** Maximum terms per request, including the anchor term (5 for web-based providers). */
	int maxTermsPerRequest();

	/** False when data arrives another way (the manual CSV import) and scheduled ingestion should only rescore. */
	default boolean supportsAutomatedFetch() {
		return true;
	}

	/** Quota enforced before each {@link #fetchRaw}; empty when requests are free and unlimited. */
	default Optional<RequestLimits> requestLimits() {
		return Optional.empty();
	}

	/** Calls the provider and returns its raw response as JSON. */
	String fetchRaw(TrendsQuery query);

	/** Parses a raw response produced by {@link #fetchRaw}. */
	TrendsResult parse(String rawPayload);

}
