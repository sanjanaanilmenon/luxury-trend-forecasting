package com.luxuryforecast.trend.ai;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.luxuryforecast.trend.trends.Trend;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Native queries on {@code articles.embedding} (pgvector) and the links in {@code trend_articles}. */
@Repository
class ArticleVectorStore {

	/** Relevance of a keyword match; there is no similarity to measure without embeddings. */
	static final double TITLE_MATCH = 0.8;

	static final double CONTENT_MATCH = 0.5;

	private final JdbcTemplate jdbc;

	ArticleVectorStore(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Newest first, so the articles that matter most are embedded even if a later batch fails. */
	List<ArticleText> findWithoutEmbedding(Instant publishedAfter, int maxChars, int limit) {
		return this.jdbc.query("""
				select id, left(title || E'\\n\\n' || coalesce(content, ''), ?) as text from articles
				where embedding is null and btrim(title) <> '' and (published_at is null or published_at >= ?)
				order by published_at desc nulls last, id desc limit ?
				""", (rs, row) -> new ArticleText(rs.getLong("id"), rs.getString("text")), maxChars,
				Timestamp.from(publishedAfter), limit);
	}

	@Transactional
	public void saveEmbeddings(List<ArticleText> articles, List<float[]> vectors) {
		List<Object[]> rows = new ArrayList<>();
		for (int i = 0; i < articles.size(); i++) {
			rows.add(new Object[] { toLiteral(vectors.get(i)), articles.get(i).id() });
		}
		this.jdbc.batchUpdate("update articles set embedding = ?::vector where id = ?", rows);
	}

	/** Embedded articles by cosine similarity. */
	List<Link> findSimilar(float[] vector, Instant publishedAfter, double minRelevance, int limit) {
		String literal = toLiteral(vector);
		return this.jdbc.query("""
				select id, 1 - (embedding <=> ?::vector) as relevance from articles
				where embedding is not null and (published_at is null or published_at >= ?)
				order by embedding <=> ?::vector limit ?
				""", (rs, row) -> new Link(rs.getLong("id"), rs.getDouble("relevance")), literal,
				Timestamp.from(publishedAfter), literal, limit)
			.stream()
			.filter(link -> link.relevance() >= minRelevance)
			.toList();
	}

	/** Articles that name the term. */
	List<Link> findByKeyword(String label, boolean onlyWithoutEmbedding, Instant publishedAfter, double minRelevance,
			int limit) {
		String pattern = KeywordPattern.of(label);
		return this.jdbc.query("""
				select id, relevance from (
					select id, published_at,
						case when title ~* ? then ?::float8 when content ~* ? then ?::float8 end as relevance
					from articles
					where (published_at is null or published_at >= ?) and (embedding is null or not ?)
				) matches
				where relevance >= ?
				order by relevance desc, published_at desc nulls last, id desc limit ?
				""", (rs, row) -> new Link(rs.getLong("id"), rs.getDouble("relevance")), pattern, TITLE_MATCH, pattern,
				CONTENT_MATCH, Timestamp.from(publishedAfter), onlyWithoutEmbedding, minRelevance, limit);
	}

	/** Swaps a trend's links in one transaction, so readers never see it without any. */
	@Transactional
	public void replaceLinks(Trend trend, List<Link> links) {
		this.jdbc.update("delete from trend_articles where trend_id = ?", trend.getId());
		this.jdbc.batchUpdate("insert into trend_articles (trend_id, article_id, relevance) values (?, ?, ?)",
				links.stream().map(l -> new Object[] { trend.getId(), l.articleId(), l.relevance() }).toList());
	}

	private static String toLiteral(float[] vector) {
		List<String> values = new ArrayList<>(vector.length);
		for (float v : vector) {
			values.add(Float.toString(v));
		}
		return values.stream().collect(Collectors.joining(",", "[", "]"));
	}

	record ArticleText(long id, String text) {
	}

	record Link(long articleId, double relevance) {
	}

}
