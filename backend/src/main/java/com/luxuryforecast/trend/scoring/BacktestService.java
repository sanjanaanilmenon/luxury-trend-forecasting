package com.luxuryforecast.trend.scoring;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.trends.TrendInterest;
import com.luxuryforecast.trend.trends.TrendInterestRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Measures prediction accuracy (requirements section 12): replays the scorer as of each past week and checks whether the
 * terms it would have flagged as rising had higher interest later.
 * <p>
 * The hit rate means little alone, since in a growing market most terms rise. It is reported next to the base rate: how
 * often any term rose over the same horizon, flagged or not.
 * <p>
 * The scorer sees only the weeks up to the week being judged. Terms are flagged by growth and duration, not by the
 * score: the score includes the level, and stored levels are relative to the anchor's mean over the whole window, later
 * weeks included. Growth and duration are ratios, so that factor cancels out (except when a baseline is below 1, where
 * the scorer uses 1).
 * <p>
 * Observations from neighbouring weeks overlap, so there is less independent evidence than their number suggests.
 */
@Service
public class BacktestService {

	private final TrendInterestRepository interest;

	BacktestService(TrendInterestRepository interest) {
		this.interest = interest;
	}

	@Transactional(readOnly = true)
	public BacktestResult run(String region, Parameters parameters) {
		Map<String, List<Double>> byTerm = new LinkedHashMap<>();
		for (TrendInterest point : this.interest.findSeriesForRegion(region)) {
			byTerm.computeIfAbsent(point.getTrend().getLabel(), t -> new ArrayList<>()).add(point.getInterest());
		}
		List<TermResult> terms = new ArrayList<>();
		byTerm.forEach((term, series) -> terms.add(replay(term, series, parameters)));
		return summarize(region, parameters, terms);
	}

	static TermResult replay(String term, List<Double> series, Parameters parameters) {
		int observations = 0;
		int rises = 0;
		int flagged = 0;
		int hits = 0;
		for (int seen = TrendScorer.MIN_WEEKS; seen + parameters.horizonWeeks() <= series.size(); seen++) {
			Map<String, Double> known = TrendScorer.score(series.subList(0, seen)).orElseThrow().components();
			boolean rose = rose(known.get("level"), series.subList(seen, seen + parameters.horizonWeeks()),
					parameters.minRise());
			observations++;
			rises += rose ? 1 : 0;
			if (known.get("growth") >= parameters.minGrowth()
					&& known.get("durationWeeks") >= parameters.minDurationWeeks()) {
				flagged++;
				hits += rose ? 1 : 0;
			}
		}
		return new TermResult(term, observations, rises, flagged, hits);
	}

	/** Compares means of the same length, so one good week inside the horizon does not count as a rise. */
	private static boolean rose(double level, List<Double> future, double minRise) {
		int n = future.size();
		double later = future.subList(Math.max(0, n - TrendScorer.RECENT_WEEKS), n)
			.stream()
			.mapToDouble(Double::doubleValue)
			.average()
			.orElse(0);
		return later > level * (1 + minRise);
	}

	static BacktestResult summarize(String region, Parameters parameters, List<TermResult> terms) {
		int observations = terms.stream().mapToInt(TermResult::observations).sum();
		int flagged = terms.stream().mapToInt(TermResult::flagged).sum();
		Double hitRate = rate(terms.stream().mapToInt(TermResult::hits).sum(), flagged);
		Double baseRate = rate(terms.stream().mapToInt(TermResult::rises).sum(), observations);
		int flaggedTerms = (int) terms.stream().filter(t -> t.flagged() > 0).count();
		Double lift = (hitRate == null || baseRate == null || baseRate == 0) ? null : hitRate / baseRate;
		return new BacktestResult(region, parameters, observations, flagged, flaggedTerms, hitRate, baseRate, lift,
				terms);
	}

	private static Double rate(int part, int total) {
		return (total == 0) ? null : (double) part / total;
	}

	/**
	 * @param horizonWeeks how far ahead to look
	 * @param minGrowth growth over the baseline from which a term is flagged; 0.15 is 15%
	 * @param minDurationWeeks weeks the rise must have lasted to be flagged
	 * @param minRise how much higher later interest must be to count as a rise; 0.1 is 10%
	 */
	public record Parameters(int horizonWeeks, double minGrowth, int minDurationWeeks, double minRise) {
	}

	/**
	 * @param observations term and week pairs that could be judged
	 * @param rises observations followed by a rise
	 * @param flagged observations flagged as rising
	 * @param hits flagged observations followed by a rise
	 */
	public record TermResult(String term, int observations, int rises, int flagged, int hits) {
	}

	/**
	 * @param hitRate share of flagged observations followed by a rise; null when nothing was flagged
	 * @param baseRate share of all observations followed by a rise; null when the series are too short
	 * @param lift hit rate divided by base rate; above 1 the flags beat chance
	 */
	public record BacktestResult(String region, Parameters parameters, int observations, int flagged, int flaggedTerms,
			Double hitRate, Double baseRate, Double lift, List<TermResult> terms) {
	}

}
