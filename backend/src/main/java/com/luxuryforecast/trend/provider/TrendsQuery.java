package com.luxuryforecast.trend.provider;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Terms (including the anchor, when one is needed), an ISO 3166-2 region and an inclusive weekly date range. */
public record TrendsQuery(List<String> terms, String region, LocalDate from, LocalDate to) {

	public TrendsQuery {
		terms = List.copyOf(terms);
	}

	/** Cache key for {@code provider_responses}: independent of term order and case. */
	public String requestKey() {
		String termKey = this.terms.stream()
			.map(t -> t.toLowerCase(Locale.ROOT))
			.sorted()
			.collect(Collectors.joining(","));
		return termKey + "|" + this.region + "|" + this.from + "|" + this.to;
	}

}
