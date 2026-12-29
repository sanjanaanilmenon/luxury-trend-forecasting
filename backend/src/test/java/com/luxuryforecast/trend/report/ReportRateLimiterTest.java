package com.luxuryforecast.trend.report;

import java.time.Duration;

import com.luxuryforecast.trend.report.ReportRateLimiter.RateLimitedException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class ReportRateLimiterTest {

	@Test
	void limitsEachUserSeparately() {
		var limiter = new ReportRateLimiter(TestContexts.props(Duration.ofSeconds(45), 16_000)); // 2 per hour
		limiter.consume(1);
		limiter.consume(1);
		assertThatExceptionOfType(RateLimitedException.class).isThrownBy(() -> limiter.consume(1))
			.satisfies(ex -> assertThat(Integer.parseInt(ex.getHeaders().getFirst("Retry-After"))).isBetween(1700, 1801));
		limiter.consume(2);
	}

}
