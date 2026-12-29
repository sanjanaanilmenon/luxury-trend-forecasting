package com.luxuryforecast.trend.report;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import com.luxuryforecast.trend.common.NotFoundException;
import com.luxuryforecast.trend.common.Regions;
import com.luxuryforecast.trend.region.RegionService;
import com.luxuryforecast.trend.report.ReportDtos.CreateReportRequest;
import com.luxuryforecast.trend.report.ReportDtos.ReportCreated;
import com.luxuryforecast.trend.report.ReportDtos.ReportResponse;
import com.luxuryforecast.trend.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/** Starts report jobs, serves their status and exports finished reports. */
@Service
public class ReportService {

	private static final Logger log = LoggerFactory.getLogger(ReportService.class);

	private static final String INTERRUPTED = "The report was interrupted. Please start a new one.";

	/** Well past the time budget (under 60 seconds), so a job this old is gone. */
	private static final Duration ABANDONED_AFTER = Duration.ofMinutes(2);

	private final ReportRepository reports;

	private final ReportGenerator generator;

	private final RegionService regions;

	private final UserRepository users;

	private final ReportRateLimiter rateLimiter;

	private final ReportPdfWriter pdfWriter;

	private final Instant startedAt = Instant.now();

	ReportService(ReportRepository reports, ReportGenerator generator, RegionService regions, UserRepository users,
			ReportRateLimiter rateLimiter, ReportPdfWriter pdfWriter) {
		this.reports = reports;
		this.generator = generator;
		this.regions = regions;
		this.users = users;
		this.rateLimiter = rateLimiter;
		this.pdfWriter = pdfWriter;
	}

	/**
	 * Jobs run in memory, so none from before this start survives. A job still finishing on another instance during a
	 * deployment overwrites the failure with its result.
	 */
	@EventListener
	void failInterruptedReports(ApplicationStartedEvent event) {
		int failed = this.reports.failUnfinished(this.startedAt, INTERRUPTED, Instant.now());
		if (failed > 0) {
			log.warn("Marked {} reports interrupted by a restart as failed", failed);
		}
	}

	/** Not transactional: the row must be committed before the async job reads it. */
	public ReportCreated start(long userId, CreateReportRequest request) {
		String requested = (request == null) ? null : request.region();
		if (StringUtils.hasText(requested)) {
			requested = Regions.normalize(requested); // a typo should not use up the allowance
		}
		else {
			requested = this.users.findById(userId).map(u -> u.getDefaultRegion()).orElse(null);
		}
		this.rateLimiter.consume(userId);
		Report report = this.reports.save(new Report(userId, this.regions.resolve(requested)));
		this.generator.generateAsync(report.getId());
		return new ReportCreated(report.getId(), report.getStatus());
	}

	public ReportResponse get(long userId, long id) {
		Report report = find(userId, id);
		boolean unfinished = report.getStatus() == ReportStatus.PENDING || report.getStatus() == ReportStatus.RUNNING;
		Instant cutoff = Instant.now().minus(ABANDONED_AFTER);
		if (unfinished && report.getCreatedAt().isBefore(cutoff)) {
			// Covers a job lost while another instance was already running, which the startup check misses.
			this.reports.failUnfinished(cutoff, INTERRUPTED, Instant.now());
			report = find(userId, id);
		}
		return ReportResponse.of(report);
	}

	public PdfFile export(long userId, long id) {
		Report report = find(userId, id);
		if (report.getStatus() != ReportStatus.COMPLETED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Report " + id + " is not completed");
		}
		String date = report.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
		return new PdfFile("trend-report-" + report.getRegion() + "-" + date + ".pdf", this.pdfWriter.write(report));
	}

	private Report find(long userId, long id) {
		return this.reports.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Report", id));
	}

	public record PdfFile(String name, byte[] bytes) {
	}

}
