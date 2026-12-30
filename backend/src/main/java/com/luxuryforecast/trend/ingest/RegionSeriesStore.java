package com.luxuryforecast.trend.ingest;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.luxuryforecast.trend.ingest.RegionSeries.Coverage;
import com.luxuryforecast.trend.provider.WeeklyPoint;
import com.luxuryforecast.trend.trends.Trend;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only writer of {@code trend_interest}. A term's series is always <b>replaced</b>, never appended to, and two rules
 * protect a region when data can come from more than one source:
 * <ul>
 * <li>data that ends earlier than the stored data is refused;</li>
 * <li>a region never mixes scales. Data on another scale is only accepted when it covers every active term the region holds,
 * and then replaces all of them. When the stored data is over {@value #STALE_WEEKS} weeks behind, the new data wins even
 * if some terms are lost, so one missing term cannot freeze a region.</li>
 * </ul>
 * Archived terms keep their series, because they are no longer pulled and nothing would bring it back. Scores are never
 * deleted here: a term that lost its series drops out of the ranking but keeps its score history.
 */
@Component
class RegionSeriesStore {

	static final int STALE_WEEKS = 4;

	private final JdbcTemplate jdbc;

	RegionSeriesStore(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param trendsByLowerLabel tracked terms keyed by lower-case label; series for other terms are rejected
	 */
	@Transactional
	public Outcome publish(String region, RegionSeries data, Map<String, Trend> trendsByLowerLabel) {
		Map<Long, List<WeeklyPoint>> series = byTrendId(data.series(), trendsByLowerLabel);
		if (series.isEmpty()) {
			return Outcome.refused("there is no search interest to store");
		}
		// Two writers (weekly run, on-demand pull, CSV import) must not judge the same region at the same time.
		this.jdbc.query("select pg_advisory_xact_lock(hashtext(?))", rs -> {
		}, "region_data:" + region);

		Set<Long> held = new HashSet<>(this.jdbc.queryForList("""
				select distinct i.trend_id from trend_interest i join trends t on t.id = i.trend_id
				where i.region = ? and t.status = 'ACTIVE'
				""", Long.class, region));
		boolean replaceAll = held.isEmpty() || data.complete();
		if (!held.isEmpty()) {
			LocalDate heldUntil = lastWeek(region).orElseThrow();
			if (data.to().isBefore(heldUntil)) {
				return Outcome.refused("it ends on " + data.to() + " but the region already has data until " + heldUntil);
			}
			if (!holdsScaleOf(region, data)) {
				Set<Long> missing = new HashSet<>(held);
				missing.removeAll(series.keySet());
				boolean stale = heldUntil.plusWeeks(STALE_WEEKS).isBefore(data.to());
				if (!data.complete() && !missing.isEmpty() && !stale) {
					return Outcome.refused("the region's data is on another scale and " + missing.size()
							+ " of its terms are missing from the new data");
				}
				replaceAll = true;
			}
		}

		if (replaceAll) {
			held.forEach(id -> this.jdbc.update("delete from trend_interest where region = ? and trend_id = ?", region,
					id));
		}
		series.forEach((trendId, points) -> write(region, trendId, points));
		this.jdbc.update("""
				insert into region_data (region, provider, anchor_term, window_start, window_end, updated_at, incomplete)
				values (?, ?, ?, ?, ?, ?, ?)
				on conflict (region) do update set provider = excluded.provider, anchor_term = excluded.anchor_term,
					window_start = excluded.window_start, window_end = excluded.window_end,
					updated_at = excluded.updated_at, incomplete = excluded.incomplete
				""", region, data.provider(), data.anchorTerm(), data.from(), data.to(), Timestamp.from(Instant.now()),
				data.coverage() == Coverage.FAILED);
		return new Outcome(true, null);
	}

	/** First day of the newest stored week, empty when the region has no data. */
	Optional<LocalDate> lastWeek(String region) {
		return Optional.ofNullable(this.jdbc.queryForObject("select max(week_start) from trend_interest where region = ?",
				LocalDate.class, region));
	}

	/** True when requests of the region's last pull failed. */
	boolean incomplete(String region) {
		return this.jdbc.queryForList("select incomplete from region_data where region = ?", Boolean.class, region)
			.contains(true);
	}

	/** False when the origin of the stored data is unknown. */
	private boolean holdsScaleOf(String region, RegionSeries data) {
		return this.jdbc
			.query("select provider, anchor_term, window_start, window_end from region_data where region = ?",
					(rs, row) -> data.sameScale(rs.getString(1), rs.getString(2), rs.getObject(3, LocalDate.class),
							rs.getObject(4, LocalDate.class)),
					region)
			.contains(true);
	}

	private static Map<Long, List<WeeklyPoint>> byTrendId(Map<String, List<WeeklyPoint>> series,
			Map<String, Trend> trendsByLowerLabel) {
		Map<Long, List<WeeklyPoint>> byId = new LinkedHashMap<>();
		series.forEach((term, points) -> {
			Trend trend = trendsByLowerLabel.get(term.toLowerCase(Locale.ROOT));
			if (trend == null) {
				throw new IllegalArgumentException("'" + term + "' is not a tracked term");
			}
			byId.put(trend.getId(), points);
		});
		return byId;
	}

	private void write(String region, long trendId, List<WeeklyPoint> points) {
		this.jdbc.update("delete from trend_interest where region = ? and trend_id = ?", region, trendId);
		this.jdbc.batchUpdate("insert into trend_interest (trend_id, week_start, region, interest) values (?, ?, ?, ?)",
				points.stream().map(p -> new Object[] { trendId, p.weekStart(), region, p.value() }).toList());
	}

	/** @param reason why the data was not stored; null when it was */
	record Outcome(boolean stored, String reason) {

		static Outcome refused(String reason) {
			return new Outcome(false, reason);
		}

	}

}
