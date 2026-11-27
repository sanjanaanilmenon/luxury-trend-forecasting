package com.luxuryforecast.trend.report;

import java.time.Instant;
import java.util.List;

public final class ReportDtos {

	private ReportDtos() {
	}

	/** @param region ISO 3166-2 code; the user's default region when blank */
	public record CreateReportRequest(String region) {
	}

	public record ReportCreated(Long id, ReportStatus status) {
	}

	public record ReportResponse(Long id, ReportStatus status, String region, String content,
			List<Citation> citations, String error, Instant createdAt, Instant completedAt) {

		static ReportResponse of(Report r) {
			return new ReportResponse(r.getId(), r.getStatus(), r.getRegion(), r.getContent(), r.getCitations(),
					r.getError(), r.getCreatedAt(), r.getCompletedAt());
		}

	}

}
