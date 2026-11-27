package com.luxuryforecast.trend.provider;

import java.time.Instant;
import java.util.Optional;

import com.luxuryforecast.trend.config.AppProperties;

import org.springframework.stereotype.Component;

/** Read-through cache of raw provider responses in {@code provider_responses}. */
@Component
public class ProviderResponseCache {

	private final ProviderResponseRepository repository;

	private final AppProperties props;

	ProviderResponseCache(ProviderResponseRepository repository, AppProperties props) {
		this.repository = repository;
		this.props = props;
	}

	/** Returns the cached response for the query when one is still valid, otherwise calls the provider. */
	public TrendsResult fetch(TrendsProvider provider, TrendsQuery query) {
		String key = query.requestKey();
		Optional<ProviderResponse> hit = this.repository
			.findFirstByProviderAndRequestKeyAndExpiresAtAfterOrderByFetchedAtDesc(provider.name(), key, Instant.now());
		String raw = hit.map(ProviderResponse::getPayload).orElseGet(() -> {
			String fresh = provider.fetchRaw(query);
			store(provider.name(), key, query.region(), fresh);
			return fresh;
		});
		return provider.parse(raw);
	}

	public void store(String provider, String requestKey, String region, String payloadJson) {
		Instant now = Instant.now();
		this.repository.save(new ProviderResponse(provider, requestKey, region, payloadJson, now,
				now.plus(this.props.trends().responseCacheTtl())));
	}

	/** Free database tiers cap storage, so expired responses are removed. */
	public int pruneExpired() {
		return this.repository.deleteExpiredBefore(Instant.now());
	}

}
