package com.luxuryforecast.trend.competitor;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.common.NotFoundException;
import com.luxuryforecast.trend.common.PageResponse;
import com.luxuryforecast.trend.competitor.CompetitorDtos.ActivityPoint;
import com.luxuryforecast.trend.competitor.CompetitorDtos.CompetitorActivityResponse;
import com.luxuryforecast.trend.competitor.CompetitorDtos.CompetitorResponse;
import com.luxuryforecast.trend.competitor.CompetitorDtos.CreateCompetitorRequest;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Competitors are per user. Their mention counts come from the secondary sources and are kept up to date by
 * {@link CompetitorActivityUpdater}; brand search interest is not used (an open question in requirements section 18).
 */
@Service
@Transactional(readOnly = true)
public class CompetitorService {

	static final int MAX_COMPARE = 5;

	private final CompetitorRepository competitors;

	private final CompetitorActivityRepository activity;

	private final BrandAttentionService attention;

	private final ApplicationEventPublisher events;

	CompetitorService(CompetitorRepository competitors, CompetitorActivityRepository activity,
			BrandAttentionService attention, ApplicationEventPublisher events) {
		this.competitors = competitors;
		this.activity = activity;
		this.attention = attention;
		this.events = events;
	}

	public PageResponse<CompetitorResponse> list(long userId, int page, int size) {
		return PageResponse.of(this.competitors.findByUserIdOrderByBrandName(userId, PageRequest.of(page, size))
			.map(CompetitorResponse::of));
	}

	@Transactional
	public CompetitorResponse add(long userId, CreateCompetitorRequest request) {
		String name = request.brandName().trim();
		if (this.competitors.existsByUserIdAndBrandNameIgnoreCase(userId, name)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Already tracking " + name);
		}
		List<String> aliases = (request.aliases() == null) ? List.of()
				: request.aliases().stream().map(String::trim).toList();
		Competitor added = this.competitors.save(new Competitor(userId, name, aliases));
		this.events.publishEvent(new CompetitorAddedEvent(added.getId()));
		return CompetitorResponse.of(added);
	}

	@Transactional
	public void remove(long userId, long id) {
		this.competitors.delete(owned(userId, id));
	}

	public CompetitorActivityResponse activity(long userId, long id, int days) {
		return toActivity(owned(userId, id), days);
	}

	public List<CompetitorActivityResponse> compare(long userId, List<Long> ids, int days) {
		if (ids.isEmpty() || ids.size() > MAX_COMPARE) {
			throw new IllegalArgumentException("Compare between 1 and " + MAX_COMPARE + " competitors");
		}
		List<Competitor> found = this.competitors.findByIdInAndUserId(ids, userId);
		if (found.size() != ids.stream().distinct().count()) {
			throw new NotFoundException("Competitor", ids);
		}
		return found.stream().map(c -> toActivity(c, days)).toList();
	}

	private Competitor owned(long userId, long id) {
		return this.competitors.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Competitor", id));
	}

	private CompetitorActivityResponse toActivity(Competitor competitor, int days) {
		LocalDate from = LocalDate.now(ZoneOffset.UTC).minusDays(days);
		Map<LocalDate, Long> pageViews = this.attention.views(competitor.getBrandName(), from);
		List<ActivityPoint> points = this.activity
			.findByCompetitorIdAndDateGreaterThanEqualOrderByDateAsc(competitor.getId(), from)
			.stream()
			.map(a -> new ActivityPoint(a.getDate(), a.getMentionCount(), a.getZScore(),
					a.getZScore() != null && a.getZScore() >= SpikeDetector.SPIKE_THRESHOLD,
					pageViews.get(a.getDate())))
			.toList();
		return new CompetitorActivityResponse(competitor.getId(), competitor.getBrandName(), points);
	}

}
