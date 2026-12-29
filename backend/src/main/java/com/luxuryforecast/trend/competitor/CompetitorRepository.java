package com.luxuryforecast.trend.competitor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompetitorRepository extends JpaRepository<Competitor, Long> {

	Page<Competitor> findByUserIdOrderByBrandName(Long userId, Pageable pageable);

	Optional<Competitor> findByIdAndUserId(Long id, Long userId);

	List<Competitor> findByIdInAndUserId(Collection<Long> ids, Long userId);

	@Query("select c.brandName from Competitor c group by c.brandName order by count(c) desc, c.brandName")
	List<String> findBrandNamesByPopularity();

	boolean existsByUserIdAndBrandNameIgnoreCase(Long userId, String brandName);

}
