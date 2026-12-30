package com.luxuryforecast.trend.ingest;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.ingest.RegionSeries.Coverage;
import com.luxuryforecast.trend.ingest.RegionSeriesStore.Outcome;
import com.luxuryforecast.trend.provider.ProviderResponseCache;
import com.luxuryforecast.trend.provider.ProviderUnavailableException;
import com.luxuryforecast.trend.provider.TrendsProvider;
import com.luxuryforecast.trend.provider.TrendsProviders;
import com.luxuryforecast.trend.provider.TrendsQuery;
import com.luxuryforecast.trend.provider.TrendsResult;
import com.luxuryforecast.trend.provider.WeeklyPoint;
import com.luxuryforecast.trend.scoring.TrendScoringService;
import com.luxuryforecast.trend.trends.Trend;
import com.luxuryforecast.trend.trends.TrendDtos.TrendSummary;
import com.luxuryforecast.trend.trends.TrendRepository;
import com.luxuryforecast.trend.trends.TrendStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Pipeline steps 2-4 and 8 (requirements section 8.2): fetch weekly interest per region in batches, rescale with the
 * anchor term when the provider needs it, replace the stored series and rescore.
 * <p>
 * When the primary provider cannot serve a whole region, the fallback is tried for the whole region, because terms
 * from two providers are not on one scale. A CSV fallback cannot fetch: it reuses the newest imported files, and only
 * when they are newer than what is stored. If nothing better is found the stored data stays as it is.
 * <p>
 * A CSV primary cannot fetch either. An automated fallback then pulls new on-demand regions, and preset regions whose
 * weekly import was missed.
 * <p>
 * Steps 5-7 (secondary sources, article linking, competitor spikes) run separately, from {@code content}, {@code ai}
 * and {@code competitor}.
 */
@Service
public class IngestionService {

	private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

	private final TrendsProviders providers;

	private final ProviderResponseCache responseCache;

	private final TrendRepository trends;

	private final RegionSeriesStore store;

	private final CsvSeriesAssembler csvFiles;

	private final TrendScoringService scoring;

	private final DataPruner pruner;

	private final AppProperties props;

	private final AtomicBoolean scheduledRun = new AtomicBoolean();

	private final Set<String> scheduledRegions = ConcurrentHashMap.newKeySet();

	IngestionService(TrendsProviders providers, ProviderResponseCache responseCache, TrendRepository trends,
			RegionSeriesStore store, CsvSeriesAssembler csvFiles, TrendScoringService scoring, DataPruner pruner,
			AppProperties props) {
		this.providers = providers;
		this.responseCache = responseCache;
		this.trends = trends;
		this.store = store;
		this.csvFiles = csvFiles;
		this.scoring = scoring;
		this.pruner = pruner;
		this.props = props;
	}

	/** Weekly run for the preset regions, triggered by {@code POST /internal/ingest}. */
	@Async
	public void runScheduledAsync() {
		// A repeated trigger must not spend the quota twice.
		if (!this.scheduledRun.compareAndSet(false, true)) {
			log.info("Ingestion is already running");
			return;
		}
		try {
			this.scheduledRegions.addAll(this.props.trends().presetRegions());
			log.info("Ingestion started with provider '{}'", this.providers.primary().name());
			prune();
			for (String region : this.props.trends().presetRegions()) {
				try {
					ingestRegion(region, false);
				}
				catch (RuntimeException ex) {
					log.error("Ingestion failed for {}", region, ex);
				}
				this.scheduledRegions.remove(region);
			}
		}
		finally {
			this.scheduledRegions.clear();
			this.scheduledRun.set(false);
		}
	}

	private void prune() {
		try {
			this.pruner.prune();
		}
		catch (RuntimeException ex) {
			log.error("Pruning failed", ex);
		}
	}

	/** True while the weekly run still has to fetch this region. */
	public boolean isScheduled(String region) {
		return this.scheduledRegions.contains(region);
	}

	/** Whether a non-preset region could be fetched now. A pull that would run out of quota halfway is not started. */
	public OnDemandCapacity onDemandCapacity() {
		List<TrendsProvider> automated = automatedProviders();
		if (automated.isEmpty()) {
			return OnDemandCapacity.NOT_SUPPORTED;
		}
		int terms = topLabels().size();
		boolean room = automated.stream()
			.anyMatch(p -> this.responseCache.hasRoom(p, Math.ceilDiv(terms, batchSize(p)), true));
		return room ? OnDemandCapacity.AVAILABLE : OnDemandCapacity.QUOTA_USED_UP;
	}

	private List<TrendsProvider> automatedProviders() {
		return Stream.concat(Stream.of(this.providers.primary()), this.providers.fallback().stream())
			.filter(TrendsProvider::supportsAutomatedFetch)
			.toList();
	}

	/**
	 * Whether a pull is useful. Always with an automated primary; with a CSV primary only when the imports do not cover
	 * the region, so that the fallback does not spend its quota on, or replace, data that is kept up to date by hand.
	 */
	public boolean isFetchDue(String region) {
		if (this.providers.primary().supportsAutomatedFetch() || this.store.incomplete(region)) {
			return true;
		}
		// The weekly run comes before that week's import, so being one week behind is normal.
		LocalDate expected = lastCompleteWeekStart().minusWeeks(1);
		return this.store.lastWeek(region).map(last -> last.isBefore(expected)).orElse(true);
	}

