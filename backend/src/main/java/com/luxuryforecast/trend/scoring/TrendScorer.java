package com.luxuryforecast.trend.scoring;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Scores a weekly interest series (oldest first) from three parts, so sustained rises beat one-week spikes:
 * <ul>
 * <li><b>level</b>: mean of the last {@value #RECENT_WEEKS} weeks</li>
 * <li><b>growth</b>: recent mean relative to the baseline (the {@value #BASELINE_WEEKS} weeks before)</li>
 * <li><b>duration</b>: consecutive latest weeks above the baseline</li>
 * </ul>
 * A rise of one week or less has its growth discounted. Weights and normalization are first guesses; tune them
 * with the backtest described in requirements section 12.
 */
public final class TrendScorer {

	static final int RECENT_WEEKS = 4;

	static final int BASELINE_WEEKS = 12;

	static final int MIN_WEEKS = RECENT_WEEKS + 4;

	static final int MAX_DURATION_WEEKS = 12;

	static final double LEVEL_WEIGHT = 0.35;

	static final double GROWTH_WEIGHT = 0.40;

	static final double DURATION_WEIGHT = 0.25;

	static final double SPIKE_DISCOUNT = 0.5;

	/** Level that counts as full marks; after anchor rescaling 100 is the anchor's average week. */
	static final double LEVEL_FULL = 100;

	/** Growth that counts as full marks: recent interest double the baseline. */
	static final double GROWTH_FULL = 1.0;

	private TrendScorer() {
	}

	public static Optional<ScoreResult> score(List<Double> series) {
		int n = series.size();
		if (n < MIN_WEEKS) {
			return Optional.empty();
		}
		double recent = mean(series.subList(n - RECENT_WEEKS, n));
		double baseline = mean(series.subList(Math.max(0, n - RECENT_WEEKS - BASELINE_WEEKS), n - RECENT_WEEKS));
		double growth = (recent - baseline) / Math.max(baseline, 1.0);

		int duration = 0;
		for (int i = n - 1; i >= 0 && duration < MAX_DURATION_WEEKS && series.get(i) > baseline; i--) {
			duration++;
		}

		double levelPart = clamp(recent / LEVEL_FULL);
		double growthPart = clamp(growth / GROWTH_FULL) * ((duration <= 1) ? SPIKE_DISCOUNT : 1.0);
		double durationPart = (double) duration / MAX_DURATION_WEEKS;
		double score = 100 * (LEVEL_WEIGHT * levelPart + GROWTH_WEIGHT * growthPart + DURATION_WEIGHT * durationPart);

		Map<String, Double> components = new LinkedHashMap<>();
		components.put("level", recent);
		components.put("baseline", baseline);
		components.put("growth", growth);
		components.put("durationWeeks", (double) duration);
		components.put("levelPart", levelPart);
		components.put("growthPart", growthPart);
		components.put("durationPart", durationPart);
		return Optional.of(new ScoreResult(round(score), components));
	}

	private static double mean(List<Double> values) {
		return values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
	}

	private static double clamp(double v) {
		return Math.max(0, Math.min(1, v));
	}

	private static double round(double v) {
		return Math.round(v * 100) / 100.0;
	}

	/** @param components the parts of the score, stored in {@code trend_scores.components} */
	public record ScoreResult(double score, Map<String, Double> components) {
	}

}
