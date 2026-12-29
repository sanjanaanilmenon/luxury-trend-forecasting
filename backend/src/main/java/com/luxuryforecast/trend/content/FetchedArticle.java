package com.luxuryforecast.trend.content;

import java.time.Instant;

/**
 * An item as the source sent it: any field may be null, and title and body may contain HTML.
 *
 * @param publishedAt null when the source gives no date
 */
record FetchedArticle(String url, String title, String body, Instant publishedAt) {
}
