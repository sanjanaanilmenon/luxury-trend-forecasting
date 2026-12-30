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
	 * What the region holds; empty when it has none. Only found data is cached, so the first data
	 * of a region shows up at once. Data of unknown age counts as very old.
	 */
	@Cacheable(cacheNames = "regionData", unless = "#result == null")
	public Optional<RegionData> find(String region) {
		List<RegionData> found = this.jdbc.query("""
				select coalesce((select d.updated_at from region_data d where d.region = ?),
					(select max(s.scored_at) from trend_scores s where s.region = ?)),
					coalesce((select d.incomplete from region_data d where d.region = ?), false)
				where exists (select 1 from trend_interest i where i.region = ?)
				""", (rs, row) -> {
			Timestamp at = rs.getTimestamp(1);
			return new RegionData((at == null) ? Instant.EPOCH : at.toInstant(), rs.getBoolean(2));
		}, region, region, region, region);
		return found.stream().findFirst();
	}

	/**
	 * @param updatedAt when the region's series were last replaced
	 * @param incomplete true when requests of the last pull failed, so terms are missing or old
	 */
	public record RegionData(Instant updatedAt, boolean incomplete) {
	}

}
