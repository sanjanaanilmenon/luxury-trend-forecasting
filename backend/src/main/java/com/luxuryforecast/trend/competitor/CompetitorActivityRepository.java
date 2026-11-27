package com.luxuryforecast.trend.competitor;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CompetitorActivityRepository extends JpaRepository<CompetitorActivity, Long> {

	List<CompetitorActivity> findByCompetitorIdAndDateGreaterThanEqualOrderByDateAsc(Long competitorId,
			LocalDate from);

}
