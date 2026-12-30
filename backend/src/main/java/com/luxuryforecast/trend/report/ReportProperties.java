package com.luxuryforecast.trend.report;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The {@code app.reports.*} settings.
 *
 * @param timeBudget longest time a report may take before the AI text is given up
 * @param maxTokens estimated prompt tokens plus {@code maxOutputTokens} stay under this
 * @param maxOutputTokens cap on generated tokens
 * @param excerptChars article text given to the writer per source
 * @param cacheTtl how long generated text is reused while the data behind it is unchanged
 */
@ConfigurationProperties("app.reports")
public record ReportProperties(RateLimit rateLimit, Duration timeBudget, int maxTokens, int maxOutputTokens,
		int topTrends, int articlesPerTrend, int maxSources, int excerptChars, Duration cacheTtl) {

	public ReportProperties {
		if (timeBudget.isNegative() || timeBudget.isZero() || timeBudget.compareTo(Duration.ofSeconds(60)) >= 0) {
			throw new IllegalArgumentException("app.reports.time-budget must be between 0 and 60 seconds");
		}
		if (maxOutputTokens >= maxTokens) {
			throw new IllegalArgumentException("app.reports.max-tokens must leave room for the prompt");
		}
	}

	/** Reports a user may start per period. */
	public record RateLimit(int requests, Duration period) {
	}

}
