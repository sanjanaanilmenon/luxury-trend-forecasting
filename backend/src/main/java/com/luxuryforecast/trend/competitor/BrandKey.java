package com.luxuryforecast.trend.competitor;

import java.text.Normalizer;
import java.util.Locale;

/** Identifies a brand across users, whose spellings can differ in case and spacing. */
final class BrandKey {

	private BrandKey() {
	}

	static String of(String brandName) {
		return Normalizer.normalize(brandName, Normalizer.Form.NFC)
			.strip()
			.replaceAll("\\s+", " ")
			.toLowerCase(Locale.ROOT);
	}

}
