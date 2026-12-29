package com.luxuryforecast.trend.content;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Deduplicating writes, pruning and bulk reads of {@code articles}, which plain JPA would do row by row. */
@Component
public class ArticleStore {

	/** The same title further apart than this is a recurring column, not the same story. */
	private static final Duration SAME_TITLE_WINDOW = Duration.ofDays(30);

	private static final int PAGE_SIZE = 200;

	private final JdbcClient jdbc;

	ArticleStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Stores an article unless its URL or title is already there.
	 * @param publishedAt null when unknown
	 * @return whether it was new
	 */
	boolean insertIfNew(long sourceId, String url, String title, String content, Instant publishedAt,
			Instant fetchedAt) {
		Instant effective = (publishedAt != null) ? publishedAt : fetchedAt;
		return this.jdbc.sql("""
				insert into articles (source_id, url, title, content, published_at, fetched_at, title_hash)
				select cast(:sourceId as bigint), cast(:url as text), cast(:title as text), cast(:content as text),
					cast(:publishedAt as timestamptz), cast(:fetchedAt as timestamptz), cast(:titleHash as text)
				where not exists (select 1 from articles where title_hash = :titleHash
					and coalesce(published_at, fetched_at) between :sameFrom and :sameTo)
				on conflict (url) do nothing
				""")
			.param("sourceId", sourceId)
			.param("url", url)
			.param("title", title)
			.param("content", content)
			.param("publishedAt", utc(publishedAt))
			.param("fetchedAt", utc(fetchedAt))
			.param("titleHash", ArticleCleaner.titleHash(title))
			.param("sameFrom", utc(effective.minus(SAME_TITLE_WINDOW)))
			.param("sameTo", utc(effective.plus(SAME_TITLE_WINDOW)))
			.update() == 1;
	}

	int deleteOlderThan(Instant cutoff) {
		return this.jdbc.sql("delete from articles where coalesce(published_at, fetched_at) < :cutoff")
			.param("cutoff", utc(cutoff))
			.update();
	}

	/** Day of the oldest stored fetch: before it nothing was collected, so a count of zero would be wrong. */
	public Optional<LocalDate> firstFetchDay() {
		return this.jdbc.sql("select min(fetched_at) from articles")
			.query((rs, row) -> Optional.ofNullable(rs.getObject(1, OffsetDateTime.class)))
			.single()
			.map(t -> t.withOffsetSameInstant(ZoneOffset.UTC).toLocalDate());
	}

	/** Passes every article of the given UTC day or later to the consumer, holding one page in memory at a time. */
	public void forEachSince(LocalDate from, Consumer<ArticleText> consumer) {
		long lastId = 0;
		List<Row> page;
		do {
			page = this.jdbc.sql("""
					select id, (coalesce(published_at, fetched_at) at time zone 'UTC')::date as day, title, content
					from articles where coalesce(published_at, fetched_at) >= :from and id > :lastId
					order by id limit :limit
					""")
				.param("from", from.atStartOfDay().atOffset(ZoneOffset.UTC))
				.param("lastId", lastId)
				.param("limit", PAGE_SIZE)
				.query((rs, row) -> new Row(rs.getLong("id"), new ArticleText(rs.getObject("day", LocalDate.class),
						rs.getString("title"), rs.getString("content"))))
				.list();
			for (Row row : page) {
				consumer.accept(row.text());
				lastId = row.id();
			}
		}
		while (page.size() == PAGE_SIZE);
	}

	private static OffsetDateTime utc(Instant instant) {
		return (instant != null) ? instant.atOffset(ZoneOffset.UTC) : null;
	}

	private record Row(long id, ArticleText text) {
	}

}
