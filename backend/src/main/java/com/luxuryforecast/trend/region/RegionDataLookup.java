package com.luxuryforecast.trend.region;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Tells whether a region has interest data and how old it is. */
@Component
public class RegionDataLookup {

	private final JdbcTemplate jdbc;

	RegionDataLookup(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * When the region's series were last replaced; empty when it has none. Only found data is cached, so the first data
	 * of a region shows up at once. Data of unknown age counts as very old.
	 */
	@Cacheable(cacheNames = "regionData", unless = "#result == null")
	public Optional<Instant> updatedAt(String region) {
		List<Instant> found = this.jdbc.query("""
				select coalesce((select d.updated_at from region_data d where d.region = ?),
					(select max(s.scored_at) from trend_scores s where s.region = ?))
				where exists (select 1 from trend_interest i where i.region = ?)
				""", (rs, row) -> {
			Timestamp at = rs.getTimestamp(1);
			return (at == null) ? Instant.EPOCH : at.toInstant();
		}, region, region, region);
		return found.stream().findFirst();
	}

}
