package com.luxuryforecast.trend.report;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Picks the part of an article that says most about a trend. Chunks are ranked by the words they share with the
 * term, which needs no extra embedding calls or storage for each chunk.
 */
final class ArticleExcerpt {

	private ArticleExcerpt() {
	}

	static String of(String content, String label, int maxChars) {
		if (content == null || content.isBlank()) {
			return "";
		}
		List<String> words = Arrays.stream(label.toLowerCase(Locale.ROOT).split("[\\s-]+"))
			.map(w -> (w.length() > 3 && w.endsWith("s")) ? w.substring(0, w.length() - 1) : w)
			.toList();
		String best = "";
		long bestScore = -1;
		for (String chunk : chunks(content.replaceAll("\\s+", " ").trim(), maxChars)) {
			String lower = chunk.toLowerCase(Locale.ROOT);
			long score = words.stream().filter(lower::contains).count();
			if (score > bestScore) {
				best = chunk;
				bestScore = score;
			}
		}
		return best;
	}

	/** Splits at sentence ends where possible, otherwise at a space. */
	static List<String> chunks(String text, int maxChars) {
		List<String> chunks = new ArrayList<>();
		int start = 0;
		while (text.length() - start > maxChars) {
			int end = text.lastIndexOf(". ", start + maxChars - 1) + 1;
			if (end <= start + maxChars / 2) {
				end = text.lastIndexOf(' ', start + maxChars);
			}
			if (end <= start) {
				end = start + maxChars;
			}
			chunks.add(text.substring(start, end).trim());
			start = end;
		}
		chunks.add(text.substring(start).trim());
		return chunks;
	}

}
