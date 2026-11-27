package com.luxuryforecast.trend.report;

/** A source backing a statement in a report; stored in {@code reports.citations}. */
public record Citation(int index, Long articleId, String title, String url) {

}
