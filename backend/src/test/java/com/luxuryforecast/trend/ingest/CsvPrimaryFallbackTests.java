package com.luxuryforecast.trend.ingest;

import java.time.LocalDate;
import java.util.List;

import com.luxuryforecast.trend.TestcontainersConfiguration;
import com.luxuryforecast.trend.ingest.IngestionService.OnDemandCapacity;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** A CSV primary cannot fetch, so an automated fallback has to fill in where no import does. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "app.trends.provider=csv", "app.trends.fallback-provider=serpapi",
		"app.trends.serpapi.api-key=test-key", "app.trends.on-demand-term-limit=6" })
@ActiveProfiles("test")
class CsvPrimaryFallbackTests {

	private static final SerpApiStub stub = new SerpApiStub();

	@Autowired
	private IngestionService ingestion;

	@Autowired
	private CsvImportService csvImport;

	@Autowired
	private JdbcTemplate jdbc;

	@DynamicPropertySource
	static void stubUrl(DynamicPropertyRegistry registry) {
		registry.add("app.trends.serpapi.base-url", stub::url);
	}

	@AfterAll
	static void stopStub() {
		stub.stop();
	}

	@BeforeEach
	void reset() {
		stub.reset();
		for (String table : List.of("provider_usage", "provider_responses", "trend_interest", "trend_scores",
				"region_data")) {
			this.jdbc.update("delete from " + table);
		}
	}

	@Test
	void fallbackFetchesNewRegions() {
		assertThat(this.ingestion.onDemandCapacity()).isEqualTo(OnDemandCapacity.AVAILABLE);
		assertThat(this.ingestion.ingestRegion("DE", true)).isTrue();
		assertThat(stub.calls).hasValue(2);
		assertThat(count("select count(distinct trend_id) from trend_interest where region = 'DE'")).isEqualTo(6);
		assertThat(count("select count(*) from trend_scores where region = 'DE'")).isEqualTo(6);
	}

	@Test
	void weeklyRunLeavesCurrentImportsAlone() {
		importCsv("US", 2);
		assertThat(this.ingestion.ingestRegion("US", false)).isTrue();
		assertThat(stub.calls).hasValue(0);
		assertThat(origin("US")).isEqualTo("csv");
	}

	@Test
	void weeklyRunFetchesWhenImportsWereMissed() {
		importCsv("US", 3);
		assertThat(this.ingestion.ingestRegion("US", false)).isTrue();
		assertThat(stub.calls).hasValue(3);
		assertThat(origin("US")).isEqualTo("serpapi");
	}

	/** @param endWeeksAgo 1 for a file that ends with the last complete week */
	private void importCsv(String region, int endWeeksAgo) {
		LocalDate end = IngestionService.lastCompleteWeekStart().minusWeeks(endWeeksAgo - 1L);
		LocalDate start = end.minusWeeks(51);
		StringBuilder csv = new StringBuilder("Week,linen,burgundy,fashion\n");
		for (LocalDate week = start; !week.isAfter(end); week = week.plusWeeks(1)) {
			csv.append(week).append(",30,30,60\n");
		}
		this.csvImport.importCsv("test.csv", csv.toString(), region, "fashion", start, end, null);
	}

	private String origin(String region) {
		return this.jdbc.queryForObject("select provider from region_data where region = ?", String.class, region);
	}

	private int count(String sql) {
		return this.jdbc.queryForObject(sql, Integer.class);
	}

}
