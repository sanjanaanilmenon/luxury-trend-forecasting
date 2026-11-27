package com.luxuryforecast.trend.ingest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.provider.WeeklyPoint;

/**
 * Puts series from different requests on one scale. Web-based providers scale 0-100 within each request, so every
 * request includes the same anchor term over the same window. Each term is divided by the anchor's mean in its own
 * request and multiplied by 100: a value of 100 means "as searched as the anchor's average week".
 */
public final class AnchorRescaler {

	private AnchorRescaler() {
	}

	/** Returns the tracked terms' rescaled series; the anchor itself is dropped. */
	public static Map<String, List<WeeklyPoint>> rescale(Map<String, List<WeeklyPoint>> series, String anchorTerm) {
		String anchorKey = series.keySet()
			.stream()
			.filter(k -> k.equalsIgnoreCase(anchorTerm))
			.findFirst()
			.orElseThrow(() -> new IllegalArgumentException("Anchor term '" + anchorTerm + "' missing from series"));
		double anchorMean = series.get(anchorKey).stream().mapToDouble(WeeklyPoint::value).average().orElse(0);
		if (anchorMean <= 0) {
			throw new IllegalArgumentException("Anchor term '" + anchorTerm + "' has no search interest");
		}
		double factor = 100.0 / anchorMean;
		Map<String, List<WeeklyPoint>> out = new LinkedHashMap<>();
		series.forEach((term, points) -> {
			if (!term.equals(anchorKey)) {
				out.put(term, points.stream().map(p -> new WeeklyPoint(p.weekStart(), p.value() * factor)).toList());
			}
		});
		return out;
	}

}
