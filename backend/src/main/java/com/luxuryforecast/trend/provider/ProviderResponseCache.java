package com.luxuryforecast.trend.provider;

import java.time.Instant;
import java.util.Optional;

import com.luxuryforecast.trend.config.AppProperties;

import org.springframework.stereotype.Component;

/** Read-through cache of raw provider responses in {@code provider_responses}. */
@Component
public class ProviderResponseCache {

	private final ProviderResponseRepository repository;

	private final ProviderQuota quota;

	private final AppProperties props;

	ProviderResponseCache(ProviderResponseRepository repository, ProviderQuota quota, AppProperties props) {
		this.repository = repository;
		this.quota = quota;
		this.props = props;
	}

	/**
	 * Returns the cached response for the query when one is still valid, otherwise calls the provider.
	 * @param onDemand true for a user-triggered pull, which stops earlier than the weekly run as the quota fills
	 * @throws ProviderUnavailableException when the quota is used up or the provider refuses requests
	 */
	public TrendsResult fetch(TrendsProvider provider, TrendsQuery query, boolean onDemand) {
		String key = query.requestKey();
		Optional<ProviderResponse> hit = this.repository
			.findFirstByProviderAndRequestKeyAndExpiresAtAfterOrderByFetchedAtDesc(provider.name(), key, Instant.now());
		if (hit.isPresent()) {
			return provider.parse(hit.get().getPayload());
		}
		provider.requestLimits().ifPresent(limits -> this.quota.acquire(provider.name(), limits, onDemand));
		String fresh = provider.fetchRaw(query);
		// Parse first, so a malformed response is never cached.
		TrendsResult result = provider.parse(fresh);
		store(provider.name(), key, query.region(), fresh);
		return result;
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
