package com.luxuryforecast.trend.report;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.luxuryforecast.trend.report.ReportContext.SourceDoc;
import com.luxuryforecast.trend.report.ReportContext.TrendFacts;
import com.luxuryforecast.trend.trends.TrendService;

import org.springframework.stereotype.Component;

/** Builds a report from stored scores and linked articles with fixed wording; used whenever AI text is unavailable. */
@Component
class PlainReportWriter {

	static final String NOTICE = "This report was assembled without AI, from stored scores and linked articles.";

	ReportDraft write(ReportContext context) {
		StringBuilder sb = new StringBuilder(title(context)).append('*').append(NOTICE).append("*\n\n");
		if (context.trends().isEmpty()) {
			return new ReportDraft(sb.append("No scored trends yet for this region.\n").toString(), List.of());
		}
		List<Citation> citations = new ArrayList<>();
		sb.append("## At a glance\n\n");
		sb.append("- Highest score: ").append(names(context.trends().stream().limit(3).toList())).append('\n');
		append(sb, "- Rising against their baseline: ", context.trends().stream().filter(t -> growth(t) > 0).toList());
		append(sb, "- Below their baseline: ", context.trends().stream().filter(t -> growth(t) < 0).toList());
		sb.append("\n## Top trends\n");
		for (TrendFacts trend : context.trends()) {
			sb.append("\n### ").append(Markdown.escape(trend.label())).append("\n\n");
			sb.append(String.format(Locale.ROOT, "- Score **%.1f** out of 100 (%s)%n", trend.score(), trend.category()));
			if (!trend.components().isEmpty()) {
				sb.append(String.format(Locale.ROOT,
						"- Recent search interest averages %.1f against a baseline of %.1f (%+d%%)%n",
						trend.component("level"), trend.component("baseline"), Math.round(growth(trend) * 100)));
				sb.append(duration((int) trend.component("durationWeeks")));
			}
			for (int index : trend.sources()) {
				SourceDoc source = context.sources().get(index - 1);
				sb.append("- Related coverage: ").append(Markdown.escape(source.title())).append(" (")
					.append(Markdown.escape(source.sourceName()));
				if (source.published() != null) {
					sb.append(", ").append(source.published());
				}
				sb.append(") [").append(cite(source, citations)).append("]\n");
			}
		}
		if (citations.isEmpty()) {
			sb.append("\nNo articles are linked to these trends yet.\n");
		}
		return new ReportDraft(normalizeLines(sb.append('\n').append(TrendService.SOURCE_LABEL).append('\n')),
				List.copyOf(citations));
	}

	static String title(ReportContext context) {
		return "# Trend report: " + context.region() + "\n\n";
	}

	private static int cite(SourceDoc source, List<Citation> citations) {
		for (Citation c : citations) {
			if (c.articleId().equals(source.articleId())) {
				return c.index();
			}
		}
		citations.add(source.cite(citations.size() + 1));
		return citations.size();
	}

	private static String duration(int weeks) {
		return switch (weeks) {
			case 0 -> "- The latest week is not above the baseline\n";
			case 1 -> "- Above the baseline for 1 week, which may be a short spike\n";
			default -> "- Above the baseline for " + weeks + " weeks in a row\n";
		};
	}

	private static void append(StringBuilder sb, String prefix, List<TrendFacts> trends) {
		if (!trends.isEmpty()) {
			sb.append(prefix).append(names(trends)).append('\n');
		}
	}

	private static String names(List<TrendFacts> trends) {
		return String.join(", ", trends.stream().map(t -> Markdown.escape(t.label())).toList());
	}

	private static double growth(TrendFacts trend) {
		return trend.component("growth");
	}

	/** {@code %n} follows the platform; stored Markdown should not. */
	private static String normalizeLines(StringBuilder sb) {
		return sb.toString().replace("\r\n", "\n");
	}

}
