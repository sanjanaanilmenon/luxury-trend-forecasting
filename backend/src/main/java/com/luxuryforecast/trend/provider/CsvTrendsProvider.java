package com.luxuryforecast.trend.provider;

import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * MVP default (requirements section 9.2). Data arrives by hand through {@code POST /api/admin/trends/import}, so
 * this provider never fetches; scheduled ingestion only rescores. It can re-parse imported files from
 * {@code provider_responses}.
 */
@Component
@ConditionalOnProperty(name = "app.trends.provider", havingValue = "csv", matchIfMissing = true)
class CsvTrendsProvider implements TrendsProvider {

	private final JsonMapper jsonMapper;

	private final GoogleTrendsCsvParser parser;

	CsvTrendsProvider(JsonMapper jsonMapper, GoogleTrendsCsvParser parser) {
		this.jsonMapper = jsonMapper;
		this.parser = parser;
	}

	@Override
	public String name() {
		return CsvPayload.PROVIDER;
	}

	@Override
	public boolean requiresAnchor() {
		return true;
	}

	@Override
	public int maxTermsPerRequest() {
		return 5;
	}

	@Override
	public boolean supportsAutomatedFetch() {
		return false;
	}

	@Override
	public String fetchRaw(TrendsQuery query) {
		throw new UnsupportedOperationException("CSV data arrives through POST /api/admin/trends/import");
	}

	@Override
	public TrendsResult parse(String rawPayload) {
		CsvPayload payload = this.jsonMapper.readValue(rawPayload, CsvPayload.class);
		return new TrendsResult(this.parser.parse(payload.csv()).series());
	}

}
