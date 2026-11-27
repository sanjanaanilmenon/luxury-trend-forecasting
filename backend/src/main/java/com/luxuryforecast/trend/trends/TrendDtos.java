package com.luxuryforecast.trend.trends;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.common.PageResponse;

/** Response bodies for {@code /api/trends}. */
public final class TrendDtos {

	private TrendDtos() {
	}

	/** A row on the dashboard. {@code score} is null until the term has been scored in the region. */
	public record TrendSummary(Long id, String label, TrendCategory category, Double score, Instant scoredAt) {
	}

	/** @param dataLastUpdated when the region's scores were last computed, shown on the dashboard */
	public record TrendsResponse(String region, Instant dataLastUpdated, String source,
			PageResponse<TrendSummary> trends) {
	}

	public record ScoreView(double score, Map<String, Double> components, Instant scoredAt) {
	}

	public record ArticleRef(Long id, String title, String url, String sourceName, Instant publishedAt,
			double relevance) {
	}

	public record TrendDetail(Long id, String label, TrendCategory category, TrendStatus status, Instant firstSeenAt,
			String region, ScoreView latestScore, List<ArticleRef> articles) {
	}

	public record InterestPoint(LocalDate weekStart, double interest) {
	}

	public record ScorePoint(Instant scoredAt, double score) {
	}

	public record TrendHistory(Long trendId, String region, List<InterestPoint> interest, List<ScorePoint> scores) {
	}

}
