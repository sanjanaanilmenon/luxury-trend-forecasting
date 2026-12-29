package com.luxuryforecast.trend.competitor;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.luxuryforecast.trend.content.ArticleStore;
import com.luxuryforecast.trend.content.ContentProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Daily competitor mentions (pipeline step 7): the number of stored articles that name the brand. An article counts
 * once however often it repeats the name, so one long profile does not look like a spike.
 * <p>
 * Only days on which articles were being collected and are still stored are (re)counted; older rows are kept as they
 * are, because their articles have been pruned.
 */
@Service
class MentionService {

	private static final Logger log = LoggerFactory.getLogger(MentionService.class);

	private final CompetitorRepository competitors;

	private final CompetitorActivityRepository activity;

	private final ArticleStore articles;

	private final ContentProperties props;

	private final JdbcClient jdbc;

	MentionService(CompetitorRepository competitors, CompetitorActivityRepository activity, ArticleStore articles,
			ContentProperties props, JdbcClient jdbc) {
		this.competitors = competitors;
		this.activity = activity;
		this.articles = articles;
		this.props = props;
		this.jdbc = jdbc;
	}

	/** Recounts recent days for every competitor. One without any rows, for example after a failed backfill, gets all. */
	void updateAll() {
		update(this.competitors.findAll());
	}

	/** Counts every stored day for a new competitor. */
	void backfill(long competitorId) {
		this.competitors.findById(competitorId).ifPresent(c -> update(List.of(c)));
	}

	private void update(List<Competitor> tracked) {
		Optional<LocalDate> firstDay = this.articles.firstFetchDay();
		if (tracked.isEmpty() || firstDay.isEmpty()) {
			return;
		}
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		LocalDate oldestStored = today.minusDays(this.props.retentionDays() - 1L);
		LocalDate earliest = firstDay.get().isAfter(oldestStored) ? firstDay.get() : oldestStored;

		Map<Long, LocalDate> lastCounted = lastCountedDays();
		Map<Long, LocalDate> starts = tracked.stream()
			.collect(Collectors.toMap(Competitor::getId, c -> start(lastCounted.get(c.getId()), earliest, today)));
		Map<List<String>, Map<LocalDate, Integer>> counts = count(tracked, Collections.min(starts.values()));

		for (Competitor competitor : tracked) {
			try {
				store(competitor.getId(), starts.get(competitor.getId()), today,
						counts.get(BrandMatcher.names(competitor)));
			}
			catch (RuntimeException ex) {
				log.error("Could not store mentions for competitor {}", competitor.getId(), ex);
			}
		}
		log.info("Counted mentions for {} competitors", tracked.size());
	}

	/** Late articles change recent days, and after a gap the last counted day was itself incomplete. */
	private LocalDate start(LocalDate lastCounted, LocalDate earliest, LocalDate today) {
		if (lastCounted == null) {
			return earliest;
		}
		LocalDate recount = today.minusDays(this.props.recountDays() - 1L);
		LocalDate start = lastCounted.isBefore(recount) ? lastCounted : recount;
		return start.isBefore(earliest) ? earliest : start;
	}

	private Map<Long, LocalDate> lastCountedDays() {
		Map<Long, LocalDate> days = new HashMap<>();
		this.jdbc.sql("select competitor_id, max(date) as last from competitor_activity group by competitor_id")
			.query(rs -> {
				days.put(rs.getLong("competitor_id"), rs.getObject("last", LocalDate.class));
			});
		return days;
	}

	/** Reads the articles once for all competitors; those with the same names share the result. */
	private Map<List<String>, Map<LocalDate, Integer>> count(List<Competitor> tracked, LocalDate from) {
		Map<List<String>, BrandMatcher> matchers = new HashMap<>();
		Map<List<String>, Map<LocalDate, Integer>> counts = new HashMap<>();
		for (Competitor competitor : tracked) {
			List<String> names = BrandMatcher.names(competitor);
			matchers.computeIfAbsent(names, BrandMatcher::new);
			counts.computeIfAbsent(names, n -> new HashMap<>());
		}
		this.articles.forEachSince(from, article -> matchers.forEach((names, matcher) -> {
			if (matcher.matches(article.title()) || matcher.matches(article.content())) {
				counts.get(names).merge(article.day(), 1, Integer::sum);
			}
		}));
		return counts;
	}

	private void store(long competitorId, LocalDate from, LocalDate to, Map<LocalDate, Integer> counted) {
		// Days before the recounted ones are only read, as the baseline of the first z-scores.
		Map<LocalDate, Integer> stored = this.activity
			.findByCompetitorIdAndDateGreaterThanEqualOrderByDateAsc(competitorId,
					from.minusDays(SpikeDetector.WINDOW_DAYS))
			.stream()
			.filter(a -> a.getDate().isBefore(from))
			.collect(Collectors.toMap(CompetitorActivity::getDate, CompetitorActivity::getMentionCount));
		LocalDate first = stored.isEmpty() ? from : Collections.min(stored.keySet());
		List<LocalDate> days = first.datesUntil(to.plusDays(1)).toList();
		List<Integer> series = new ArrayList<>(days.size());
		for (LocalDate day : days) {
			series.add((day.isBefore(from) ? stored : counted).getOrDefault(day, 0));
		}
		List<Double> zScores = SpikeDetector.zScores(series);
		for (int i = 0; i < days.size(); i++) {
			if (!days.get(i).isBefore(from)) {
				upsert(competitorId, days.get(i), series.get(i), zScores.get(i));
			}
		}
	}

	/** Writes nothing when the user has removed the competitor in the meantime. */
	private void upsert(long competitorId, LocalDate day, int mentions, Double zScore) {
		this.jdbc.sql("""
				insert into competitor_activity (competitor_id, date, mention_count, z_score)
				select id, cast(:day as date), cast(:mentions as integer), cast(:zScore as double precision)
				from competitors where id = :id
				on conflict (competitor_id, date) do update
				set mention_count = excluded.mention_count, z_score = excluded.z_score
				""")
			.param("id", competitorId)
			.param("day", day)
			.param("mentions", mentions)
			.param("zScore", zScore)
			.update();
	}

}
