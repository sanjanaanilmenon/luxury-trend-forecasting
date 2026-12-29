package com.luxuryforecast.trend.content;

import java.time.Duration;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/**
 * Settings for the secondary sources ({@code app.content.*}).
 *
 * @param userAgent sent to every source; Wikimedia and Reddit require a descriptive one
 * @param maxResponseSize larger responses are rejected, not truncated
 * @param retentionDays articles older than this are deleted
 * @param recountDays days before today whose competitor mentions are recounted on every run, for late articles
 */
@Validated
@ConfigurationProperties("app.content")
public record ContentProperties(@NotBlank String userAgent, @NotNull Duration connectTimeout,
		@NotNull Duration readTimeout, @NotNull DataSize maxResponseSize, @Min(1) int maxArticlesPerSource,
		@Min(1) int maxContentLength, @Min(1) int retentionDays, @Min(1) int recountDays, @NotNull Rss rss,
		@NotNull @Valid Youtube youtube, @NotNull @Valid Reddit reddit, @NotNull @Valid Wikimedia wikimedia) {

	public record Rss(boolean enabled) {
	}

	/** @param maxSearchesPerRun queries past this number are not run, because the daily quota is small */
	public record Youtube(String apiKey, @NotBlank String baseUrl, @NotNull List<String> queries,
			@Min(0) int maxSearchesPerRun, @Min(1) @Max(50) int resultsPerSearch, @Min(1) int lookbackDays) {

		boolean enabled() {
			return StringUtils.hasText(this.apiKey);
		}

	}

	public record Reddit(String clientId, String clientSecret, @NotBlank String authUrl, @NotBlank String baseUrl,
			@NotNull List<String> subreddits, @Min(1) @Max(100) int postsPerSubreddit) {

		boolean enabled() {
			return StringUtils.hasText(this.clientId) && StringUtils.hasText(this.clientSecret);
		}

	}

	/** @param historyDays days of page views pulled the first time a brand is seen */
	public record Wikimedia(boolean enabled, @NotBlank String baseUrl, @NotBlank String project,
			@Min(1) int historyDays, @Min(0) int maxBrandsPerRun) {
	}

}
