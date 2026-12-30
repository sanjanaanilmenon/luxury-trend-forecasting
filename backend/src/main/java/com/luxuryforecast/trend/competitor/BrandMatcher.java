package com.luxuryforecast.trend.competitor;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Finds a brand's name or aliases as whole words, ignoring case in any script. Accents count: "Hermes" does not match
 * "Hermès" unless the user adds it as an alias, because the unaccented word can be another name.
 */
final class BrandMatcher {

	private static final Pattern APOSTROPHES = Pattern.compile("[\u2018\u2019\u02BC\uFF07]");

	private final Pattern pattern;

	BrandMatcher(Collection<String> names) {
		String alternatives = names.stream().map(BrandMatcher::toRegex).distinct().collect(Collectors.joining("|"));
		// \b is not used: it fails for names that end in punctuation, such as "A.P.C.".
		this.pattern = Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}])(?:" + alternatives + ")(?![\\p{L}\\p{M}\\p{N}])",
				Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	}

	/** The names of a competitor without blanks and duplicates, so equal sets can share one matcher. */
	static List<String> names(Competitor competitor) {
		return Stream.concat(Stream.of(competitor.getBrandName()), competitor.getAliases().stream())
			.map(BrandKey::of)
			.filter(n -> !n.isEmpty())
			.distinct()
			.sorted()
			.toList();
	}

	boolean matches(String text) {
		return text != null && this.pattern.matcher(normalize(text)).find();
	}

	private static String toRegex(String name) {
		return Arrays.stream(normalize(name).strip().split("\\s+")).map(Pattern::quote).collect(Collectors.joining("\\s+"));
	}

	private static String normalize(String text) {
		return APOSTROPHES.matcher(Normalizer.normalize(text, Normalizer.Form.NFC)).replaceAll("'");
	}

}
