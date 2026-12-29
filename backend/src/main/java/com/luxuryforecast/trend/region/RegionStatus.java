package com.luxuryforecast.trend.region;

/**
 * Whether a region's trends can be shown.
 *
 * @param message why the region is unavailable, written for the user; otherwise null
 * @param termLimit terms tracked in an on-demand region; null for preset regions, which have every term
 */
public record RegionStatus(State state, String message, Integer termLimit) {

	/** {@code FETCHING}: the first pull is running, so ask again shortly. */
	public enum State {

		READY, FETCHING, UNAVAILABLE

	}

}
