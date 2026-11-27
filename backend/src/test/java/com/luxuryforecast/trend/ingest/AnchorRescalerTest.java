package com.luxuryforecast.trend.ingest;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.provider.WeeklyPoint;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class AnchorRescalerTest {

	private static final LocalDate W1 = LocalDate.of(2025, 1, 5);

	private static final LocalDate W2 = W1.plusWeeks(1);

	@Test
	void sameTermFromTwoRequestsEndsUpOnOneScale() {
		// Request A: anchor is the biggest term, so it is scaled to 100.
		Map<String, List<WeeklyPoint>> a = Map.of("fashion", series(100, 100), "linen", series(20, 30));
		// Request B: a bigger term pushed everything down by half.
		Map<String, List<WeeklyPoint>> b = Map.of("Fashion", series(50, 50), "linen", series(10, 15));

		assertThat(AnchorRescaler.rescale(a, "fashion").get("linen"))
			.isEqualTo(AnchorRescaler.rescale(b, "fashion").get("linen"));
		assertThat(AnchorRescaler.rescale(a, "fashion")).doesNotContainKey("fashion");
	}

	@Test
	void missingOrZeroAnchorIsRejected() {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> AnchorRescaler.rescale(Map.of("linen", series(1, 2)), "fashion"));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> AnchorRescaler.rescale(Map.of("fashion", series(0, 0)), "fashion"));
	}

	private static List<WeeklyPoint> series(double v1, double v2) {
		return List.of(new WeeklyPoint(W1, v1), new WeeklyPoint(W2, v2));
	}

}
