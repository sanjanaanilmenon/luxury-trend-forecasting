package com.luxuryforecast.trend.report;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Everything a report may state: scored trends and numbered sources. */
record ReportContext(String region, LocalDate date, List<TrendFacts> trends, List<SourceDoc> sources) {

	/** Keeps the first sources only; used to fit the token cap. */
	ReportContext withSources(int count) {
		return new ReportContext(this.region, this.date, this.trends.stream()
			.map(t -> new TrendFacts(t.label(), t.category(), t.score(), t.components(), t.recentInterest(),
					t.sources().stream().filter(i -> i <= count).toList()))
			.toList(), this.sources.subList(0, count));
	}

	/**
	 * @param components see {@code TrendScorer}
	 * @param recentInterest latest weekly values, oldest first
	 * @param sources indexes of the linked {@link SourceDoc}s
	 */
	record TrendFacts(String label, String category, double score, Map<String, Double> components,
			List<Double> recentInterest, List<Integer> sources) {

		double component(String name) {
			return this.components.getOrDefault(name, 0.0);
		}

	}

	/** @param index position in {@link ReportContext#sources}, starting at 1 */
	record SourceDoc(int index, Long articleId, String title, String url, String sourceName, LocalDate published,
			String excerpt) {

		Citation cite(int newIndex) {
			return new Citation(newIndex, this.articleId, this.title, this.url);
		}

	}

}
