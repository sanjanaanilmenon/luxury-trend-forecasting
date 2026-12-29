package com.luxuryforecast.trend.competitor;

import com.luxuryforecast.trend.content.ContentIngestedEvent;

import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Keeps competitor activity up to date in the background. Asynchronous so that it neither delays nor breaks the
 * request or the other listeners. Runs that overlap are harmless: they write the same values.
 */
@Component
class CompetitorActivityUpdater {

	private final MentionService mentions;

	private final BrandAttentionService attention;

	CompetitorActivityUpdater(MentionService mentions, BrandAttentionService attention) {
		this.mentions = mentions;
		this.attention = attention;
	}

	@Async
	@EventListener
	public void onContentIngested(ContentIngestedEvent event) {
		this.mentions.updateAll();
		this.attention.refresh();
	}

	/** After the commit, because the competitor is not visible to this thread before it. */
	@Async
	@TransactionalEventListener
	public void onCompetitorAdded(CompetitorAddedEvent event) {
		this.mentions.backfill(event.competitorId());
	}

}
