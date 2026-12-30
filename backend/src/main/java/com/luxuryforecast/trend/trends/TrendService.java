package com.luxuryforecast.trend.trends;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import com.luxuryforecast.trend.common.NotFoundException;
import com.luxuryforecast.trend.common.PageResponse;
import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.content.TrendArticleRepository;
import com.luxuryforecast.trend.region.RegionDataLookup;
import com.luxuryforecast.trend.region.RegionDataLookup.RegionData;
import com.luxuryforecast.trend.trends.TrendDtos.ArticleRef;
import com.luxuryforecast.trend.trends.TrendDtos.InterestPoint;
import com.luxuryforecast.trend.trends.TrendDtos.ScorePoint;
import com.luxuryforecast.trend.trends.TrendDtos.ScoreView;
import com.luxuryforecast.trend.trends.TrendDtos.TrendDetail;
import com.luxuryforecast.trend.trends.TrendDtos.TrendHistory;
import com.luxuryforecast.trend.trends.TrendDtos.TrendsResponse;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TrendService {

	/** Label shown with every trend value (requirements section 9.1). */
	public static final String SOURCE_LABEL = "Source: Google Trends";

	private static final int ARTICLES_PER_TREND = 10;

	private final TrendRepository trends;

	private final TrendInterestRepository interest;

	private final TrendScoreRepository scores;

	private final TrendArticleRepository trendArticles;

	private final RegionDataLookup regionData;

	private final List<String> presetRegions;

	TrendService(TrendRepository trends, TrendInterestRepository interest, TrendScoreRepository scores,
			TrendArticleRepository trendArticles, RegionDataLookup regionData, AppProperties props) {
		this.trends = trends;
		this.interest = interest;
		this.scores = scores;
		this.trendArticles = trendArticles;
		this.regionData = regionData;
		this.presetRegions = props.trends().presetRegions();
	}

	/**
	 * Without {@link TrendsResponse#regionStatus()}. A result without scores is not cached, so it cannot hide the first
	 * data of a region. Regions pulled on demand only list the terms that were pulled.
	 */
	@Cacheable(cacheNames = "topTrends", key = "#region + ':' + #category + ':' + #page + ':' + #size",
			unless = "!#result.hasScores()")
	public TrendsResponse topTrends(String region, TrendCategory category, int page, int size) {
		PageRequest request = PageRequest.of(page, size);
		var result = this.presetRegions.contains(region) ? this.trends.findTopTrends(region, category, request)
				: this.trends.findScoredTrends(region, category, request);
		Instant lastUpdated = this.regionData.find(region).map(RegionData::updatedAt).orElse(null);
		return new TrendsResponse(region, lastUpdated, SOURCE_LABEL, PageResponse.of(result), null);
	}

	public TrendDetail detail(long id, String region) {
		Trend trend = this.trends.findById(id).orElseThrow(() -> new NotFoundException("Trend", id));
		ScoreView latest = this.scores.findFirstByTrendIdAndRegionOrderByScoredAtDesc(id, region)
			.map(s -> new ScoreView(s.getScore(), s.getComponents(), s.getScoredAt()))
			.orElse(null);
		List<ArticleRef> articles = this.trendArticles.findForTrend(id, Limit.of(ARTICLES_PER_TREND))
			.stream()
			.map(ta -> new ArticleRef(ta.getArticle().getId(), ta.getArticle().getTitle(), ta.getArticle().getUrl(),
					ta.getArticle().getSource().getName(), ta.getArticle().getPublishedAt(), ta.getRelevance()))
			.toList();
		return new TrendDetail(trend.getId(), trend.getLabel(), trend.getCategory(), trend.getStatus(),
				trend.getFirstSeenAt(), region, latest, articles);
	}

	public TrendHistory history(long id, String region, int weeks) {
		if (!this.trends.existsById(id)) {
			throw new NotFoundException("Trend", id);
		}
		LocalDate from = LocalDate.now(ZoneOffset.UTC).minusWeeks(weeks);
		List<InterestPoint> points = this.interest
			.findByTrendIdAndRegionAndWeekStartGreaterThanEqualOrderByWeekStartAsc(id, region, from)
			.stream()
			.map(i -> new InterestPoint(i.getWeekStart(), i.getInterest()))
			.toList();
		Instant scoresFrom = from.atStartOfDay(ZoneOffset.UTC).toInstant();
		List<ScorePoint> scorePoints = this.scores
			.findByTrendIdAndRegionAndScoredAtGreaterThanEqualOrderByScoredAtAsc(id, region, scoresFrom)
			.stream()
			.map(s -> new ScorePoint(s.getScoredAt(), s.getScore()))
			.toList();
		return new TrendHistory(id, region, points, scorePoints);
	}

}
