package com.luxuryforecast.trend.competitor;

import java.util.ArrayList;
import java.util.List;

/**
 * Rolling-baseline z-score (pipeline step 7): each day's count compared with the mean and standard deviation of
 * the {@value #WINDOW_DAYS} days before it. Called when daily mention counts are stored.
 */
public final class SpikeDetector {

	static final int WINDOW_DAYS = 28;

	static final int MIN_HISTORY_DAYS = 7;

	/** z-score at or above which a day is highlighted as a spike. */
	public static final double SPIKE_THRESHOLD = 2.0;

	/**
	 * Smallest deviation used, in mentions. Without it a brand with a flat baseline could never spike, and one stray
	 * mention of a rarely named brand would.
	 */
	static final double MIN_STANDARD_DEVIATION = 1.0;

	private SpikeDetector() {
	}

	/** Returns one z-score per day, oldest first; null where there is not yet enough history. */
	public static List<Double> zScores(List<Integer> dailyCounts) {
		List<Double> out = new ArrayList<>(dailyCounts.size());
		for (int i = 0; i < dailyCounts.size(); i++) {
			List<Integer> window = dailyCounts.subList(Math.max(0, i - WINDOW_DAYS), i);
			if (window.size() < MIN_HISTORY_DAYS) {
				out.add(null);
				continue;
			}
			double mean = window.stream().mapToInt(Integer::intValue).average().orElse(0);
			double variance = window.stream().mapToDouble(c -> (c - mean) * (c - mean)).sum() / window.size();
			double std = Math.max(Math.sqrt(variance), MIN_STANDARD_DEVIATION);
			out.add((dailyCounts.get(i) - mean) / std);
		}
		return out;
	}

}
