package com.luxuryforecast.trend.ingest;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.provider.ProviderResponseCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Deletes old rows before each weekly run, because free database tiers cap storage (requirements section 12). */
@Component
class DataPruner {

	private static final Logger log = LoggerFactory.getLogger(DataPruner.class);

	private static final int REQUEST_LOG_DAYS = 7;

	private final JdbcTemplate jdbc;

	private final ProviderResponseCache responseCache;

	private final AppProperties.Retention retention;

	DataPruner(JdbcTemplate jdbc, ProviderResponseCache responseCache, AppProperties props) {
		this.jdbc = jdbc;
		this.responseCache = responseCache;
		this.retention = props.trends().retention();
		if (this.retention.interestWeeks() < props.trends().historyWeeks()) {
			throw new IllegalStateException("app.trends.retention.interest-weeks must be at least history-weeks ("
					+ props.trends().historyWeeks() + "), or current series would be cut");
		}
	}

	@CacheEvict(cacheNames = { "topTrends", "regions", "regionData" }, allEntries = true)
	public Pruned prune() {
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		int responses = this.responseCache.pruneExpired();
		int interest = this.jdbc.update("delete from trend_interest where week_start < ?",
				today.minusWeeks(this.retention.interestWeeks()));
		this.jdbc.update("""
				delete from region_data d
				where not exists (select 1 from trend_interest i where i.region = d.region)
				""");
		// The newest score is what the dashboard shows, however old it is.
		int scores = this.jdbc.update("""
				delete from trend_scores s where s.scored_at < ?
				and exists (select 1 from trend_scores n
					where n.region = s.region and n.trend_id = s.trend_id and n.scored_at > s.scored_at)
				""", Timestamp.from(Instant.now().minus(this.retention.scores())));
		this.jdbc.update("delete from region_requests where requested_on < ?", today.minusDays(REQUEST_LOG_DAYS));
		log.info("Pruned {} provider responses, {} interest rows and {} scores", responses, interest, scores);
		return new Pruned(responses, interest, scores);
	}

	record Pruned(int responses, int interest, int scores) {
	}

}
