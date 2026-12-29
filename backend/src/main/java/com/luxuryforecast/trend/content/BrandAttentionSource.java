package com.luxuryforecast.trend.content;

import java.time.LocalDate;
import java.util.Map;

/** Daily public attention for a brand. Separate from {@link ContentSource} because it yields numbers, not articles. */
public interface BrandAttentionSource {

	boolean enabled();

	/**
	 * Views per day, both ends included. Days the source has no figure for are left out.
	 * @throws ContentSourceException when the source could not be read
	 */
	Map<LocalDate, Long> dailyViews(String brand, LocalDate from, LocalDate to);

}
