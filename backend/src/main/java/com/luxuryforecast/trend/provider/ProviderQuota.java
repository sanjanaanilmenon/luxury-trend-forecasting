package com.luxuryforecast.trend.provider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Enforces {@link RequestLimits}. Every attempt is counted in {@code provider_usage}, including failed ones, so the
 * count can only overstate real usage.
 */
@Component
class ProviderQuota {

	private static final Logger log = LoggerFactory.getLogger(ProviderQuota.class);

	private final JdbcTemplate jdbc;

	private final Map<String, HourlyWindow> windows = new ConcurrentHashMap<>();

	ProviderQuota(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Takes one request from the quota, waiting when the hourly limit is reached.
	 * @throws ProviderUnavailableException when the monthly limit is reached
	 */
	void acquire(String provider, RequestLimits limits, boolean onDemand) {
		int cap = cap(limits, onDemand);
		if (!countRequest(provider, cap)) {
			throw new ProviderUnavailableException("Monthly limit of " + cap + (onDemand ? " on-demand" : "")
					+ " requests reached for provider '" + provider + "'");
		}
		Duration wait = this.windows.computeIfAbsent(provider, p -> new HourlyWindow())
			.book(limits.hourly(), Instant.now());
		if (wait.isPositive()) {
			log.info("Hourly limit reached for provider '{}', waiting {}", provider, wait);
			try {
				Thread.sleep(wait);
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				throw new ProviderUnavailableException("Interrupted while waiting for the hourly limit");
			}
		}
	}

	/** True when at least {@code requests} more fit under the monthly limit. Takes nothing from the quota. */
	boolean hasRoom(String provider, RequestLimits limits, boolean onDemand, int requests) {
		Integer used = this.jdbc.queryForObject(
				"select coalesce(sum(request_count), 0) from provider_usage where provider = ? and month = ?",
				Integer.class, provider, month());
		return used + requests <= cap(limits, onDemand);
	}

	private static int cap(RequestLimits limits, boolean onDemand) {
		return onDemand ? Math.min(limits.onDemandMonthly(), limits.monthly()) : limits.monthly();
	}

	private static LocalDate month() {
		return LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1);
	}

	/** Check and increment in one statement, so concurrent pulls cannot pass the cap. */
	private boolean countRequest(String provider, int cap) {
		if (cap <= 0) {
			return false;
		}
		return this.jdbc.update("""
				insert into provider_usage (provider, month, request_count) values (?, ?, 1)
				on conflict (provider, month) do update set request_count = provider_usage.request_count + 1
				where provider_usage.request_count < ?
				""", provider, month(), cap) == 1;
	}

}
