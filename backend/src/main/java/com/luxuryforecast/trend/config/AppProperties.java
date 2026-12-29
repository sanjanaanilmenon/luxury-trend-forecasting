package com.luxuryforecast.trend.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the {@code app.*} settings in application.yaml. */
@ConfigurationProperties("app")
public record AppProperties(Jwt jwt, Internal internal, Cors cors, Trends trends) {

	public record Jwt(String secret, Duration ttl) {
	}

	public record Internal(String secret) {
	}

	public record Cors(List<String> allowedOrigins) {
	}

	/**
	 * @param provider active {@code TrendsProvider} name
	 * @param fallbackProvider used when the primary's quota is used up or a call fails; {@code none} for no fallback
	 * @param anchorTerm shared term added to every request of a provider that scales per request
	 * @param defaultRegion region used when a request names none
	 * @param presetRegions regions pulled on the weekly schedule
	 * @param historyWeeks length of the weekly window requested from the provider
	 * @param responseCacheTtl lifetime of rows in {@code provider_responses}
	 * @param csvRetention how long imported CSV files stay available to the fallback
	 * @param onDemandTermLimit terms pulled for a non-preset region, highest default-region score first
	 * @param onDemandRefresh age at which a selected non-preset region is pulled again
	 */
	public record Trends(String provider, String fallbackProvider, String anchorTerm, String defaultRegion,
			List<String> presetRegions, int historyWeeks, Duration responseCacheTtl, Duration csvRetention,
			int onDemandTermLimit, Duration onDemandRefresh, Retention retention, SerpApi serpapi,
			DataForSeo dataforseo) {
	}

	/**
	 * Free database tiers cap storage, so older rows are deleted by the weekly run.
	 *
	 * @param scores age at which scores are deleted; each term's newest score is always kept
	 * @param interestWeeks weeks of interest kept; at least {@code historyWeeks}
	 */
	public record Retention(Duration scores, int interestWeeks) {
	}

	/**
	 * @param monthlyLimit requests allowed per calendar month
	 * @param onDemandMonthlyLimit monthly total at which on-demand pulls stop, keeping the rest for the weekly run
	 * @param hourlyLimit requests allowed per hour; further requests wait
	 */
	public record SerpApi(String apiKey, String baseUrl, int monthlyLimit, int onDemandMonthlyLimit,
			int hourlyLimit) {
	}

	/** Limits work as in {@link SerpApi}, but every request is billed, so they cap spending. */
	public record DataForSeo(String login, String password, String baseUrl, int monthlyLimit, int onDemandMonthlyLimit,
			int hourlyLimit) {
	}

}
