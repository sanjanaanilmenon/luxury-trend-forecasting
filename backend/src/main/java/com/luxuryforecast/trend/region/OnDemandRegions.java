package com.luxuryforecast.trend.region;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.luxuryforecast.trend.common.Regions;
import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.ingest.IngestionService;
import com.luxuryforecast.trend.ingest.IngestionService.OnDemandCapacity;
import com.luxuryforecast.trend.provider.ProviderUnavailableException;
import com.luxuryforecast.trend.region.RegionDataLookup.RegionData;
import com.luxuryforecast.trend.region.RegionStatus.State;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

/**
 * On-demand region policy (requirements section 9.1): the first user to select a non-preset region starts a background
 * pull, its result is reused for a week, and quota and per-user limits decide whether a pull may start.
 */
@Component
class OnDemandRegions {

	private static final Logger log = LoggerFactory.getLogger(OnDemandRegions.class);

	/** Every page view of a region without data asks for a pull, so a failed one must not repeat at once. */
	private static final Duration RETRY_DELAY = Duration.ofHours(1);

	/** Only the failed requests are sent again, but each one counts against the quota even when it fails again. */
	private static final Duration INCOMPLETE_RETRY_DELAY = Duration.ofHours(6);

	private final IngestionService ingestion;

	private final RegionDataLookup data;

	private final RegionRequestLog requests;

	private final TaskExecutor executor;

	private final AppProperties.Trends settings;

	/** Regions being pulled; true when it is the region's first pull, so there is nothing to show yet. */
	private final Map<String, Boolean> running = new ConcurrentHashMap<>();

	private final Map<String, Failure> failures = new ConcurrentHashMap<>();

	OnDemandRegions(IngestionService ingestion, RegionDataLookup data, RegionRequestLog requests,
			@Qualifier("applicationTaskExecutor") TaskExecutor executor, AppProperties props) {
		this.ingestion = ingestion;
		this.data = data;
		this.requests = requests;
		this.executor = executor;
		this.settings = props.trends();
	}

	/**
	 * Returns the region's status and starts a pull when one is due and allowed.
	 * @param userId the user the pull is counted against; null when there is none
	 */
	RegionStatus select(String region, Long userId) {
		if (Boolean.TRUE.equals(this.running.get(region))) {
			return status(State.FETCHING, null);
		}
		Optional<RegionData> held = this.data.find(region);
		if (held.isPresent()) {
			if (olderThan(held.get(),
					held.get().incomplete() ? INCOMPLETE_RETRY_DELAY : this.settings.onDemandRefresh())) {
				refresh(region, true);
			}
			return status(State.READY, incompleteMessage(region, held.get()));
		}
		return firstPull(region, userId);
	}

	/** Fetches what the weekly run could not. It stops at the on-demand limit, which leaves quota for the next run. */
	void retryPreset(String region, RegionData held) {
		if (olderThan(held, INCOMPLETE_RETRY_DELAY)) {
			refresh(region, false);
		}
	}

	/** Null when nothing is missing. */
	static String incompleteMessage(String region, RegionData held) {
		return held.incomplete() ? "Some terms for " + Regions.displayName(region)
				+ " could not be updated, so they may be missing or out of date. They will be tried again automatically."
				: null;
	}

	private static boolean olderThan(RegionData held, Duration age) {
		return held.updatedAt().plus(age).isBefore(Instant.now());
	}

	/** The old data stays visible meanwhile, and no user is charged: a region costs one pull a week for everybody. */
	private void refresh(String region, boolean onDemand) {
		if (recentFailure(region).isEmpty() && this.ingestion.onDemandCapacity() == OnDemandCapacity.AVAILABLE
				&& this.ingestion.isFetchDue(region) && this.running.putIfAbsent(region, false) == null) {
			start(region, onDemand);
		}
	}

	private RegionStatus firstPull(String region, Long userId) {
		String name = Regions.displayName(region);
		Optional<Failure> failure = recentFailure(region);
		if (failure.isPresent()) {
			return status(State.UNAVAILABLE, failure.get().message());
		}
		switch (this.ingestion.onDemandCapacity()) {
			case NOT_SUPPORTED -> {
				return status(State.UNAVAILABLE,
						"There is no data for " + name + ", and the current data source cannot fetch new regions.");
			}
			case QUOTA_USED_UP -> {
				return status(State.UNAVAILABLE, "The monthly limit for fetching new regions has been reached. "
						+ name + " can be fetched from " + nextMonth() + ".");
			}
			case AVAILABLE -> {
			}
		}
		if (this.running.putIfAbsent(region, true) != null) {
			return status(State.FETCHING, null);
		}
		boolean started = false;
		try {
			String booked = (userId == null) ? region : this.requests.book(userId, region);
			if (!booked.equals(region)) {
				return status(State.UNAVAILABLE, "You can add one new region per day and already chose "
						+ Regions.displayName(booked) + " today. Try " + name + " again tomorrow.");
			}
			start(region, true);
			started = true;
			return status(State.FETCHING, null);
		}
		finally {
			if (!started) {
				this.running.remove(region);
			}
		}
	}

	private void start(String region, boolean onDemand) {
		this.executor.execute(() -> pull(region, onDemand));
	}

	private void pull(String region, boolean onDemand) {
		String name = Regions.displayName(region);
		try {
			if (this.ingestion.ingestRegion(region, onDemand)) {
				this.failures.remove(region);
			}
			else {
				// The empty answers are cached that long, so asking sooner gives the same result.
				fail(region, this.settings.responseCacheTtl(),
						"Google Trends has no search interest for the tracked terms in " + name + ".");
			}
		}
		catch (ProviderUnavailableException ex) {
			log.warn("On-demand ingestion stopped for {}: {}", region, ex.getMessage());
			fail(region, RETRY_DELAY, "The data source is not accepting requests for " + name
					+ " right now. Try again in about an hour.");
		}
		catch (RuntimeException ex) {
			log.error("On-demand ingestion failed for {}", region, ex);
			fail(region, RETRY_DELAY, "Fetching " + name + " failed. Try again in about an hour.");
		}
		finally {
			this.running.remove(region);
		}
	}

	private void fail(String region, Duration delay, String message) {
		this.failures.put(region, new Failure(Instant.now().plus(delay), message));
	}

	private Optional<Failure> recentFailure(String region) {
		return Optional.ofNullable(this.failures.get(region)).filter(f -> f.retryAt().isAfter(Instant.now()));
	}

	private RegionStatus status(State state, String message) {
		return new RegionStatus(state, message, this.settings.onDemandTermLimit());
	}

	private static String nextMonth() {
		return LocalDate.now(ZoneOffset.UTC)
			.withDayOfMonth(1)
			.plusMonths(1)
			.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH));
	}

	private record Failure(Instant retryAt, String message) {
	}

}
