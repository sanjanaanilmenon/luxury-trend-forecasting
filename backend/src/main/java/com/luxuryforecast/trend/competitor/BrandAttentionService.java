package com.luxuryforecast.trend.competitor;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.luxuryforecast.trend.content.BrandAttentionSource;
import com.luxuryforecast.trend.content.ContentProperties;
import com.luxuryforecast.trend.content.ContentSourceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Wikipedia page views of the tracked brands, stored per brand so that a brand is fetched once however many users
 * track it. Shown next to the mention counts but never added to them or to their z-scores: the units differ.
 */
@Service
class BrandAttentionService {

	private static final Logger log = LoggerFactory.getLogger(BrandAttentionService.class);

	/** Figures for the latest days are published late and can still change. */
	private static final int REFETCH_DAYS = 3;

	/** Failures in a row after which the source is taken to be down. */
	private static final int MAX_FAILURES = 3;

	private final BrandAttentionSource source;

	private final CompetitorRepository competitors;

	private final ContentProperties props;

	private final JdbcClient jdbc;

	BrandAttentionService(BrandAttentionSource source, CompetitorRepository competitors, ContentProperties props,
			JdbcClient jdbc) {
		this.source = source;
		this.competitors = competitors;
		this.props = props;
		this.jdbc = jdbc;
	}

	void refresh() {
		if (!this.source.enabled()) {
			return;
		}
		LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);
		LocalDate earliest = yesterday.minusDays(this.props.wikimedia().historyDays() - 1L);
		Map<String, LocalDate> lastDays = lastDays();
		int failures = 0;
		for (Map.Entry<String, String> brand : brands().entrySet()) {
			LocalDate last = lastDays.get(brand.getKey());
			LocalDate from = (last == null || last.minusDays(REFETCH_DAYS).isBefore(earliest)) ? earliest
					: last.minusDays(REFETCH_DAYS);
			try {
				this.source.dailyViews(brand.getValue(), from, yesterday)
					.forEach((day, views) -> upsert(brand.getKey(), day, views));
				failures = 0;
			}
			catch (ContentSourceException ex) {
				log.warn("No page views for '{}': {}", brand.getValue(), ex.getMessage());
				if (++failures == MAX_FAILURES) {
					log.warn("Stopped fetching page views after {} failures in a row", failures);
					return;
				}
			}
		}
	}

	/** Views per day from the given day; empty when the brand has none. */
	Map<LocalDate, Long> views(String brandName, LocalDate from) {
		Map<LocalDate, Long> views = new HashMap<>();
		this.jdbc.sql("select date, page_views from brand_attention where brand_key = :brand and date >= :from")
			.param("brand", BrandKey.of(brandName))
			.param("from", from)
			.query(rs -> {
				views.put(rs.getObject("date", LocalDate.class), rs.getLong("page_views"));
			});
		return views;
	}

	/** Brand key to its most used spelling, most tracked first, up to the configured number of calls. */
	private Map<String, String> brands() {
		Map<String, String> brands = new LinkedHashMap<>();
		for (String name : this.competitors.findBrandNamesByPopularity()) {
			if (brands.size() == this.props.wikimedia().maxBrandsPerRun()) {
				log.warn("More brands are tracked than the {} fetched per run", brands.size());
				break;
			}
			brands.putIfAbsent(BrandKey.of(name), name);
		}
		return brands;
	}

	private Map<String, LocalDate> lastDays() {
		Map<String, LocalDate> days = new HashMap<>();
		this.jdbc.sql("select brand_key, max(date) as last from brand_attention group by brand_key").query(rs -> {
			days.put(rs.getString("brand_key"), rs.getObject("last", LocalDate.class));
		});
		return days;
	}

	private void upsert(String brandKey, LocalDate day, long views) {
		this.jdbc.sql("""
				insert into brand_attention (brand_key, date, page_views) values (:brand, :day, :views)
				on conflict (brand_key, date) do update set page_views = excluded.page_views
				""").param("brand", brandKey).param("day", day).param("views", views).update();
	}

}
