package com.luxuryforecast.trend.ingest;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Called weekly by a scheduled GitHub Actions workflow with the {@code X-Internal-Secret} header. */
@RestController
class InternalIngestController {

	private final IngestionService ingestion;

	InternalIngestController(IngestionService ingestion) {
		this.ingestion = ingestion;
	}

	@PostMapping("/internal/ingest")
	ResponseEntity<Map<String, String>> ingest() {
		this.ingestion.runScheduledAsync();
		return ResponseEntity.accepted().body(Map.of("status", "started"));
	}

}
