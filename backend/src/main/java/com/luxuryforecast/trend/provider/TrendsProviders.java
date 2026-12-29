package com.luxuryforecast.trend.provider;

import java.util.List;
import java.util.Optional;

import com.luxuryforecast.trend.config.AppProperties;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** The configured primary provider and the optional fallback used when the primary cannot serve a region. */
@Component
public class TrendsProviders {

	private static final String NONE = "none";

	private final TrendsProvider primary;

	private final TrendsProvider fallback;

	TrendsProviders(List<TrendsProvider> providers, AppProperties props) {
		String primaryName = props.trends().provider();
		String fallbackName = props.trends().fallbackProvider();
		this.primary = find(providers, primaryName);
		boolean noFallback = !StringUtils.hasText(fallbackName) || fallbackName.equals(NONE)
				|| fallbackName.equals(primaryName);
		this.fallback = noFallback ? null : find(providers, fallbackName);
	}

	private static TrendsProvider find(List<TrendsProvider> providers, String name) {
		return providers.stream()
			.filter(p -> p.name().equals(name))
			.findFirst()
			.orElseThrow(() -> new IllegalStateException(
					"Unknown trends provider '" + name + "'; use mock, csv, serpapi or dataforseo"));
	}

	public TrendsProvider primary() {
		return this.primary;
	}

	public Optional<TrendsProvider> fallback() {
		return Optional.ofNullable(this.fallback);
	}

}
