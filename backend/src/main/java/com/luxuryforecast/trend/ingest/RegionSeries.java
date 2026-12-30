package com.luxuryforecast.trend.ingest;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.provider.WeeklyPoint;

/**
 * Series for one region that share a scale: same provider, anchor term and window.
 *
 * @param anchorTerm null when the provider scales consistently without one
 * @param series rescaled weekly values keyed by term
 * @param coverage how much of what was wanted the series hold
 */
record RegionSeries(String provider, String anchorTerm, LocalDate from, LocalDate to,
		Map<String, List<WeeklyPoint>> series, Coverage coverage) {

	enum Coverage {

		/** Every wanted term was answered, so the region can be replaced as a whole. */
		COMPLETE,

		/** Terms are missing and asking again does not help: no search interest, or a file not imported yet. */
		GAPS,

		/** Requests failed, so the missing terms should be fetched again soon. */
		FAILED

	}

	/** Exports of the same range can differ by a row or two, which barely moves the anchor's mean. */
	private static final int WINDOW_TOLERANCE_WEEKS = 2;

	boolean complete() {
		return this.coverage == Coverage.COMPLETE;
	}

	/** Values are relative to the anchor's mean over the window, so the window length is part of the scale. */
	boolean sameScale(String otherProvider, String otherAnchor, LocalDate otherFrom, LocalDate otherTo) {
		boolean sameAnchor = (this.anchorTerm == null) ? otherAnchor == null
				: this.anchorTerm.equalsIgnoreCase(otherAnchor);
		return this.provider.equals(otherProvider) && sameAnchor
				&& Math.abs(weeks(this.from, this.to) - weeks(otherFrom, otherTo)) <= WINDOW_TOLERANCE_WEEKS;
	}

	private static long weeks(LocalDate from, LocalDate to) {
		return ChronoUnit.WEEKS.between(from, to);
	}

}
