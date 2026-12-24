package com.luxuryforecast.trend.ingest;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.provider.ProviderResponseCache;
import com.luxuryforecast.trend.provider.ProviderUnavailableException;
import com.luxuryforecast.trend.provider.TrendsProvider;
import com.luxuryforecast.trend.provider.TrendsQuery;
import com.luxuryforecast.trend.provider.TrendsResult;
import com.luxuryforecast.trend.provider.WeeklyPoint;
import com.luxuryforecast.trend.scoring.TrendScoringService;
import com.luxuryforecast.trend.trends.Trend;
import com.luxuryforecast.trend.trends.TrendDtos.TrendSummary;
import com.luxuryforecast.trend.trends.TrendInterestRepository;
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
 * Secondary sources (RSS, YouTube, Reddit, Wikimedia), article linking and competitor spikes are later steps.
 */
@Service
public class IngestionService {

	private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

	/** Every page view of a region without data asks for a pull, so a failed one must not repeat at once. */
	private static final Duration ON_DEMAND_RETRY_DELAY = Duration.ofHours(1);

	private final TrendsProvider provider;

	private final ProviderResponseCache responseCache;

	private final TrendRepository trends;

	private final TrendInterestRepository interest;

	private final TrendSeriesWriter writer;

	private final TrendScoringService scoring;

	private final AppProperties props;

	private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

	private final Map<String, Instant> onDemandRetryAt = new ConcurrentHashMap<>();

	IngestionService(TrendsProvider provider, ProviderResponseCache responseCache, TrendRepository trends,
			TrendInterestRepository interest, TrendSeriesWriter writer, TrendScoringService scoring,
			AppProperties props) {
		this.provider = provider;
		this.responseCache = responseCache;
		this.trends = trends;
		this.interest = interest;
		this.writer = writer;
		this.scoring = scoring;
		this.props = props;
	}

	/** Weekly run for the preset regions, triggered by {@code POST /internal/ingest}. */
	@Async
	public void runScheduledAsync() {
		int pruned = this.responseCache.pruneExpired();
		log.info("Ingestion started with provider '{}' (pruned {} expired responses)", this.provider.name(), pruned);
		for (String region : this.props.trends().presetRegions()) {
			try {
				ingestRegion(region, false);
			}
			catch (RuntimeException ex) {
				log.error("Ingestion failed for {}", region, ex);
			}
		}
	}

	/**
	 * First request for a non-preset region: pulls its top terms once if the provider can fetch automatically.
	 * After a failure the region is not tried again for an hour.
	 */
	@Async
	public void ingestOnDemandAsync(String region) {
		if (!this.provider.supportsAutomatedFetch()
				|| Instant.now().isBefore(this.onDemandRetryAt.getOrDefault(region, Instant.MIN))
				|| !this.inFlight.add(region)) {
			return;
		}
		try {
			if (!this.interest.existsByRegion(region)) {
				this.onDemandRetryAt.put(region, Instant.now().plus(ON_DEMAND_RETRY_DELAY));
				ingestRegion(region, true);
			}
		}
		catch (RuntimeException ex) {
			log.error("On-demand ingestion failed for {}", region, ex);
		}
		finally {
			this.inFlight.remove(region);
		}
	}

	void ingestRegion(String region, boolean onDemand) {
		if (this.provider.supportsAutomatedFetch()) {
			fetchRegion(region, onDemand);
		}
		this.scoring.scoreRegion(region);
	}

	/**
	 * One failed batch does not lose the others; the terms in it keep their previous series. Fails only when nothing
	 * could be stored.
	 */
	private void fetchRegion(String region, boolean onDemand) {
		List<Trend> active = this.trends.findByStatus(TrendStatus.ACTIVE);
		Map<String, Trend> byLabel = active.stream()
			.collect(Collectors.toMap(t -> t.getLabel().toLowerCase(Locale.ROOT), Function.identity()));
		boolean anchor = this.provider.requiresAnchor();
		String anchorTerm = this.props.trends().anchorTerm();
		int batchSize = this.provider.maxTermsPerRequest() - (anchor ? 1 : 0);

		LocalDate to = lastCompleteWeekStart();
		LocalDate from = to.minusWeeks(this.props.trends().historyWeeks() - 1L);

		List<String> labels = onDemand ? topLabels() : active.stream().map(Trend::getLabel).toList();
		int stored = 0;
		RuntimeException failure = null;
		for (int i = 0; i < labels.size(); i += batchSize) {
			List<String> terms = new ArrayList<>(labels.subList(i, Math.min(i + batchSize, labels.size())));
			if (anchor) {
				terms.add(anchorTerm);
			}
			try {
				TrendsResult result = this.responseCache.fetch(this.provider, new TrendsQuery(terms, region, from, to),
						onDemand);
				if (result.series().isEmpty()) {
					log.warn("No search interest for {} in {}", terms, region);
					continue;
				}
				Map<String, List<WeeklyPoint>> series = anchor ? AnchorRescaler.rescale(result.series(), anchorTerm)
						: result.series();
				this.writer.replace(region, series, byLabel);
				stored += series.size();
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
		if (stored == 0 && failure != null) {
			throw failure;
		}
		log.info("Fetched {} of {} terms for {} ({} to {})", stored, labels.size(), region, from, to);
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

}
