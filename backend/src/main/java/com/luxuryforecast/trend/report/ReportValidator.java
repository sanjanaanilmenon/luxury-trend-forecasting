package com.luxuryforecast.trend.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.luxuryforecast.trend.report.ReportContext.SourceDoc;

/**
 * Checks generated report text against the context it was written from:
 * <ul>
 * <li>citation markers of sources that were not provided are removed</li>
 * <li>paragraphs and bullets left without a marker are deleted</li>
 * <li>paragraphs and bullets with a figure that is in neither the trend data nor a cited source are deleted</li>
 * <li>headings lose a figure that is in neither, or are deleted when nothing is left</li>
 * <li>links, images and HTML are stripped, because article text could have asked for them</li>
 * </ul>
 * The text is rejected if too much had to be deleted or if no source is cited. The check cannot tell whether a cited
 * source really supports the sentence; it only rules out invented sources and figures.
 */
final class ReportValidator {

	/** Share of paragraphs and bullets that may be deleted before the whole text is distrusted. */
	static final double MAX_DELETED = 0.34;

	/** Shown in place of the {@code [data]} marker. */
	static final String DATA_LABEL = "(Google Trends)";

	private static final Pattern MARKER = Pattern
		.compile("[\\[【](\\d{1,4}(?:\\s*[,;–-]\\s*\\d{1,4})*)[\\]】]");

	private static final Pattern DATA_MARKER = Pattern.compile("(?i)[\\[【]data[\\]】]");

	private static final Pattern MIXED_MARKER = Pattern.compile("(?i)\\[(?:data|\\d{1,4})(?:\\s*,\\s*(?:data|\\d{1,4}))+\\]");

	private static final Pattern RANGE = Pattern.compile("(\\d+)\\s*[–-]\\s*(\\d+)");

	/** A heading may name a year or season, such as "Outlook for 2027", that no source mentions. */
	private static final Pattern YEAR = Pattern.compile("(?<![\\p{L}\\d.,])20\\d{2}(?![\\d.,]*\\d|\\s?%)");

	private static final Pattern NUMBER = Pattern
		.compile("(?<![\\p{L}\\d.,])\\d+(?:,\\d{3})*(?:\\.\\d+)?(?:\\s?%)?");

	private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s+.*");

	private static final Pattern LIST_ITEM = Pattern.compile("^\\s*(?:[-*+]|\\d{1,2}[.)])\\s+.*");

	private ReportValidator() {
	}

	/** Returns the cleaned text with citations renumbered in reading order, or empty if it cannot be trusted. */
	static Optional<ReportDraft> validate(String generated, ReportContext context) {
		List<Block> kept = new ArrayList<>();
		int claims = 0;
		int deleted = 0;
		Set<BigDecimal> facts = numbers(ReportPrompt.facts(context));
		for (Block block : blocks(stripActiveContent(generated))) {
			if (block.heading()) {
				supportedHeading(block.text(), facts, context).ifPresent(text -> kept.add(new Block(true, text)));
				continue;
			}
			claims++;
			String text = normalizeMarkers(block.text(), context.sources().size());
			Set<Integer> cited = citedIndexes(text);
			boolean hasMarker = !cited.isEmpty() || DATA_MARKER.matcher(text).find();
			if (hasMarker && figuresSupported(text, cited, facts, context)) {
				kept.add(new Block(false, text));
			}
			else {
				deleted++;
			}
		}
		if (claims == 0 || (double) deleted / claims > MAX_DELETED) {
			return Optional.empty();
		}
		return renumber(render(withoutEmptySections(kept)), context);
	}

	private static Optional<ReportDraft> renumber(String text, ReportContext context) {
		Map<Integer, Integer> newIndexes = new LinkedHashMap<>();
		String content = MARKER.matcher(text)
			.replaceAll(m -> "[" + newIndexes.computeIfAbsent(Integer.valueOf(m.group(1)), i -> newIndexes.size() + 1)
					+ "]");
		// The space matters: "[1](Google Trends)" would read as a Markdown link.
		content = DATA_MARKER.matcher(content).replaceAll(" " + DATA_LABEL).replaceAll("(?<=\\S) {2,}\\(", " (");
		if (newIndexes.isEmpty() || Markdown.hasActiveContent(content)) {
			return Optional.empty();
		}
		List<Citation> citations = newIndexes.entrySet()
			.stream()
			.map(e -> context.sources().get(e.getKey() - 1).cite(e.getValue()))
			.toList();
		return Optional.of(new ReportDraft(content, citations));
	}

	private static String stripActiveContent(String text) {
		return Markdown.lines(text)
			.stream()
			.filter(line -> !line.matches("^\\s*(```|~~~).*") && !line.matches("^\\s*\\[[^\\]]+\\]:.*"))
			.map(line -> line.replaceAll("!\\[[^\\]]*\\](\\([^)]*\\))?", "")
				.replaceAll("(?i)(\\[(?:data|\\d[^\\]]*)\\])\\([^)]*\\)", "$1")
				.replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
				.replaceAll("<[^>]*>", "")
				.replaceAll("(?i)\\bhttps?://\\S+", ""))
			.collect(Collectors.joining("\n"));
	}

