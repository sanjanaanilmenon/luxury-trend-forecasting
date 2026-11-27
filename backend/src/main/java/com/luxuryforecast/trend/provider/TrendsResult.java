package com.luxuryforecast.trend.provider;

import java.util.List;
import java.util.Map;

/** Weekly series keyed by term, oldest week first, as returned by the provider (not yet rescaled). */
public record TrendsResult(Map<String, List<WeeklyPoint>> series) {

	public TrendsResult {
		series = Map.copyOf(series);
	}

}
