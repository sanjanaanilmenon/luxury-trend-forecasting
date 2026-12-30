package com.luxuryforecast.trend.ingest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.luxuryforecast.trend.common.Regions;
import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.ingest.RegionSeriesStore.Outcome;
import com.luxuryforecast.trend.provider.CsvPayload;
import com.luxuryforecast.trend.provider.GoogleTrendsCsvParser;
import com.luxuryforecast.trend.provider.GoogleTrendsCsvParser.ParsedCsv;
import com.luxuryforecast.trend.provider.ProviderResponseCache;
import com.luxuryforecast.trend.provider.TrendsQuery;
import com.luxuryforecast.trend.provider.WeeklyPoint;
import com.luxuryforecast.trend.scoring.TrendScoringService;
import com.luxuryforecast.trend.trends.Trend;
import com.luxuryforecast.trend.trends.TrendRepository;
import com.luxuryforecast.trend.trends.TrendStatus;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.stereotype.Service;

/**
 * Manual weekly CSV import (requirements section 9.2): validate, store the raw file, rescale with the anchor,
 * replace the region's series and rescore.
 * <p>
 * While the region holds data from another provider or window, files are only collected: they take over together once
 * they cover every active term the region has, because the two scales must not be mixed (see {@link RegionSeriesStore}).
 */
@Service
public class CsvImportService {

	/** Web exports hold at most 5 terms: 4 tracked terms plus the anchor. */
	static final int MAX_TERMS_PER_FILE = 5;

	private final GoogleTrendsCsvParser parser;

	private final ProviderResponseCache responseCache;

	private final TrendRepository trends;

	private final RegionSeriesStore store;

	private final CsvSeriesAssembler files;

	private final TrendScoringService scoring;

	private final JsonMapper jsonMapper;

	private final AppProperties props;

	CsvImportService(GoogleTrendsCsvParser parser, ProviderResponseCache responseCache, TrendRepository trends,
			RegionSeriesStore store, CsvSeriesAssembler files, TrendScoringService scoring, JsonMapper jsonMapper,
			AppProperties props) {
		this.parser = parser;
		this.responseCache = responseCache;
		this.trends = trends;
		this.store = store;
		this.files = files;
		this.scoring = scoring;
		this.jsonMapper = jsonMapper;
		this.props = props;
	}

	/**
	 * @param expectedTermCount optional number of columns (including the anchor) the uploader declared
	 */
	public ImportResult importCsv(String fileName, String csv, String region, String anchorTerm, LocalDate startDate,
			LocalDate endDate, Integer expectedTermCount) {
		String code = Regions.normalize(region);
		ParsedCsv parsed = this.parser.parse(csv);
		validate(parsed, code, anchorTerm, startDate, endDate, expectedTermCount);

		Map<String, Trend> byLabel = this.trends.findAll()
			.stream()
			.collect(Collectors.toMap(t -> t.getLabel().toLowerCase(Locale.ROOT), Function.identity()));
		CsvPayload file = new CsvPayload(fileName, code, anchorTerm, startDate, endDate, csv);
		RegionSeries imported = this.files.read(file);
		if (imported.series().isEmpty()) {
			throw new IllegalArgumentException("The file has no terms besides the anchor");
		}
		List<String> unknown = imported.series().keySet()
			.stream()
			.filter(t -> !byLabel.containsKey(t.toLowerCase(Locale.ROOT)))
			.toList();
		if (!unknown.isEmpty()) {
			throw new IllegalArgumentException("Not tracked terms: " + unknown);
		}

		TrendsQuery query = new TrendsQuery(parsed.terms(), code, startDate, endDate);
		this.responseCache.store(CsvPayload.PROVIDER, query.requestKey(), code, this.jsonMapper.writeValueAsString(file),
				this.props.trends().csvRetention());
		// Archived terms can still be imported, but nobody exports them any more, so a set is complete without them.
		Set<String> active = this.trends.findByStatus(TrendStatus.ACTIVE)
			.stream()
			.map(t -> t.getLabel().toLowerCase(Locale.ROOT))
			.collect(Collectors.toSet());
		Outcome outcome = this.store.publish(code, this.files.matching(code, imported, byLabel.keySet(), active),
				byLabel);
		if (outcome.stored()) {
			this.scoring.scoreRegion(code);
		}

		int weeks = imported.series().values().iterator().next().size();
		String message = outcome.stored() ? null : "The file is kept but not shown yet: " + outcome.reason();
		return new ImportResult(code, new ArrayList<>(imported.series().keySet()), weeks, Instant.now(),
				outcome.stored(), message);
	}

	private static void validate(ParsedCsv parsed, String region, String anchorTerm, LocalDate startDate,
			LocalDate endDate, Integer expectedTermCount) {
		if (parsed.terms().stream().noneMatch(t -> t.equalsIgnoreCase(anchorTerm))) {
			throw new IllegalArgumentException("Anchor term '" + anchorTerm + "' is missing from the file");
		}
		if (parsed.terms().size() > MAX_TERMS_PER_FILE) {
			throw new IllegalArgumentException("At most " + MAX_TERMS_PER_FILE + " terms per file");
		}
		if (expectedTermCount != null && expectedTermCount != parsed.terms().size()) {
			throw new IllegalArgumentException(
					"Declared " + expectedTermCount + " terms but the file has " + parsed.terms().size());
		}
		if (parsed.regionName() != null && region.length() == 2
				&& !parsed.regionName().equalsIgnoreCase(Regions.countryName(region))) {
			throw new IllegalArgumentException(
					"File is for '" + parsed.regionName() + "' but region " + region + " was declared");
		}
		List<WeeklyPoint> first = parsed.series().values().iterator().next();
		LocalDate firstWeek = first.get(0).weekStart();
		LocalDate lastWeek = first.get(first.size() - 1).weekStart();
		// Weeks start on Sunday, so allow the declared dates to fall anywhere within the first and last week.
		if (firstWeek.isAfter(startDate) || firstWeek.plusDays(6).isBefore(startDate) || lastWeek.isAfter(endDate)
				|| lastWeek.plusDays(6).isBefore(endDate)) {
			throw new IllegalArgumentException("File covers " + firstWeek + " to " + lastWeek
					+ ", which does not match the declared range " + startDate + " to " + endDate);
		}
	}

	/**
	 * @param applied false when the file was stored but the region still shows its previous data
	 * @param message why the file was not applied; null when it was
	 */
	public record ImportResult(String region, List<String> termsImported, int weeks, Instant importedAt,
			boolean applied, String message) {
	}

}