	/** The heading without markers, cut before its colon or dash if a figure after it is unsupported. */
	private static Optional<String> supportedHeading(String heading, Set<BigDecimal> facts, ReportContext context) {
		Set<Integer> cited = citedIndexes(normalizeMarkers(heading, context.sources().size()));
		String text = headingText(heading);
		String cut = text.replaceFirst("\\s*(?::|\\s[–—-])\\s.*$", "");
		return Stream.of(text, cut)
			.filter(t -> HEADING.matcher(t).matches())
			.filter(t -> figuresSupported(YEAR.matcher(t.replaceFirst("^#+\\s+", "")).replaceAll(""), cited, facts,
					context))
			.findFirst();
	}

	private static String headingText(String heading) {
		String text = DATA_MARKER.matcher(MARKER.matcher(heading).replaceAll("")).replaceAll("").trim();
		// The report adds its own title, so generated headings start at the second level.
		return text.startsWith("# ") ? "#" + text : text;
	}

	/** Turns {@code [1, 3]}, {@code [1, data]} and {@code [1-3]} into single markers and drops those without a source. */
	private static String normalizeMarkers(String text, int sourceCount) {
		String split = MIXED_MARKER.matcher(text).replaceAll(m -> m.group().replaceAll("\\s*,\\s*", "]["));
		return MARKER.matcher(split).replaceAll(m -> {
			Set<Integer> indexes = new TreeSet<>();
			for (String part : m.group(1).split("\\s*[,;]\\s*")) {
				Matcher range = RANGE.matcher(part);
				if (!range.matches() && !part.matches("\\d+")) {
					continue; // a date such as [2026-12-30], which names no source
				}
				int from = Integer.parseInt(range.matches() ? range.group(1) : part);
				int to = range.matches() ? Integer.parseInt(range.group(2)) : from;
				for (int i = from; i <= Math.min(to, sourceCount); i++) {
					if (i >= 1) {
						indexes.add(i);
					}
				}
			}
			return indexes.stream().map(i -> "[" + i + "]").collect(Collectors.joining());
		});
	}

	private static Set<Integer> citedIndexes(String text) {
		return MARKER.matcher(text)
			.results()
			.map(m -> Integer.valueOf(m.group(1)))
			.collect(Collectors.toCollection(TreeSet::new));
	}

	private static boolean figuresSupported(String text, Set<Integer> cited, Set<BigDecimal> facts,
			ReportContext context) {
		Set<BigDecimal> allowed = new TreeSet<>(facts);
		for (int index : cited) {
			SourceDoc source = context.sources().get(index - 1);
			allowed.addAll(numbers(ReportPrompt.sourceText(source)));
		}
		String claim = MARKER.matcher(text).replaceAll("").replaceFirst("^\\s*\\d{1,2}[.)]\\s+", "");
		return NUMBER.matcher(claim).results().map(MatchResult::group).allMatch(n -> supported(n, allowed));
	}

	/** Small whole numbers are counts and ranks ("three of the top 5"), not figures to look up. */
	private static boolean supported(String figure, Set<BigDecimal> allowed) {
		BigDecimal value = parse(figure);
		if (!figure.contains("%") && !figure.contains(".") && value.compareTo(BigDecimal.TEN) <= 0) {
			return true;
		}
		return allowed.stream().anyMatch(a -> a.setScale(value.scale(), RoundingMode.HALF_UP).compareTo(value) == 0);
	}

	private static Set<BigDecimal> numbers(String text) {
		return NUMBER.matcher(text)
			.results()
			.map(m -> parse(m.group()))
			.collect(Collectors.toCollection(TreeSet::new));
	}

	private static BigDecimal parse(String figure) {
		return new BigDecimal(figure.replace(",", "").replace("%", "").trim());
	}

	/** Groups lines into headings, list items and paragraphs. */
	private static List<Block> blocks(String text) {
		List<Block> blocks = new ArrayList<>();
		boolean open = false;
		for (String line : Markdown.lines(text)) {
			if (line.isBlank() || line.matches("^\\s*([-*_=]\\s*){3,}$")) {
				open = false;
			}
			else if (HEADING.matcher(line.trim()).matches()) {
				blocks.add(new Block(true, line.trim()));
				open = false;
			}
			else if (LIST_ITEM.matcher(line).matches() || !open) {
				blocks.add(new Block(false, line.stripTrailing()));
				open = true;
			}
			else {
				Block last = blocks.removeLast();
				blocks.add(new Block(false, last.text() + " " + line.trim()));
			}
		}
		return blocks;
	}

	private static List<Block> withoutEmptySections(List<Block> blocks) {
		List<Block> result = new ArrayList<>();
		for (Block block : blocks.reversed()) {
			boolean empty = block.heading()
					&& (result.isEmpty() || (result.getFirst().heading() && result.getFirst().level() <= block.level()));
			if (!empty) {
				result.addFirst(block);
			}
		}
		return result;
	}

	private static String render(List<Block> blocks) {
		StringBuilder sb = new StringBuilder();
		boolean previousItem = false;
		for (Block block : blocks) {
			boolean item = !block.heading() && LIST_ITEM.matcher(block.text()).matches();
			if (!sb.isEmpty()) {
				sb.append((item && previousItem) ? "\n" : "\n\n");
			}
			sb.append(block.text());
			previousItem = item;
		}
		return sb.append('\n').toString();
	}

	private record Block(boolean heading, String text) {

		int level() {
			return this.text.indexOf(' ');
		}

	}

}
