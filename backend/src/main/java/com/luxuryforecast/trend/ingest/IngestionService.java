package com.luxuryforecast.trend.ingest;

import java.time.DayOfWeek;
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
import com.luxuryforecast.trend.provider.TrendsProvider;
import com.luxuryforecast.trend.provider.TrendsQuery;
import com.luxuryforecast.trend.provider.TrendsResult;
import com.luxuryforecast.trend.provider.WeeklyPoint;
import com.luxuryforecast.trend.scoring.TrendScoringService;
import com.luxuryforecast.trend.trends.Trend;
import com.luxuryforecast.trend.trends.TrendInterestRepository;
import com.luxuryforecast.trend.trends.TrendRepository;
import com.luxuryforecast.trend.trends.TrendStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

	private final TrendsProvider provider;

	private final ProviderResponseCache responseCache;

	private final TrendRepository trends;

	private final TrendInterestRepository interest;

	private final TrendSeriesWriter writer;

	private final TrendScoringService scoring;

	private final AppProperties props;

	private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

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
				ingestRegion(region);
			}
			catch (RuntimeException ex) {
				log.error("Ingestion failed for {}", region, ex);
			}
		}
	}

	/**
	 * First request for a non-preset region: pulls it once if the provider can fetch automatically. The result is
	 * cached in the database until the next weekly refresh.
	 */
	// TODO cap the number of on-demand regions per month (requirements section 9.1, request budget)
	@Async
	public void ingestOnDemandAsync(String region) {
		if (!this.provider.supportsAutomatedFetch() || !this.inFlight.add(region)) {
			return;
		}
		try {
			if (!this.interest.existsByRegion(region)) {
				ingestRegion(region);
			}
		}
		finally {
			this.inFlight.remove(region);
		}
	}

	void ingestRegion(String region) {
		if (this.provider.supportsAutomatedFetch()) {
			fetchRegion(region);
		}
		this.scoring.scoreRegion(region);
	}

	private void fetchRegion(String region) {
		List<Trend> active = this.trends.findByStatus(TrendStatus.ACTIVE);
		Map<String, Trend> byLabel = active.stream()
			.collect(Collectors.toMap(t -> t.getLabel().toLowerCase(Locale.ROOT), Function.identity()));
		boolean anchor = this.provider.requiresAnchor();
		String anchorTerm = this.props.trends().anchorTerm();
		int batchSize = this.provider.maxTermsPerRequest() - (anchor ? 1 : 0);

		LocalDate to = lastCompleteWeekStart();
		LocalDate from = to.minusWeeks(this.props.trends().historyWeeks() - 1L);

		List<String> labels = active.stream().map(Trend::getLabel).toList();
		for (int i = 0; i < labels.size(); i += batchSize) {
			List<String> terms = new ArrayList<>(labels.subList(i, Math.min(i + batchSize, labels.size())));
			if (anchor) {
				terms.add(anchorTerm);
			}
			TrendsResult result = this.responseCache.fetch(this.provider, new TrendsQuery(terms, region, from, to));
			Map<String, List<WeeklyPoint>> series = anchor ? AnchorRescaler.rescale(result.series(), anchorTerm)
					: result.series();
			this.writer.replace(region, series, byLabel);
		}
		log.info("Fetched {} terms for {} ({} to {})", labels.size(), region, from, to);
	}

	/** Google Trends weeks start on Sunday; the current week is incomplete, so stop at the previous one. */
	static LocalDate lastCompleteWeekStart() {
		return LocalDate.now(ZoneOffset.UTC).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).minusWeeks(1);
	}

}
