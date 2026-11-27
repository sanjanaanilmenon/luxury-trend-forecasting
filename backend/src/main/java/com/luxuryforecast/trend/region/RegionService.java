package com.luxuryforecast.trend.region;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.common.Regions;
import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.ingest.IngestionService;
import com.luxuryforecast.trend.trends.TrendInterestRepository;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class RegionService {

	private final AppProperties props;

	private final TrendInterestRepository interest;

	private final IngestionService ingestion;

	RegionService(AppProperties props, TrendInterestRepository interest, IngestionService ingestion) {
		this.props = props;
		this.interest = interest;
		this.ingestion = ingestion;
	}

	/**
	 * Normalizes the requested region (default when blank). A non-preset region without data starts an on-demand
	 * pull in the background; the caller sees an empty result until it finishes.
	 */
	public String resolve(String region) {
		String code = StringUtils.hasText(region) ? Regions.normalize(region) : this.props.trends().defaultRegion();
		if (!this.props.trends().presetRegions().contains(code) && !this.interest.existsByRegion(code)) {
			this.ingestion.ingestOnDemandAsync(code);
		}
		return code;
	}

	@Cacheable("regions")
	public List<Region> available() {
		List<String> withData = this.interest.findDistinctRegions();
		Map<String, Region> regions = new LinkedHashMap<>();
		for (String code : this.props.trends().presetRegions()) {
			regions.put(code, new Region(code, Regions.displayName(code), true, withData.contains(code)));
		}
		for (String code : withData) {
			regions.putIfAbsent(code, new Region(code, Regions.displayName(code), false, true));
		}
		return List.copyOf(regions.values());
	}

	/** @param preset pulled on the weekly schedule; other regions are pulled on demand */
	public record Region(String code, String name, boolean preset, boolean hasData) {
	}

}
