package com.luxuryforecast.trend.provider;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HourlyWindowTest {

	@Test
	void requestsOverTheLimitWaitForTheOldestSlotToExpire() {
		HourlyWindow window = new HourlyWindow();
		Instant start = Instant.parse("2026-01-01T00:00:00Z");
		assertThat(window.book(2, start)).isZero();
		assertThat(window.book(2, start.plusSeconds(600))).isZero();
		assertThat(window.book(2, start.plusSeconds(1200))).isEqualTo(Duration.ofMinutes(40));
		assertThat(window.book(2, start.plusSeconds(1200))).isEqualTo(Duration.ofMinutes(50));
		assertThat(window.book(2, start.plus(Duration.ofHours(3)))).isZero();
	}

}
