package com.luxuryforecast.trend.common;

import java.util.Locale;
import java.util.regex.Pattern;

/** Helpers for ISO 3166-2 region codes: a country, optionally with a subdivision ({@code US}, {@code US-CA}). */
public final class Regions {

	private static final Pattern CODE = Pattern.compile("^[A-Z]{2}(-[A-Z0-9]{1,3})?$");

	private Regions() {
	}

	/** Upper-cases and validates a region code. */
	public static String normalize(String region) {
		String code = (region == null) ? "" : region.trim().toUpperCase(Locale.ROOT);
		if (!CODE.matcher(code).matches()) {
			throw new IllegalArgumentException("Invalid ISO 3166-2 region code: " + region);
		}
		return code;
	}

	/** English country name for the country part of a code, for example GB is "United Kingdom". */
	public static String countryName(String code) {
		return Locale.of("", code.substring(0, 2)).getDisplayCountry(Locale.ENGLISH);
	}

	public static String displayName(String code) {
		String name = countryName(code);
		return (code.length() > 2) ? name + " (" + code + ")" : name;
	}

}
