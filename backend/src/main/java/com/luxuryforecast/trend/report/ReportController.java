package com.luxuryforecast.trend.report;

import java.net.URI;

import com.luxuryforecast.trend.common.CurrentUser;
import com.luxuryforecast.trend.report.ReportDtos.CreateReportRequest;
import com.luxuryforecast.trend.report.ReportDtos.ReportCreated;
import com.luxuryforecast.trend.report.ReportDtos.ReportResponse;
import com.luxuryforecast.trend.report.ReportService.PdfFile;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
class ReportController {

	private final ReportService service;

	ReportController(ReportService service) {
		this.service = service;
	}

	/** Returns 202 immediately; poll the Location URL until status is COMPLETED or FAILED. */
	@PostMapping
	ResponseEntity<ReportCreated> start(@AuthenticationPrincipal Jwt jwt,
			@RequestBody(required = false) CreateReportRequest request) {
		ReportCreated created = this.service.start(CurrentUser.id(jwt), request);
		return ResponseEntity.accepted().location(URI.create("/api/reports/" + created.id())).body(created);
	}

	@GetMapping("/{id}")
	ReportResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return this.service.get(CurrentUser.id(jwt), id);
	}

	/** 409 until the report is COMPLETED. */
	@GetMapping("/{id}/export")
	ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		PdfFile pdf = this.service.export(CurrentUser.id(jwt), id);
		return ResponseEntity.ok()
			.contentType(MediaType.APPLICATION_PDF)
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(pdf.name()).build().toString())
			.body(pdf.bytes());
	}

}
