package com.luxuryforecast.trend.report;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.luxuryforecast.trend.content.Article;
import com.luxuryforecast.trend.content.TrendArticle;
import com.luxuryforecast.trend.content.TrendArticleRepository;
import com.luxuryforecast.trend.report.ReportContext.SourceDoc;
import com.luxuryforecast.trend.report.ReportContext.TrendFacts;
import com.luxuryforecast.trend.trends.TrendDtos.TrendSummary;
import com.luxuryforecast.trend.trends.TrendInterest;
import com.luxuryforecast.trend.trends.TrendInterestRepository;
import com.luxuryforecast.trend.trends.TrendRepository;
import com.luxuryforecast.trend.trends.TrendScore;
import com.luxuryforecast.trend.trends.TrendScoreRepository;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Retrieval step of a report: the region's top trends and the articles linked to them. */
@Component
class ReportContextLoader {

	static final int INTEREST_WEEKS = 8;

	private final TrendRepository trends;

	private final TrendScoreRepository scores;

	private final TrendInterestRepository interest;

	private final TrendArticleRepository trendArticles;

	private final ReportProperties props;

	ReportContextLoader(TrendRepository trends, TrendScoreRepository scores, TrendInterestRepository interest,
			TrendArticleRepository trendArticles, ReportProperties props) {
		this.trends = trends;
		this.scores = scores;
		this.interest = interest;
		this.trendArticles = trendArticles;
		this.props = props;
	}

	@Transactional(readOnly = true)
	public ReportContext load(String region) {
		List<TrendFacts> facts = new ArrayList<>();
		Map<Long, SourceDoc> sources = new LinkedHashMap<>();
		for (TrendSummary trend : this.trends
			.findTopTrends(region, null, PageRequest.of(0, this.props.topTrends()))
			.getContent()) {
			if (trend.score() == null) {
				continue;
			}
			Map<String, Double> components = this.scores
				.findFirstByTrendIdAndRegionOrderByScoredAtDesc(trend.id(), region)
				.map(TrendScore::getComponents)
				.orElse(Map.of());
			facts.add(new TrendFacts(trend.label(), trend.category().name().toLowerCase(Locale.ROOT), trend.score(),
					components, recentInterest(trend.id(), region), sourcesFor(trend, sources)));
		}
		return new ReportContext(region, LocalDate.now(ZoneOffset.UTC), facts, List.copyOf(sources.values()));
	}

	private List<Double> recentInterest(long trendId, String region) {
		List<Double> series = this.interest.findByTrendIdAndRegionOrderByWeekStartAsc(trendId, region)
			.stream()
			.map(TrendInterest::getInterest)
			.toList();
		return series.subList(Math.max(0, series.size() - INTEREST_WEEKS), series.size());
	}

	/** Prefers relevant articles from credible sources; an article shared by two trends is one source. */
	private List<Integer> sourcesFor(TrendSummary trend, Map<Long, SourceDoc> sources) {
		List<Integer> indexes = new ArrayList<>();
		List<TrendArticle> linked = this.trendArticles.findForTrend(trend.id(), Limit.unlimited())
			.stream()
			.filter(ta -> ta.getArticle().getUrl().matches("(?i)https?://.+"))
			.sorted(Comparator.comparingDouble(ReportContextLoader::weight).reversed())
			.limit(this.props.articlesPerTrend())
			.toList();
		for (TrendArticle link : linked) {
			Article article = link.getArticle();
			SourceDoc source = sources.get(article.getId());
			if (source == null) {
				if (sources.size() >= this.props.maxSources()) {
					continue;
				}
				source = new SourceDoc(sources.size() + 1, article.getId(), article.getTitle(), article.getUrl(),
						article.getSource().getName(),
						(article.getPublishedAt() == null) ? null
								: LocalDate.ofInstant(article.getPublishedAt(), ZoneOffset.UTC),
						ArticleExcerpt.of(article.getContent(), trend.label(), this.props.excerptChars()));
				sources.put(article.getId(), source);
			}
			indexes.add(source.index());
		}
		return indexes;
	}

	private static double weight(TrendArticle link) {
		return link.getRelevance() * link.getArticle().getSource().getCredibilityWeight();
	}

}
