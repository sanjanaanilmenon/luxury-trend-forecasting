package com.luxuryforecast.trend.provider;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Hands out request slots so that at most {@code limit} fall within any hour. Held in memory only. */
class HourlyWindow {

	private static final Duration WINDOW = Duration.ofHours(1);

	private final List<Instant> slots = new ArrayList<>();

	/** Books the next free slot and returns how long to wait for it (zero when one is free now). */
	synchronized Duration book(int limit, Instant now) {
		this.slots.removeIf(slot -> !slot.plus(WINDOW).isAfter(now));
		Instant slot = now;
		if (this.slots.size() >= limit) {
			slot = this.slots.get(this.slots.size() - limit).plus(WINDOW);
		}
		this.slots.add(slot);
		return Duration.between(now, slot);
	}

}
