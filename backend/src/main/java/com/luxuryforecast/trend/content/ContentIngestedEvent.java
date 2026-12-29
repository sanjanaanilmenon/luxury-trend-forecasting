package com.luxuryforecast.trend.content;

/** Published after a content ingestion run has stored its articles. */
public record ContentIngestedEvent(int newArticles) {
}
