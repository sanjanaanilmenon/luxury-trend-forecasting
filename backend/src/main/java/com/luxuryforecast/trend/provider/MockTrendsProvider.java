package com.luxuryforecast.trend.provider;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Deterministic fixture data for building scoring and the dashboard before a real provider is available. Behaves
 * like a web-based provider: values are scaled 0-100 within each request, so an anchor term is needed.
 */
@Component
@ConditionalOnProperty(name = "app.trends.provider", havingValue = "mock")
class MockTrendsProvider implements TrendsProvider {

	private final JsonMapper jsonMapper;

	MockTrendsProvider(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	public String name() {
		return "mock";
	}

	@Override
	public boolean requiresAnchor() {
		return true;
	}

	@Override
	public int maxTermsPerRequest() {
		return 5;
	}

	@Override
	public String fetchRaw(TrendsQuery query) {
		Map<String, List<WeeklyPoint>> raw = new LinkedHashMap<>();
		for (String term : query.terms()) {
			raw.put(term, generate(term, query));
		}
		double max = raw.values().stream().flatMap(List::stream).mapToDouble(WeeklyPoint::value).max().orElse(1);
		Map<String, List<WeeklyPoint>> scaled = new LinkedHashMap<>();
		raw.forEach((term, points) -> scaled.put(term, points.stream()
			.map(p -> new WeeklyPoint(p.weekStart(), Math.round(p.value() / max * 100.0)))
			.toList()));
		return this.jsonMapper.writeValueAsString(new Payload(query, scaled));
	}

	@Override
	public TrendsResult parse(String rawPayload) {
		return new TrendsResult(this.jsonMapper.readValue(rawPayload, Payload.class).series());
	}

	/** A baseline plus a per-term slope and noise; about a third of the terms get a sustained recent rise. */
	private static List<WeeklyPoint> generate(String term, TrendsQuery query) {
		Random random = new Random((term + query.region()).hashCode());
		double base = 20 + random.nextDouble() * 40;
		double slope = -0.2 + random.nextDouble() * 0.4;
		boolean rising = Math.floorMod(term.hashCode(), 3) == 0;
		List<WeeklyPoint> points = new ArrayList<>();
		int week = 0;
		for (LocalDate d = query.from(); !d.isAfter(query.to()); d = d.plusWeeks(1), week++) {
			double value = base + slope * week + random.nextGaussian() * 3;
			points.add(new WeeklyPoint(d, Math.max(0, value)));
		}
		if (rising) {
			for (int i = Math.max(0, points.size() - 8); i < points.size(); i++) {
				WeeklyPoint p = points.get(i);
				int weeksIntoRise = i - (points.size() - 8);
				points.set(i, new WeeklyPoint(p.weekStart(), p.value() * (1 + 0.15 * weeksIntoRise)));
			}
		}
		return points;
	}

	record Payload(TrendsQuery query, Map<String, List<WeeklyPoint>> series) {
	}

}
