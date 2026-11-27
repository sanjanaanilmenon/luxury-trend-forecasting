package com.luxuryforecast.trend.scoring;

import java.time.Instant;
import java.util.List;

import com.luxuryforecast.trend.trends.Trend;
import com.luxuryforecast.trend.trends.TrendInterest;
import com.luxuryforecast.trend.trends.TrendInterestRepository;
import com.luxuryforecast.trend.trends.TrendRepository;
import com.luxuryforecast.trend.trends.TrendScore;
import com.luxuryforecast.trend.trends.TrendScoreRepository;
import com.luxuryforecast.trend.trends.TrendStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Scores every active term in a region from its stored weekly series. */
@Service
public class TrendScoringService {

	private static final Logger log = LoggerFactory.getLogger(TrendScoringService.class);

	private final TrendRepository trends;

	private final TrendInterestRepository interest;

	private final TrendScoreRepository scores;

	TrendScoringService(TrendRepository trends, TrendInterestRepository interest, TrendScoreRepository scores) {
		this.trends = trends;
		this.interest = interest;
		this.scores = scores;
	}

	/** Returns the number of terms scored. */
	@Transactional
	@CacheEvict(cacheNames = { "topTrends", "regions" }, allEntries = true)
	public int scoreRegion(String region) {
		Instant now = Instant.now();
		int scored = 0;
		for (Trend trend : this.trends.findByStatus(TrendStatus.ACTIVE)) {
			List<Double> series = this.interest.findByTrendIdAndRegionOrderByWeekStartAsc(trend.getId(), region)
				.stream()
				.map(TrendInterest::getInterest)
				.toList();
			var result = TrendScorer.score(series);
			if (result.isPresent()) {
				this.scores.save(new TrendScore(trend, region, now, result.get().score(), result.get().components()));
				scored++;
			}
		}
		log.info("Scored {} terms in {}", scored, region);
		return scored;
	}

}
