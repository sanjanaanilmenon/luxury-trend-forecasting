package com.luxuryforecast.trend.report;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Limits how many reports a user can start. Buckets live in memory, so a restart resets them and each instance
 * counts on its own, which is enough for the single free instance this runs on.
 */
@Component
class ReportRateLimiter {

	private static final int MAX_USERS = 10_000;

	private final ReportProperties.RateLimit limit;

	private final Cache<Long, Bucket> buckets;

	ReportRateLimiter(ReportProperties props) {
		this.limit = props.rateLimit();
		// An untouched bucket is full again after one period, so dropping it then changes nothing.
		this.buckets = Caffeine.newBuilder().maximumSize(MAX_USERS).expireAfterAccess(this.limit.period()).build();
	}

	/** Takes one report from the user's allowance, or throws a 429 that says when to retry. */
	void consume(long userId) {
		ConsumptionProbe probe = this.buckets.get(userId, id -> newBucket()).tryConsumeAndReturnRemaining(1);
		if (!probe.isConsumed()) {
			throw new RateLimitedException(Duration.ofNanos(probe.getNanosToWaitForRefill()));
		}
	}

	private Bucket newBucket() {
		return Bucket.builder()
			.addLimit(l -> l.capacity(this.limit.requests())
				.refillGreedy(this.limit.requests(), this.limit.period()))
			.build();
	}

	static class RateLimitedException extends ResponseStatusException {

		private final long retryAfterSeconds;

		RateLimitedException(Duration wait) {
			super(HttpStatus.TOO_MANY_REQUESTS, "Too many reports started. Try again later.");
			this.retryAfterSeconds = wait.toSeconds() + 1;
		}

		@Override
		public HttpHeaders getHeaders() {
			HttpHeaders headers = new HttpHeaders();
			headers.set(HttpHeaders.RETRY_AFTER, Long.toString(this.retryAfterSeconds));
			return headers;
		}

	}

}
