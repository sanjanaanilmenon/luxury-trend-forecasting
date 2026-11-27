package com.luxuryforecast.trend.report;

import java.util.List;

import com.luxuryforecast.trend.trends.TrendDtos.TrendSummary;
import com.luxuryforecast.trend.trends.TrendRepository;
import com.luxuryforecast.trend.trends.TrendService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Builds report content in the background; the client polls {@code GET /api/reports/{id}}.
 * <p>
 * Placeholder: lists the region's top scored trends. The real version retrieves linked articles (RAG), prompts the
 * LLM with forced citations under a per-report token cap, and fills {@link Citation}s.
 */
@Component
class ReportGenerator {

	private static final Logger log = LoggerFactory.getLogger(ReportGenerator.class);

	private static final int TOP_TRENDS = 10;

	private final ReportRepository reports;

	private final TrendRepository trends;

	ReportGenerator(ReportRepository reports, TrendRepository trends) {
		this.reports = reports;
		this.trends = trends;
	}

	@Async
	public void generateAsync(long reportId) {
		Report report = this.reports.findById(reportId).orElseThrow();
		report.markRunning();
		this.reports.save(report);
		try {
			List<TrendSummary> top = this.trends.findTopTrends(report.getRegion(), null, PageRequest.of(0, TOP_TRENDS))
				.getContent();
			report.complete(render(report.getRegion(), top), List.of());
		}
		catch (RuntimeException ex) {
			log.error("Report {} failed", reportId, ex);
			report.fail(ex.getMessage());
		}
		this.reports.save(report);
	}

	private static String render(String region, List<TrendSummary> top) {
		StringBuilder sb = new StringBuilder("# Trend report: ").append(region).append("\n\n");
		if (top.stream().allMatch(t -> t.score() == null)) {
			return sb.append("No scored trends yet for this region.\n").toString();
		}
		for (TrendSummary t : top) {
			if (t.score() != null) {
				sb.append(String.format("- **%s** (%s): score %.1f%n", t.label(), t.category(), t.score()));
			}
		}
		return sb.append('\n').append(TrendService.SOURCE_LABEL).append('\n').toString();
	}

}
