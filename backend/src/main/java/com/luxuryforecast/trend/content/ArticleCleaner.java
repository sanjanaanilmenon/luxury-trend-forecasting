package com.luxuryforecast.trend.content;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;

/** Turns untrusted source fields into bounded plain text and comparable URLs and titles. */
final class ArticleCleaner {

	static final int MAX_TITLE_LENGTH = 1000;

	private static final int MAX_URL_LENGTH = 2048;

	private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}]+");

	/** Control characters (Postgres rejects NUL) and invisible ones that would split a word in two. */
	private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cc}\\u00AD\\u200B\\u2060\\uFEFF&&[^\\s]]");

	private static final Pattern NOT_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");

	private static final Pattern TRACKING_PARAM = Pattern
		.compile("(utm_[^=]*|fbclid|gclid|dclid|msclkid|igshid|mc_cid|mc_eid)(=.*)?", Pattern.CASE_INSENSITIVE);

	private ArticleCleaner() {
	}

	static String text(String html, int maxLength) {
		if (html == null) {
			return "";
		}
		String text = INVISIBLE.matcher(Jsoup.parseBodyFragment(html).text()).replaceAll("");
		text = Normalizer.normalize(WHITESPACE.matcher(text).replaceAll(" ").strip(), Normalizer.Form.NFC);
		if (text.length() <= maxLength) {
			return text;
		}
		int end = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
		return text.substring(0, end).stripTrailing();
	}

	/**
	 * The URL without fragment and tracking parameters, with a lower-case scheme and host. Empty unless it is an
	 * absolute http or https URL.
	 */
	static Optional<String> url(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		URI uri;
		try {
			uri = new URI(raw.strip());
		}
		catch (URISyntaxException ex) {
			return Optional.empty();
		}
		String scheme = (uri.getScheme() != null) ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
		if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null || uri.getUserInfo() != null) {
			return Optional.empty();
		}
		StringBuilder url = new StringBuilder(scheme).append("://").append(uri.getHost().toLowerCase(Locale.ROOT));
		int defaultPort = scheme.equals("https") ? 443 : 80;
		if (uri.getPort() != -1 && uri.getPort() != defaultPort) {
			url.append(':').append(uri.getPort());
		}
		url.append(uri.getRawPath().isEmpty() ? "/" : uri.getRawPath());
		if (uri.getRawQuery() != null) {
			String query = Arrays.stream(uri.getRawQuery().split("&"))
				.filter(p -> !p.isEmpty() && !TRACKING_PARAM.matcher(p).matches())
				.collect(Collectors.joining("&"));
			if (!query.isEmpty()) {
				url.append('?').append(query);
			}
		}
		return (url.length() <= MAX_URL_LENGTH) ? Optional.of(url.toString()) : Optional.empty();
	}

	/** Equal for titles that differ only in case, punctuation or spacing. */
	static String titleHash(String title) {
		String key = Normalizer.normalize(title, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
		String words = NOT_ALPHANUMERIC.matcher(key).replaceAll(" ").strip();
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
				.digest((words.isEmpty() ? key : words).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