	/**
	 * Fetches, stores and scores one region.
	 * @param onDemand true for a user-triggered pull: only the top terms, and a lower quota limit
	 * @return false when no provider had data that could be stored
	 * @throws RuntimeException the provider's failure, when nothing was stored because of it
	 */
	public boolean ingestRegion(String region, boolean onDemand) {
		// Without automated fetching the data arrives by import, so there is only something to rescore.
		List<TrendsProvider> automated = automatedProviders();
		if (!automated.isEmpty() && isFetchDue(region) && !fetchRegion(automated.get(0), region, onDemand)) {
			return false;
		}
		this.scoring.scoreRegion(region);
		return true;
	}

	private boolean fetchRegion(TrendsProvider provider, String region, boolean onDemand) {
		List<Trend> active = this.trends.findByStatus(TrendStatus.ACTIVE);
		Map<String, Trend> byLabel = active.stream()
			.collect(Collectors.toMap(t -> t.getLabel().toLowerCase(Locale.ROOT), Function.identity()));
		List<String> labels = onDemand ? topLabels() : active.stream().map(Trend::getLabel).toList();

		Fetched fetched = fetch(provider, region, labels, onDemand);
		if (fetched.failure() != null && provider == this.providers.primary()) {
			Optional<RegionSeries> fallback = fallbackSeries(region, labels, byLabel.keySet(), onDemand)
				.filter(f -> f.complete() || f.series().size() > fetched.data().series().size());
			if (fallback.isPresent() && publish(region, fallback.get(), byLabel)) {
				return true;
			}
		}
		// After a failed batch the terms in it keep their previous series.
		if (publish(region, fetched.data(), byLabel)) {
			return true;
		}
		if (fetched.failure() != null) {
			throw fetched.failure();
		}
		return false;
	}

	private boolean publish(String region, RegionSeries data, Map<String, Trend> byLabel) {
		Outcome outcome = this.store.publish(region, data, byLabel);
		if (outcome.stored()) {
			log.info("Stored {} terms for {} from '{}' ({} to {})", data.series().size(), region, data.provider(),
					data.from(), data.to());
		}
		else {
			log.warn("Did not store '{}' data for {}: {}", data.provider(), region, outcome.reason());
		}
		return outcome.stored();
	}

	private Optional<RegionSeries> fallbackSeries(String region, List<String> labels, Set<String> tracked,
			boolean onDemand) {
		TrendsProvider fallback = this.providers.fallback().orElse(null);
		if (fallback == null) {
			return Optional.empty();
		}
		log.info("Trying the fallback provider '{}' for {}", fallback.name(), region);
		if (fallback.supportsAutomatedFetch()) {
			return Optional.of(fetch(fallback, region, labels, onDemand).data());
		}
		// Files from the week that is already stored add nothing, and older ones would be a step back.
		return this.csvFiles.newest(region, tracked)
			.filter(files -> this.store.lastWeek(region).map(files.to()::isAfter).orElse(true));
	}

	/** Fetches the terms in batches. One failed batch does not lose the others. */
	private Fetched fetch(TrendsProvider provider, String region, List<String> labels, boolean onDemand) {
		String anchorTerm = provider.requiresAnchor() ? this.props.trends().anchorTerm() : null;
		int batchSize = batchSize(provider);
		LocalDate to = lastCompleteWeekStart();
		LocalDate from = to.minusWeeks(this.props.trends().historyWeeks() - 1L);

		Map<String, List<WeeklyPoint>> series = new LinkedHashMap<>();
		RuntimeException failure = null;
		boolean gaps = false;
		for (int i = 0; i < labels.size(); i += batchSize) {
			List<String> terms = new ArrayList<>(labels.subList(i, Math.min(i + batchSize, labels.size())));
			if (anchorTerm != null) {
				terms.add(anchorTerm);
			}
			try {
				TrendsResult result = this.responseCache.fetch(provider, new TrendsQuery(terms, region, from, to),
						onDemand);
				if (result.series().isEmpty()) {
					log.warn("No search interest for {} in {}", terms, region);
					gaps = true;
					continue;
				}
				series.putAll((anchorTerm != null) ? AnchorRescaler.rescale(result.series(), anchorTerm)
						: result.series());
			}
			catch (ProviderUnavailableException ex) {
				log.warn("Stopped fetching {}: {}", region, ex.getMessage());
				failure = ex;
				break;
			}
			catch (RuntimeException ex) {
				log.warn("Could not fetch {} for {}", terms, region, ex);
				failure = ex;
			}
		}
		log.info("Fetched {} of {} terms for {} from '{}'", series.size(), labels.size(), region, provider.name());
		Coverage coverage = (failure != null) ? Coverage.FAILED : gaps ? Coverage.GAPS : Coverage.COMPLETE;
		return new Fetched(new RegionSeries(provider.name(), anchorTerm, from, to, series, coverage), failure);
	}

	private static int batchSize(TrendsProvider provider) {
		return provider.maxTermsPerRequest() - (provider.requiresAnchor() ? 1 : 0);
	}

	private List<String> topLabels() {
		return this.trends
			.findTopTrends(this.props.trends().defaultRegion(), null,
					PageRequest.of(0, this.props.trends().onDemandTermLimit()))
			.map(TrendSummary::label)
			.getContent();
	}

	/** Google Trends weeks start on Sunday; the current week is incomplete, so stop at the previous one. */
	static LocalDate lastCompleteWeekStart() {
		return LocalDate.now(ZoneOffset.UTC).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).minusWeeks(1);
	}

	public enum OnDemandCapacity {

		AVAILABLE, QUOTA_USED_UP, NOT_SUPPORTED

	}

	/** @param failure the last failure, or null when every batch was answered */
	private record Fetched(RegionSeries data, RuntimeException failure) {
	}

}
