package com.luxuryforecast.trend.ai;

import java.util.Arrays;
import java.util.stream.Collectors;

/** Builds the Postgres regular expression that finds a term in text. */
final class KeywordPattern {

	private KeywordPattern() {
	}

	/**
	 * Matches whole words, joined by a space or hyphen, in singular or plural: "shoulder bags" finds "shoulder-bag",
	 * and "linen" does not find "linenette".
	 */
	static String of(String label) {
		return Arrays.stream(label.trim().split("[\\s-]+"))
			.map(KeywordPattern::word)
			.collect(Collectors.joining("[\\s-]+", "(^|\\W)", "(\\W|$)"));
	}

	private static String word(String word) {
		boolean plural = word.length() > 3 && word.endsWith("s") && !word.endsWith("ss");
		String stem = plural ? word.substring(0, word.length() - 1) : word;
		return stem.replaceAll("([^\\p{L}\\p{N}])", "\\\\$1") + "s?";
	}

}
