package com.luxuryforecast.trend.trends;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TrendInterestRepository extends JpaRepository<TrendInterest, Long> {

	List<TrendInterest> findByTrendIdAndRegionOrderByWeekStartAsc(Long trendId, String region);

	List<TrendInterest> findByTrendIdAndRegionAndWeekStartGreaterThanEqualOrderByWeekStartAsc(Long trendId,
			String region, LocalDate from);

	@Query("select distinct i.region from TrendInterest i")
	List<String> findDistinctRegions();

	/** Every term's series in the region, oldest week first. */
	@Query("select i from TrendInterest i join fetch i.trend t where i.region = :region order by t.label, i.weekStart")
	List<TrendInterest> findSeriesForRegion(String region);

}
