package com.luxuryforecast.trend.report;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Builds report content in the background; the client polls {@code GET /api/reports/{id}}. The AI writer is tried
 * first and the plain writer covers for it, so a report only fails when its data cannot be read.
 */
@Component
class ReportGenerator {

	private static final Logger log = LoggerFactory.getLogger(ReportGenerator.class);

	private final ReportRepository reports;

	private final ReportContextLoader contextLoader;

	private final AiReportWriter aiWriter;

	private final PlainReportWriter plainWriter;

	private final ReportProperties props;

	ReportGenerator(ReportRepository reports, ReportContextLoader contextLoader, AiReportWriter aiWriter,
			PlainReportWriter plainWriter, ReportProperties props) {
		this.reports = reports;
		this.contextLoader = contextLoader;
		this.aiWriter = aiWriter;
		this.plainWriter = plainWriter;
		this.props = props;
	}

	@Async
	public void generateAsync(long reportId) {
		long started = System.nanoTime();
		Report report = this.reports.findById(reportId).orElseThrow();
		report.markRunning();
		this.reports.save(report);
		try {
			ReportContext context = this.contextLoader.load(report.getRegion());
			Duration timeLeft = this.props.timeBudget().minusNanos(System.nanoTime() - started);
			ReportDraft draft = this.aiWriter.write(context, timeLeft).orElseGet(() -> this.plainWriter.write(context));
			report.complete(draft.content(), draft.citations());
		}
		catch (RuntimeException ex) {
			// The cause stays in the log; users see the error field.
			log.error("Report {} failed", reportId, ex);
			report.fail("The report could not be generated. Please try again.");
		}
		this.reports.save(report);
	}

}
