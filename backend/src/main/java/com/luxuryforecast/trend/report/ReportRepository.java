package com.luxuryforecast.trend.report;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ReportRepository extends JpaRepository<Report, Long> {

	Optional<Report> findByIdAndUserId(Long id, Long userId);

	/** Fails unfinished reports created before the given time, whose job no longer runs. */
	@Transactional
	@Modifying
	@Query("""
			update Report r set r.status = com.luxuryforecast.trend.report.ReportStatus.FAILED, r.error = :error,
				r.completedAt = :now
			where r.createdAt < :createdBefore
				and r.status in (com.luxuryforecast.trend.report.ReportStatus.PENDING,
					com.luxuryforecast.trend.report.ReportStatus.RUNNING)
			""")
	int failUnfinished(Instant createdBefore, String error, Instant now);

}
