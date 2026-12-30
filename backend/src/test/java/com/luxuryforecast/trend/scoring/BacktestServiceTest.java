package com.luxuryforecast.trend.scoring;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.luxuryforecast.trend.scoring.BacktestService.BacktestResult;
import com.luxuryforecast.trend.scoring.BacktestService.Parameters;
import com.luxuryforecast.trend.scoring.BacktestService.TermResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BacktestServiceTest {

	private static final Parameters PARAMETERS = new Parameters(4, 0.15, 2, 0.1);

	@Test
	void steadyRiseIsFlaggedAndConfirmed() {
		List<Double> rising = new ArrayList<>();
		for (int week = 0; week < 30; week++) {
			rising.add(10 * Math.pow(1.06, week));
		}
		TermResult result = BacktestService.replay("rising", rising, PARAMETERS);
		// Weeks 8 to 26 can be judged: 8 are needed to score and 4 to check.
		assertThat(result).isEqualTo(new TermResult("rising", 19, 19, 19, 19));
	}

	@Test
	void riseThatFallsBackIsAMiss() {
		List<Double> series = new ArrayList<>(Collections.nCopies(16, 20.0));
		series.addAll(List.of(30.0, 32.0, 34.0));
		series.addAll(Collections.nCopies(4, 20.0));
		TermResult result = BacktestService.replay("fad", series, PARAMETERS);
		assertThat(result.flagged()).isPositive();
		assertThat(result.hits()).isZero();
	}

	@Test
	void flagsDoNotDependOnLaterWeeks() {
		List<Double> series = new ArrayList<>(Collections.nCopies(12, 20.0));
		series.addAll(List.of(24.0, 27.0, 30.0, 33.0));
		List<Double> up = new ArrayList<>(series);
		up.addAll(Collections.nCopies(4, 90.0));
		List<Double> down = new ArrayList<>(series);
		down.addAll(Collections.nCopies(4, 1.0));

		TermResult afterRise = BacktestService.replay("up", up, PARAMETERS);
		TermResult afterFall = BacktestService.replay("down", down, PARAMETERS);

		assertThat(afterRise.flagged()).isPositive().isEqualTo(afterFall.flagged());
		assertThat(afterRise.hits()).isGreaterThan(afterFall.hits());

		// Rescaling with a factor taken from the whole window must not change the outcome either.
		List<Double> rescaled = up.stream().map(v -> v * 0.37).toList();
		assertThat(BacktestService.replay("up", rescaled, PARAMETERS)).isEqualTo(afterRise);
	}

	@Test
	void reportsHitRateNextToTheBaseRate() {
		BacktestResult result = BacktestService.summarize("US", PARAMETERS,
				List.of(new TermResult("a", 10, 4, 4, 3), new TermResult("b", 10, 2, 0, 0)));
		assertThat(result.hitRate()).isEqualTo(0.75);
		assertThat(result.baseRate()).isEqualTo(0.3);
		assertThat(result.lift()).isCloseTo(2.5, within(1e-9));
		assertThat(result.flaggedTerms()).isEqualTo(1);
	}

	@Test
	void noRatesWithoutObservations() {
		TermResult tooShort = BacktestService.replay("new", Collections.nCopies(11, 5.0), PARAMETERS);
		BacktestResult result = BacktestService.summarize("US", PARAMETERS, List.of(tooShort));
		assertThat(result.observations()).isZero();
		assertThat(result.hitRate()).isNull();
		assertThat(result.baseRate()).isNull();
		assertThat(result.lift()).isNull();
	}

}
