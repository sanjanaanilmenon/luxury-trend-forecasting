package com.luxuryforecast.trend.trends;

import java.util.List;

import com.luxuryforecast.trend.trends.TrendDtos.TrendSummary;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TrendRepository extends JpaRepository<Trend, Long> {

	List<Trend> findByStatus(TrendStatus status);

	/**
	 * Active terms with their latest score in the region, highest first; unscored terms last. A term whose series was
	 * dropped counts as unscored, because its old score says nothing about the current data.
	 */
	@Query(value = """
			select new com.luxuryforecast.trend.trends.TrendDtos$TrendSummary(t.id, t.label, t.category, s.score, s.scoredAt)
			from Trend t
			left join TrendScore s on s.trend = t and s.region = :region
				and s.scoredAt = (select max(s2.scoredAt) from TrendScore s2 where s2.trend = t and s2.region = :region)
				and exists (select 1 from TrendInterest i where i.trend = t and i.region = :region)
			where t.status = com.luxuryforecast.trend.trends.TrendStatus.ACTIVE
				and (:category is null or t.category = :category)
			order by s.score desc nulls last, t.label
			""", countQuery = """
			select count(t) from Trend t
			where t.status = com.luxuryforecast.trend.trends.TrendStatus.ACTIVE
				and (:category is null or t.category = :category)
			""")
	Page<TrendSummary> findTopTrends(String region, TrendCategory category, Pageable pageable);

	/** Like {@link #findTopTrends}, without the terms that have no score in the region. */
	@Query(value = """
			select new com.luxuryforecast.trend.trends.TrendDtos$TrendSummary(t.id, t.label, t.category, s.score, s.scoredAt)
			from Trend t
			join TrendScore s on s.trend = t and s.region = :region
				and s.scoredAt = (select max(s2.scoredAt) from TrendScore s2 where s2.trend = t and s2.region = :region)
				and exists (select 1 from TrendInterest i where i.trend = t and i.region = :region)
			where t.status = com.luxuryforecast.trend.trends.TrendStatus.ACTIVE
				and (:category is null or t.category = :category)
			order by s.score desc, t.label
			""", countQuery = """
			select count(t) from Trend t
			where t.status = com.luxuryforecast.trend.trends.TrendStatus.ACTIVE
				and (:category is null or t.category = :category)
				and exists (select 1 from TrendScore s where s.trend = t and s.region = :region)
				and exists (select 1 from TrendInterest i where i.trend = t and i.region = :region)
			""")
	Page<TrendSummary> findScoredTrends(String region, TrendCategory category, Pageable pageable);

}
