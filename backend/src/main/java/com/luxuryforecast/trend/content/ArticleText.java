package com.luxuryforecast.trend.content;

import java.time.LocalDate;

/**
 * Stored text of an article.
 *
 * @param day UTC day it was published, or fetched when the source gave no date
 */
public record ArticleText(LocalDate day, String title, String content) {
}
