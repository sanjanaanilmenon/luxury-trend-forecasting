package com.luxuryforecast.trend.competitor;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SpikeDetectorTest {

	@Test
	void flagsSpikeAgainstRollingBaseline() {
		List<Integer> counts = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			counts.add(10 + (i % 3));
		}
		counts.add(40);

		List<Double> z = SpikeDetector.zScores(counts);

		assertThat(z.get(0)).isNull();
		assertThat(z.get(19)).isLessThan(SpikeDetector.SPIKE_THRESHOLD);
		assertThat(z.get(20)).isGreaterThan(SpikeDetector.SPIKE_THRESHOLD);
	}

}
