package com.luxuryforecast.trend.ingest;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.luxuryforecast.trend.provider.WeeklyPoint;
import com.luxuryforecast.trend.trends.Trend;
import com.luxuryforecast.trend.trends.TrendInterest;
import com.luxuryforecast.trend.trends.TrendInterestRepository;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes normalized series into {@code trend_interest}. Each write <b>replaces</b> the term's series for the region;
 * it never appends, because every download is scaled within itself.
 */
@Component
class TrendSeriesWriter {

	private final TrendInterestRepository interest;

	TrendSeriesWriter(TrendInterestRepository interest) {
		this.interest = interest;
	}

	/** @param trendsByLowerLabel tracked terms keyed by lower-case label; series for other terms are rejected */
	@Transactional
	public void replace(String region, Map<String, List<WeeklyPoint>> series, Map<String, Trend> trendsByLowerLabel) {
		series.forEach((term, points) -> {
			Trend trend = trendsByLowerLabel.get(term.toLowerCase(Locale.ROOT));
			if (trend == null) {
				throw new IllegalArgumentException("'" + term + "' is not a tracked term");
			}
			this.interest.deleteSeries(trend.getId(), region);
			this.interest.saveAll(points.stream()
				.map(p -> new TrendInterest(trend, p.weekStart(), region, p.value()))
				.toList());
		});
	}

}
