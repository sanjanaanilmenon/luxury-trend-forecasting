package com.luxuryforecast.trend.report;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.luxuryforecast.trend.report.ReportContext.SourceDoc;
import com.luxuryforecast.trend.report.ReportContext.TrendFacts;

/** Fixed report data shared by the unit tests and the evaluation set (the scores and articles are invented). */
final class TestContexts {

	private TestContexts() {
	}

	static ReportContext standard() {
		LocalDate published = LocalDate.of(2026, 12, 10);
		return new ReportContext("US", LocalDate.of(2026, 12, 29), List.of(
				new TrendFacts("quiet luxury", "aesthetic", 71.2, components(62.1, 50.0, 0.242, 6),
						List.of(50.0, 52.0, 55.0, 58.0, 60.0, 61.0, 63.0, 64.0), List.of(1, 2)),
				new TrendFacts("ballet flats", "product", 48.9, components(44.0, 41.5, 0.06, 2),
						List.of(41.0, 42.0, 41.0, 42.0, 43.0, 43.0, 45.0, 45.0), List.of(3)),
				new TrendFacts("coquette", "aesthetic", 12.4, components(18.0, 30.0, -0.4, 0),
						List.of(33.0, 30.0, 28.0, 25.0, 21.0, 19.0, 17.0, 15.0), List.of())),
				List.of(new SourceDoc(1, 101L, "Logo-free tailoring returns", "https://news.example/tailoring",
						"Example Style", published,
						"Buyers at 14 department stores report stronger orders for unbranded wool coats."),
						new SourceDoc(2, 102L, "The case for understatement", "https://news.example/understatement",
								"Example Business", published,
								"Shoppers say that they now prefer fabric quality to visible logos."),
						new SourceDoc(3, 103L, "Flat shoes take over", "https://news.example/flats", "Example Style",
								published, "Ballet flats made up 35% of new shoe arrivals this season.")));
	}

	static ReportProperties props(Duration timeBudget, int maxTokens) {
		return new ReportProperties(new ReportProperties.RateLimit(2, Duration.ofHours(1)), timeBudget, maxTokens, 1000,
				10, 3, 15, 900, Duration.ofHours(1));
	}

	private static Map<String, Double> components(double level, double baseline, double growth, double weeks) {
		return Map.of("level", level, "baseline", baseline, "growth", growth, "durationWeeks", weeks);
	}

}
