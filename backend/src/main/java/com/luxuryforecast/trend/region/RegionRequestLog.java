package com.luxuryforecast.trend.region;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * One new region per user per day (requirements section 9.1). A failed pull still counts, since it may have used up
 * quota, but the same region can be asked for again that day.
 */
@Component
class RegionRequestLog {

	private final JdbcTemplate jdbc;

	RegionRequestLog(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Books today's region for the user and returns it: another region than the given one means the limit is reached. */
	String book(long userId, String region) {
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		this.jdbc.update("""
				insert into region_requests (user_id, requested_on, region)
				select id, ?, ? from users where id = ?
				on conflict do nothing
				""", today, region, userId);
		List<String> booked = this.jdbc.queryForList(
				"select region from region_requests where user_id = ? and requested_on = ?", String.class, userId, today);
		// No row means the account is gone while its token is still valid; the pull is harmless then.
		return booked.isEmpty() ? region : booked.get(0);
	}

}
