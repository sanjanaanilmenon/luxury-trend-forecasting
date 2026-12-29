package com.luxuryforecast.trend.provider;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ProviderResponseRepository extends JpaRepository<ProviderResponse, Long> {

	Optional<ProviderResponse> findFirstByProviderAndRequestKeyAndExpiresAtAfterOrderByFetchedAtDesc(String provider,
			String requestKey, Instant now);

	List<ProviderResponse> findByProviderAndRegionAndExpiresAtAfterOrderByFetchedAtAscIdAsc(String provider,
			String region, Instant now);

	@Transactional
	@Modifying
	@Query("delete from ProviderResponse r where r.expiresAt < :cutoff")
	int deleteExpiredBefore(Instant cutoff);

}
