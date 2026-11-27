package com.luxuryforecast.trend.trends;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TrendInterestRepository extends JpaRepository<TrendInterest, Long> {

	List<TrendInterest> findByTrendIdAndRegionOrderByWeekStartAsc(Long trendId, String region);

	List<TrendInterest> findByTrendIdAndRegionAndWeekStartGreaterThanEqualOrderByWeekStartAsc(Long trendId,
			String region, LocalDate from);

	boolean existsByRegion(String region);

	@Query("select distinct i.region from TrendInterest i")
	List<String> findDistinctRegions();

	@Modifying
	@Query("delete from TrendInterest i where i.trend.id = :trendId and i.region = :region")
	int deleteSeries(Long trendId, String region);

}
