package com.luxuryforecast.trend.provider;

import java.time.LocalDate;

/** How an imported CSV file is stored in {@code provider_responses.payload}. */
public record CsvPayload(String fileName, String region, String anchorTerm, LocalDate startDate, LocalDate endDate,
		String csv) {

	public static final String PROVIDER = "csv";

}
