package com.luxuryforecast.trend.ingest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import com.luxuryforecast.trend.ingest.CsvImportService.ImportResult;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Admin-only upload of a manually downloaded Google Trends CSV. */
@RestController
class CsvImportController {

	private final CsvImportService importService;

	CsvImportController(CsvImportService importService) {
		this.importService = importService;
	}

	@PostMapping(path = "/api/admin/trends/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ImportResult importCsv(@RequestPart("file") MultipartFile file, @RequestParam String region,
			@RequestParam String anchorTerm, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
			@RequestParam(required = false) Integer termCount) throws IOException {
		String csv = new String(file.getBytes(), StandardCharsets.UTF_8);
		return this.importService.importCsv(file.getOriginalFilename(), csv, region, anchorTerm, startDate, endDate,
				termCount);
	}

}
