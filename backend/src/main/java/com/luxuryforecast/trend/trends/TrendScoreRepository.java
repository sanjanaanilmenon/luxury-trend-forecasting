package com.luxuryforecast.trend.trends;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TrendScoreRepository extends JpaRepository<TrendScore, Long> {

	Optional<TrendScore> findFirstByTrendIdAndRegionOrderByScoredAtDesc(Long trendId, String region);

	List<TrendScore> findByTrendIdAndRegionAndScoredAtGreaterThanEqualOrderByScoredAtAsc(Long trendId, String region,
			Instant from);

	@Query("select max(s.scoredAt) from TrendScore s where s.region = :region")
	Optional<Instant> findLastScoredAt(String region);

}
