package com.luxuryforecast.trend.content;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Called every few hours by a scheduled GitHub Actions workflow with the {@code X-Internal-Secret} header. */
@RestController
class InternalContentController {

	private final ContentIngestionService ingestion;

	InternalContentController(ContentIngestionService ingestion) {
		this.ingestion = ingestion;
	}

	@PostMapping("/internal/ingest/content")
	ResponseEntity<Map<String, String>> ingest() {
		String status = this.ingestion.start() ? "started" : "already running";
		return ResponseEntity.accepted().body(Map.of("status", status));
	}

}
