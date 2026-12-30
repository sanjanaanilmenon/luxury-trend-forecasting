package com.luxuryforecast.trend.region;

/**
 * Whether a region's trends can be shown.
 *
 * @param message written for the user: why the region is unavailable, or that a ready region is incomplete; otherwise null
 * @param termLimit terms tracked in an on-demand region; null for preset regions, which have every term
 */
public record RegionStatus(State state, String message, Integer termLimit) {

	/** {@code FETCHING}: the first pull is running, so ask again shortly. */
	public enum State {

		READY, FETCHING, UNAVAILABLE

	}

}
