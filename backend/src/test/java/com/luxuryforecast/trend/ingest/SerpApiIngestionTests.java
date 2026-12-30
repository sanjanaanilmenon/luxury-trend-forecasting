package com.luxuryforecast.trend.ingest;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.luxuryforecast.trend.TestcontainersConfiguration;
import com.luxuryforecast.trend.ingest.CsvImportService.ImportResult;
import com.luxuryforecast.trend.provider.ProviderUnavailableException;
import com.luxuryforecast.trend.trends.TrendRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/** Ingestion through the SerpApi provider against a local stub, with the quota kept in Postgres. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "app.trends.provider=serpapi", "app.trends.serpapi.api-key=test-key",
		"app.trends.serpapi.monthly-limit=8", "app.trends.serpapi.on-demand-monthly-limit=5",
		"app.trends.on-demand-term-limit=6" })
@ActiveProfiles("test")
class SerpApiIngestionTests {

	private static final List<String> LABELS = List.of("sage green", "burgundy", "leather", "linen", "wide-leg",
			"oversized blazer", "ballet flats", "shoulder bags", "quiet luxury", "coquette");

	private static final SerpApiStub stub = new SerpApiStub();

	private final AtomicInteger calls = stub.calls;

	@Autowired
	private IngestionService ingestion;

	@Autowired
	private CsvImportService csvImport;

	@Autowired
	private DataPruner pruner;

	@Autowired
	private TrendRepository trends;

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
		this.jdbc.update("update trends set status = 'ACTIVE'");
		for (String table : List.of("provider_usage", "provider_responses", "trend_interest", "trend_scores",
				"region_data")) {
			this.jdbc.update("delete from " + table);
		}
	}

	@Test
	void storesAndScoresEveryTermThenUsesTheCache() {
		this.ingestion.ingestRegion("US", false);

		assertThat(this.calls).hasValue(3);
		assertThat(usage()).isEqualTo(3);
		assertThat(termsStored("US")).isEqualTo(10);
		assertThat(count("select count(*) from trend_interest where region = 'US'")).isEqualTo(10 * 52);
		assertThat(count("select count(*) from trend_scores where region = 'US'")).isEqualTo(10);

		this.ingestion.ingestRegion("US", false);
		assertThat(this.calls).hasValue(3);
	}

	@Test
	void oneFailedBatchKeepsTheOthers() {
		stub.failCall = call -> call == 2;
		this.ingestion.ingestRegion("US", false);
		assertThat(this.calls).hasValue(3);
		assertThat(termsStored("US")).isEqualTo(6);
		assertThat(incomplete("US")).isTrue();

		// The next run only repeats the failed batch.
		stub.reset();
		this.ingestion.ingestRegion("US", false);
		assertThat(this.calls).hasValue(1);
		assertThat(termsStored("US")).isEqualTo(10);
		assertThat(incomplete("US")).isFalse();
	}

	@Test
	void archivedTermsKeepTheirSeriesAndScores() {
		this.ingestion.ingestRegion("US", false);
		this.jdbc.update("update trends set status = 'ARCHIVED' where label = 'linen'");

		this.ingestion.ingestRegion("US", false);

		assertThat(termsStored("US")).isEqualTo(10);
		assertThat(scoresOf("linen")).isEqualTo(1);
		assertThat(scoresOf("burgundy")).isEqualTo(2);
	}

	@Test
	void aBatchWithoutResultsKeepsTheStoredTerms() {
		this.ingestion.ingestRegion("US", false);
		this.jdbc.update("delete from provider_responses");
		stub.reset();
		stub.emptyCall = call -> call == 2;

		this.ingestion.ingestRegion("US", false);

		assertThat(this.calls).hasValue(3);
		assertThat(termsStored("US")).isEqualTo(10);
		assertThat(count("select count(*) from trend_scores where region = 'US'")).isEqualTo(20);
		assertThat(incomplete("US")).isFalse();
	}

	@Test
	void archivedTermsDoNotHoldBackAnImport() {
		serpApiDataEndingWeeksAgo("US", 3);
		this.jdbc.update("update trends set status = 'ARCHIVED' where label = 'coquette'");
		importCsv("US", 1, LABELS.subList(0, 4));
		importCsv("US", 1, LABELS.subList(4, 8));

		assertThat(importCsv("US", 1, LABELS.subList(8, 9)).applied()).isTrue();

		assertThat(origin("US")).isEqualTo("csv");
		assertThat(scoresOf("coquette")).isEqualTo(1);
	}

	@Test
	void onDemandPullsTopTermsAndLeavesQuotaForTheWeeklyRun() {
		this.ingestion.ingestRegion("DE", true);
		assertThat(termsStored("DE")).isEqualTo(6);
		this.ingestion.ingestRegion("ES", true);
		assertThat(this.calls).hasValue(4);

		// One on-demand request is left, then the cap applies; the weekly run can still use the rest.
		this.ingestion.ingestRegion("JP", true);
		assertThat(termsStored("JP")).isEqualTo(4);
		assertThatExceptionOfType(ProviderUnavailableException.class)
			.isThrownBy(() -> this.ingestion.ingestRegion("BR", true));
		assertThat(this.calls).hasValue(5);
		this.ingestion.ingestRegion("US", false);
		assertThat(this.calls).hasValue(8);
		assertThatExceptionOfType(ProviderUnavailableException.class)
			.isThrownBy(() -> this.ingestion.ingestRegion("FR", false));
		assertThat(usage()).isEqualTo(8);
	}

	@Test
	void usesNewerImportedFilesWhenTheQuotaIsUsedUp() {
		serpApiDataEndingWeeksAgo("US", 3);
		useUpQuota();
		// Another provider's scale: one file out of three is not enough to take over.
		ImportResult first = importCsv("US", 1, LABELS.subList(0, 4));
		assertThat(first.applied()).isFalse();
		assertThat(first.message()).contains("another scale");
		assertThat(count("select count(*) from trend_interest where interest <> 100")).isZero();

		importCsv("US", 1, LABELS.subList(4, 8));
		// The last file completes the set, which replaces the region as a whole.
		assertThat(importCsv("US", 1, LABELS.subList(8, 10)).applied()).isTrue();
		assertThat(origin("US")).isEqualTo("csv");
		assertThat(termsStored("US")).isEqualTo(10);
		assertThat(count("select count(*) from trend_interest where interest <> 50")).isZero();

		// Nothing newer to fall back to, so the good data stays.
		assertThatExceptionOfType(ProviderUnavailableException.class)
			.isThrownBy(() -> this.ingestion.ingestRegion("US", false));
		assertThat(origin("US")).isEqualTo("csv");
		assertThat(termsStored("US")).isEqualTo(10);
	}

	@Test
	void fallbackReusesStoredFilesWhenTheRegionHasNoData() {
		importCsv("US", 1, LABELS.subList(0, 4));
		importCsv("US", 1, LABELS.subList(4, 8));
		this.jdbc.update("delete from trend_interest");
		this.jdbc.update("delete from region_data");
		stub.failCall = call -> call > 1;

		assertThat(this.ingestion.ingestRegion("US", false)).isTrue();

		// Eight imported terms beat the four the primary managed, and the two are not mixed.
		assertThat(origin("US")).isEqualTo("csv");
		assertThat(termsStored("US")).isEqualTo(8);
		assertThat(count("select count(*) from trend_interest where interest <> 50")).isZero();
	}

	@Test
	void olderImportNeverReplacesNewerData() {
		this.ingestion.ingestRegion("US", false);
		for (int i = 0; i < 10; i += 4) {
			ImportResult result = importCsv("US", 2, LABELS.subList(i, Math.min(i + 4, 10)));
			assertThat(result.applied()).isFalse();
			assertThat(result.message()).contains("already has data until");
		}
		assertThat(origin("US")).isEqualTo("serpapi");
	}

	@Test
	void partialPrimaryDataDoesNotMixWithImportedData() {
		for (int i = 0; i < 10; i += 4) {
			importCsv("US", 2, LABELS.subList(i, Math.min(i + 4, 10)));
		}
		stub.failCall = call -> call == 2;
		assertThatIllegalStateException().isThrownBy(() -> this.ingestion.ingestRegion("US", false));
		assertThat(origin("US")).isEqualTo("csv");
		assertThat(count("select count(*) from trend_interest where interest <> 50")).isZero();

		// The next run only needs the failed batch and then takes over completely.
		stub.reset();
		this.ingestion.ingestRegion("US", false);
		assertThat(this.calls).hasValue(1);
		assertThat(origin("US")).isEqualTo("serpapi");
		assertThat(count("select count(*) from trend_interest where interest <> 100")).isZero();
	}

	@Test
	void replacesFarOutdatedDataEvenWhenTermsAreLost() {
		importCsv("US", 10, LABELS.subList(0, 4));
		importCsv("US", 10, LABELS.subList(4, 8));
		stub.failCall = call -> call == 2;

		this.ingestion.ingestRegion("US", false);

		assertThat(origin("US")).isEqualTo("serpapi");
		assertThat(termsStored("US")).isEqualTo(6);
		// Terms that lost their series keep their score history but are no longer ranked by it.
		assertThat(LABELS.subList(0, 8)).allSatisfy(label -> assertThat(scoresOf(label)).isPositive());
		assertThat(this.trends.findScoredTrends("US", null, PageRequest.of(0, 20)).getTotalElements()).isEqualTo(6);
		assertThat(this.trends.findTopTrends("US", null, PageRequest.of(0, 20)).getContent())
			.filteredOn(t -> t.score() != null)
			.hasSize(6);
	}

	@Test
	void prunesOldRowsButKeepsTheNewestScore() {
		this.ingestion.ingestRegion("US", false);
		this.jdbc.update("""
				insert into trend_scores (trend_id, region, scored_at, score, components)
				select id, r, now() - interval '500 days', 1, '{}' from trends, (values ('US'), ('SE')) as regions(r)
				""");
		this.jdbc.update("""
				insert into trend_interest (trend_id, week_start, region, interest)
				select id, current_date - 7 * 261, 'SE', 1 from trends
				""");
		this.jdbc.update("""
				insert into region_data values ('SE', 'csv', 'fashion', current_date - 2000, current_date - 1827, now())
				""");
		this.jdbc.update("update provider_responses set expires_at = now() - interval '1 day' where id = "
				+ "(select min(id) from provider_responses)");

		var pruned = this.pruner.prune();

		assertThat(pruned).isEqualTo(new DataPruner.Pruned(1, 10, 10));
		assertThat(count("select count(*) from trend_scores where region = 'SE'")).isEqualTo(10);
		assertThat(count("select count(*) from region_data where region = 'SE'")).isZero();
		assertThat(count("select count(*) from trend_interest where region = 'US'")).isEqualTo(10 * 52);
	}

	/** Every CSV value is half the anchor's, so imported series are 50 and SerpApi's 100 everywhere. */
	private ImportResult importCsv(String region, int endWeeksAgo, List<String> terms) {
		LocalDate end = IngestionService.lastCompleteWeekStart().minusWeeks(endWeeksAgo - 1L);
		LocalDate start = end.minusWeeks(51);
		StringBuilder csv = new StringBuilder("Week," + String.join(",", terms) + ",fashion\n");
		for (LocalDate week = start; !week.isAfter(end); week = week.plusWeeks(1)) {
			csv.append(week).append(",30".repeat(terms.size())).append(",60\n");
		}
		return this.csvImport.importCsv("test.csv", csv.toString(), region, "fashion", start, end, null);
	}

	private void serpApiDataEndingWeeksAgo(String region, int weeks) {
		this.ingestion.ingestRegion(region, false);
		this.jdbc.update("delete from provider_responses");
		this.jdbc.update("update trend_interest set week_start = week_start - 7 * 100");
		this.jdbc.update("update trend_interest set week_start = week_start + 7 * ?", 100 - weeks);
		this.jdbc.update("update region_data set window_start = window_start - 7 * ?, window_end = window_end - 7 * ?",
				weeks, weeks);
	}

	private void useUpQuota() {
		this.jdbc.update("update provider_usage set request_count = 8");
	}

	private boolean incomplete(String region) {
		return this.jdbc.queryForObject("select incomplete from region_data where region = ?", Boolean.class, region);
	}

	private int scoresOf(String label) {
		return count("select count(*) from trend_scores s join trends t on t.id = s.trend_id where t.label = '" + label
				+ "'");
	}

	private String origin(String region) {
		return this.jdbc.queryForObject("select provider from region_data where region = ?", String.class, region);
	}

	private int usage() {
		return count("select coalesce(sum(request_count), 0) from provider_usage");
	}

	private int termsStored(String region) {
		return count("select count(distinct trend_id) from trend_interest where region = '" + region + "'");
	}

	private int count(String sql) {
		return this.jdbc.queryForObject(sql, Integer.class);
	}

}
