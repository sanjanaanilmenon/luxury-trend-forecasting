package com.luxuryforecast.trend.content;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Service;

/**
 * Pipeline step 5 (requirements section 8.2): fetches the secondary sources, then cleans, deduplicates and stores
 * their articles and deletes old ones. Finishes with a {@link ContentIngestedEvent}, on which later steps build.
 */
@Service
public class ContentIngestionService {

	private static final Logger log = LoggerFactory.getLogger(ContentIngestionService.class);

	private final SourceRepository sources;

	private final List<ContentSource> clients;

	private final ArticleStore articles;

	private final ContentProperties props;

	private final ApplicationEventPublisher events;

	private final AsyncTaskExecutor executor;

	private final AtomicBoolean running = new AtomicBoolean();

	ContentIngestionService(SourceRepository sources, List<ContentSource> clients, ArticleStore articles,
			ContentProperties props, ApplicationEventPublisher events, AsyncTaskExecutor applicationTaskExecutor) {
		this.sources = sources;
		this.clients = clients;
		this.articles = articles;
		this.props = props;
		this.events = events;
		this.executor = applicationTaskExecutor;
	}

	/**
	 * Starts a run in the background.
	 * @return false when one is already in progress, in which case nothing is started
	 */
	public boolean start() {
		if (!this.running.compareAndSet(false, true)) {
			return false;
		}
		try {
			this.executor.execute(() -> {
				try {
					run();
				}
				catch (RuntimeException ex) {
					log.error("Content ingestion failed", ex);
				}
				finally {
					this.running.set(false);
				}
			});
		}
		catch (RuntimeException ex) {
			this.running.set(false);
			throw ex;
		}
		return true;
	}

	void run() {
		Instant now = Instant.now();
		Instant cutoff = now.minus(Duration.ofDays(this.props.retentionDays()));
		int pruned = this.articles.deleteOlderThan(cutoff);
		int added = 0;
		for (Source source : this.sources.findAll()) {
			Optional<ContentSource> client = this.clients.stream().filter(c -> c.supports(source)).findFirst();
			if (client.isEmpty() || !client.get().enabled()) {
				log.debug("Skipped source '{}'", source.getName());
				continue;
			}
			added += ingest(source, client.get(), now, cutoff);
		}
		log.info("Content ingestion stored {} new articles and deleted {} old ones", added, pruned);
		this.events.publishEvent(new ContentIngestedEvent(added));
	}

	/** Never throws, so that one failing source does not stop the others. */
	private int ingest(Source source, ContentSource client, Instant now, Instant cutoff) {
		int added = 0;
		try {
			List<FetchedArticle> fetched = client.fetch(source);
			for (FetchedArticle article : fetched.stream().limit(this.props.maxArticlesPerSource()).toList()) {
				if (store(source, article, now, cutoff)) {
					added++;
				}
			}
			log.info("Source '{}': {} items, {} new", source.getName(), fetched.size(), added);
		}
		catch (ContentSourceException ex) {
			log.warn("Source '{}' failed: {}", source.getName(), ex.getMessage());
		}
		catch (RuntimeException ex) {
			log.error("Source '{}' failed", source.getName(), ex);
		}
		return added;
	}

	private boolean store(Source source, FetchedArticle article, Instant now, Instant cutoff) {
		Optional<String> url = ArticleCleaner.url(article.url());
		String title = ArticleCleaner.text(article.title(), ArticleCleaner.MAX_TITLE_LENGTH);
		if (url.isEmpty() || title.isEmpty()) {
			return false;
		}
		// Embargoed or wrongly zoned dates would otherwise count towards days that have not happened yet.
		Instant published = (article.publishedAt() != null && article.publishedAt().isAfter(now)) ? now
				: article.publishedAt();
		if (published != null && published.isBefore(cutoff)) {
			return false; // would be deleted and fetched again on every run
		}
		return this.articles.insertIfNew(source.getId(), url.get(), title,
				ArticleCleaner.text(article.body(), this.props.maxContentLength()), published, now);
	}

}
