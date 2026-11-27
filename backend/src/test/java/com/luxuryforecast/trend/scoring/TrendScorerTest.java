package com.luxuryforecast.trend.scoring;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.luxuryforecast.trend.scoring.TrendScorer.ScoreResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TrendScorerTest {

	@Test
	void tooShortSeriesIsNotScored() {
		assertThat(TrendScorer.score(List.of(10.0, 20.0, 30.0))).isEmpty();
	}

	@Test
	void sustainedRiseBeatsOneWeekSpike() {
		List<Double> sustained = flat(12, 20);
		for (int i = 1; i <= 6; i++) {
			sustained.add(20.0 + 8 * i);
		}
		List<Double> spike = flat(17, 20);
		spike.add(90.0);

		ScoreResult sustainedScore = TrendScorer.score(sustained).orElseThrow();
		ScoreResult spikeScore = TrendScorer.score(spike).orElseThrow();

		assertThat(sustainedScore.score()).isGreaterThan(spikeScore.score());
		assertThat(sustainedScore.components().get("durationWeeks")).isEqualTo(6.0);
		assertThat(spikeScore.components().get("durationWeeks")).isEqualTo(1.0);
	}

	@Test
	void decliningTermHasNegativeGrowthAndNoGrowthPoints() {
		List<Double> declining = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			declining.add(80.0 - 3 * i);
		}
		ScoreResult result = TrendScorer.score(declining).orElseThrow();
		assertThat(result.components().get("growth")).isNegative();
		assertThat(result.components().get("growthPart")).isZero();
	}

	@Test
	void scoreStaysWithinZeroToHundred() {
		List<Double> extreme = flat(12, 1);
		extreme.addAll(Collections.nCopies(12, 1000.0));
		assertThat(TrendScorer.score(extreme).orElseThrow().score()).isBetween(0.0, 100.0);
	}

	private static List<Double> flat(int weeks, double value) {
		return new ArrayList<>(Collections.nCopies(weeks, value));
	}

}
