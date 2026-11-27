package com.luxuryforecast.trend.report;

import com.luxuryforecast.trend.common.NotFoundException;
import com.luxuryforecast.trend.region.RegionService;
import com.luxuryforecast.trend.report.ReportDtos.CreateReportRequest;
import com.luxuryforecast.trend.report.ReportDtos.ReportCreated;
import com.luxuryforecast.trend.report.ReportDtos.ReportResponse;
import com.luxuryforecast.trend.user.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Starts report jobs and serves their status. Rate limiting (Bucket4j) is still to be added. */
@Service
public class ReportService {

	private final ReportRepository reports;

	private final ReportGenerator generator;

	private final RegionService regions;

	private final UserRepository users;

	ReportService(ReportRepository reports, ReportGenerator generator, RegionService regions, UserRepository users) {
		this.reports = reports;
		this.generator = generator;
		this.regions = regions;
		this.users = users;
	}

	/** Not transactional: the row must be committed before the async job reads it. */
	public ReportCreated start(long userId, CreateReportRequest request) {
		String requested = (request == null) ? null : request.region();
		if (!StringUtils.hasText(requested)) {
			requested = this.users.findById(userId).map(u -> u.getDefaultRegion()).orElse(null);
		}
		Report report = this.reports.save(new Report(userId, this.regions.resolve(requested)));
		this.generator.generateAsync(report.getId());
		return new ReportCreated(report.getId(), report.getStatus());
	}

	public ReportResponse get(long userId, long id) {
		return ReportResponse.of(this.reports.findByIdAndUserId(id, userId)
			.orElseThrow(() -> new NotFoundException("Report", id)));
	}

}
