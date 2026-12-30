package com.luxuryforecast.trend.ingest;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.luxuryforecast.trend.ingest.RegionSeries.Coverage;
import com.luxuryforecast.trend.provider.CsvPayload;
import com.luxuryforecast.trend.provider.GoogleTrendsCsvParser;
import com.luxuryforecast.trend.provider.ProviderResponseCache;
import com.luxuryforecast.trend.provider.WeeklyPoint;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.stereotype.Component;

/**
 * Puts a region's imported CSV files back together. A web export holds only 4 tracked terms, so a week's data is spread
 * over many files; those with the same anchor term and window share a scale and form one {@link RegionSeries}.
 */
@Component
class CsvSeriesAssembler {

	private final ProviderResponseCache responseCache;

	private final GoogleTrendsCsvParser parser;

	private final JsonMapper jsonMapper;

	CsvSeriesAssembler(ProviderResponseCache responseCache, GoogleTrendsCsvParser parser, JsonMapper jsonMapper) {
		this.responseCache = responseCache;
		this.parser = parser;
		this.jsonMapper = jsonMapper;
	}

	/** One file as a series set. The current week is dropped: it is incomplete, so it would look like a fall. */
	RegionSeries read(CsvPayload file) {
		LocalDate lastComplete = IngestionService.lastCompleteWeekStart();
		Map<String, List<WeeklyPoint>> complete = new LinkedHashMap<>();
		this.parser.parse(file.csv())
			.series()
			.forEach((term, points) -> complete.put(term,
					points.stream().filter(p -> !p.weekStart().isAfter(lastComplete)).toList()));
		List<WeeklyPoint> any = complete.values().iterator().next();
		if (any.isEmpty()) {
			throw new IllegalArgumentException("The file has no complete weeks");
		}
		return new RegionSeries(CsvPayload.PROVIDER, file.anchorTerm(), any.get(0).weekStart(),
				any.get(any.size() - 1).weekStart(), AnchorRescaler.rescale(complete, file.anchorTerm()), Coverage.GAPS);
	}

	/** The files that cover the most recent week, or empty when none are stored. */
	Optional<RegionSeries> newest(String region, Set<String> trackedLowerLabels) {
		List<RegionSeries> files = files(region);
		return files.stream()
			.max(Comparator.comparing(RegionSeries::to))
			.map(newest -> combine(files, newest, trackedLowerLabels, trackedLowerLabels))
			.filter(data -> !data.series().isEmpty());
	}

	/**
	 * The stored files on the same scale and ending in the same week as the given one.
	 * @param requiredLowerLabels the terms that make the set complete
	 */
	RegionSeries matching(String region, RegionSeries file, Set<String> trackedLowerLabels,
			Set<String> requiredLowerLabels) {
		return combine(files(region), file, trackedLowerLabels, requiredLowerLabels);
	}

	private List<RegionSeries> files(String region) {
		return this.responseCache.stored(CsvPayload.PROVIDER, region)
			.stream()
			.map(json -> read(this.jsonMapper.readValue(json, CsvPayload.class)))
			.toList();
	}

	/** Later imports of a term win. Terms no longer tracked are left out. */
	private static RegionSeries combine(List<RegionSeries> files, RegionSeries like, Set<String> trackedLowerLabels,
			Set<String> requiredLowerLabels) {
		Map<String, List<WeeklyPoint>> series = new LinkedHashMap<>();
		for (RegionSeries file : files) {
			if (file.to().equals(like.to()) && file.sameScale(like.provider(), like.anchorTerm(), like.from(), like.to())) {
				file.series().forEach((term, points) -> {
					String label = term.toLowerCase(Locale.ROOT);
					if (trackedLowerLabels.contains(label)) {
						series.put(label, points);
					}
				});
			}
		}
		return new RegionSeries(like.provider(), like.anchorTerm(), like.from(), like.to(), series,
				series.keySet().containsAll(requiredLowerLabels) ? Coverage.COMPLETE : Coverage.GAPS);
	}

}
