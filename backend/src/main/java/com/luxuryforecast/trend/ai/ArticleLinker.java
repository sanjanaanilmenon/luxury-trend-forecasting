package com.luxuryforecast.trend.ai;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import com.luxuryforecast.trend.ai.ArticleVectorStore.ArticleText;
import com.luxuryforecast.trend.ai.ArticleVectorStore.Link;
import com.luxuryforecast.trend.content.ContentIngestedEvent;
import com.luxuryforecast.trend.trends.Trend;
import com.luxuryforecast.trend.trends.TrendRepository;
import com.luxuryforecast.trend.trends.TrendStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Links articles to trends for citations (requirements section 8.2, step 6). Embedded articles are matched by
 * similarity; articles without an embedding, or all of them when no API key is set, by keyword.
 */
@Service
public class ArticleLinker {

	private static final Logger log = LoggerFactory.getLogger(ArticleLinker.class);

	private final ArticleVectorStore store;

	private final TrendRepository trends;

	private final EmbeddingClient embeddings;

	private final AiProperties.Linking settings;

	/** Trend vectors by the text they were made from; the tracked term list is short and rarely changes. */
	private final Map<String, float[]> trendVectors = new ConcurrentHashMap<>();

	private final ReentrantLock lock = new ReentrantLock();

	ArticleLinker(ArticleVectorStore store, TrendRepository trends, ObjectProvider<EmbeddingClient> embeddings,
			AiProperties props) {
		this.store = store;
		this.trends = trends;
		this.embeddings = embeddings.getIfAvailable();
		this.settings = props.linking();
	}

	/** Waits for the publisher's transaction, if there is one, because the articles must be visible here. */
	@Async
	@TransactionalEventListener(fallbackExecution = true)
	public void onContentIngested(ContentIngestedEvent event) {
		try {
			linkAll();
		}
		catch (RuntimeException ex) {
			log.error("Linking articles to trends failed", ex);
		}
	}

	/** Embeds new articles, then rebuilds the links of every active trend. Runs one at a time. */
	public void linkAll() {
		this.lock.lock();
		try {
			Instant since = Instant.now().minus(this.settings.lookback());
			List<Trend> active = this.trends.findByStatus(TrendStatus.ACTIVE);
			boolean semantic = this.embeddings != null && embedTrends(active);
			if (semantic) {
				embedArticles(since);
			}
			int links = 0;
			for (Trend trend : active) {
				List<Link> found = find(trend, semantic, since);
				this.store.replaceLinks(trend, found);
				links += found.size();
			}
			log.info("Stored {} article links for {} trends ({})", links, active.size(),
					semantic ? "embeddings" : "keywords");
		}
		finally {
			this.lock.unlock();
		}
	}

	private List<Link> find(Trend trend, boolean semantic, Instant since) {
		int limit = this.settings.maxArticlesPerTrend();
		double min = this.settings.minRelevance();
		List<Link> found = new ArrayList<>(this.store.findByKeyword(trend.getLabel(), semantic, since, min, limit));
		if (semantic) {
			found.addAll(this.store.findSimilar(this.trendVectors.get(describe(trend)), since, min, limit));
		}
		return found.stream().sorted(Comparator.comparingDouble(Link::relevance).reversed()).limit(limit).toList();
	}

	/** Articles left over after a failure are matched by keyword now and embedded on the next run. */
	private void embedArticles(Instant since) {
		int embedded = 0;
		try {
			List<ArticleText> batch;
			do {
				batch = this.store.findWithoutEmbedding(since, this.settings.maxArticleChars(),
						this.settings.batchSize());
				if (!batch.isEmpty()) {
					this.store.saveEmbeddings(batch, this.embeddings.embed(batch.stream().map(ArticleText::text).toList()));
					embedded += batch.size();
				}
			}
			while (batch.size() == this.settings.batchSize());
		}
		catch (AiException ex) {
			log.warn("Embedding articles stopped after {}: {}", embedded, ex.getMessage());
		}
	}

	private boolean embedTrends(List<Trend> active) {
		List<String> missing = active.stream()
			.map(ArticleLinker::describe)
			.filter(text -> !this.trendVectors.containsKey(text))
			.toList();
		try {
			for (int from = 0; from < missing.size(); from += this.settings.batchSize()) {
				List<String> batch = missing.subList(from, Math.min(missing.size(), from + this.settings.batchSize()));
				List<float[]> vectors = this.embeddings.embed(batch);
				for (int i = 0; i < batch.size(); i++) {
					this.trendVectors.put(batch.get(i), vectors.get(i));
				}
			}
			return true;
		}
		catch (AiException ex) {
			log.warn("Embedding trends failed, linking by keyword: {}", ex.getMessage());
			return false;
		}
	}

	/** The category separates terms with other meanings, for example the color sage green from the herb. */
	private static String describe(Trend trend) {
		return "Fashion " + trend.getCategory().name().toLowerCase(Locale.ROOT) + " trend: " + trend.getLabel();
	}

}
