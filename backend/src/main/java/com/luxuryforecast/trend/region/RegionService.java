package com.luxuryforecast.trend.region;

import java.text.Collator;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.luxuryforecast.trend.common.CurrentUser;
import com.luxuryforecast.trend.common.Regions;
import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.ingest.IngestionService;
import com.luxuryforecast.trend.region.RegionDataLookup.RegionData;
import com.luxuryforecast.trend.region.RegionStatus.State;
import com.luxuryforecast.trend.trends.TrendInterestRepository;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class RegionService {

	private static final Set<String> COUNTRY_CODES = Set.of(Locale.getISOCountries());

	private static final List<Country> COUNTRIES = COUNTRY_CODES.stream()
		.map(code -> new Country(code, Regions.countryName(code)))
		.sorted(Comparator.comparing(Country::name, Collator.getInstance(Locale.ENGLISH)))
		.toList();

	private final AppProperties props;

	private final TrendInterestRepository interest;

	private final IngestionService ingestion;

	private final OnDemandRegions onDemand;

	private final RegionDataLookup data;

	RegionService(AppProperties props, TrendInterestRepository interest, IngestionService ingestion,
			OnDemandRegions onDemand, RegionDataLookup data) {
		this.props = props;
		this.interest = interest;
		this.ingestion = ingestion;
		this.onDemand = onDemand;
		this.data = data;
	}

	/**
	 * Normalizes the requested region (default when blank). A non-preset region without data starts an on-demand
	 * pull in the background; the caller sees an empty result until it finishes. The pull counts against the signed-in
	 * user, if any.
	 */
	public String resolve(String region) {
		return resolve(region, signedInUser());
	}

	/** @param userId the user a new region is counted against; null when there is none */
	public String resolve(String region, Long userId) {
		return select(region, userId).code();
	}

	/** Like {@link #resolve(String, Long)}, and also tells whether the region can be shown. */
	public Selection select(String region, Long userId) {
		String code = StringUtils.hasText(region) ? Regions.normalize(region) : this.props.trends().defaultRegion();
		// An unknown country would only waste quota.
		if (!COUNTRY_CODES.contains(code.substring(0, 2))) {
			throw new IllegalArgumentException("Unknown country in region code: " + code);
		}
		return new Selection(code, isPreset(code) ? presetStatus(code) : this.onDemand.select(code, userId));
	}

	private RegionStatus presetStatus(String code) {
		Optional<RegionData> held = this.data.find(code);
		if (held.isPresent()) {
			if (held.get().incomplete() && !this.ingestion.isScheduled(code)) {
				this.onDemand.retryPreset(code, held.get());
			}
			return new RegionStatus(State.READY, OnDemandRegions.incompleteMessage(code, held.get()), null);
		}
		if (this.ingestion.isScheduled(code)) {
			return new RegionStatus(State.FETCHING, null, null);
		}
		return new RegionStatus(State.UNAVAILABLE,
				"There is no data for " + Regions.displayName(code) + " yet. It is added by the weekly update.", null);
	}

	private boolean isPreset(String code) {
		return this.props.trends().presetRegions().contains(code);
	}

	private static Long signedInUser() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) ? CurrentUser.id(jwt) : null;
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

	/** Every country that can be selected, sorted by name. */
	public List<Country> countries() {
		return COUNTRIES;
	}

	/** @param preset pulled on the weekly schedule; other regions are pulled on demand */
	public record Region(String code, String name, boolean preset, boolean hasData) {
	}

	public record Country(String code, String name) {
	}

	public record Selection(String code, RegionStatus status) {
	}

}
