package com.luxuryforecast.trend.trends;

import com.luxuryforecast.trend.common.CurrentUser;
import com.luxuryforecast.trend.region.RegionService;
import com.luxuryforecast.trend.region.RegionService.Selection;
import com.luxuryforecast.trend.trends.TrendDtos.TrendDetail;
import com.luxuryforecast.trend.trends.TrendDtos.TrendHistory;
import com.luxuryforecast.trend.trends.TrendDtos.TrendsResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Trend endpoints take {@code region} (ISO 3166-2); when omitted the default region is used. */
@RestController
@RequestMapping("/api/trends")
class TrendController {

	private final TrendService trendService;

	private final RegionService regionService;

	TrendController(TrendService trendService, RegionService regionService) {
		this.trendService = trendService;
		this.regionService = regionService;
	}

	@GetMapping
	TrendsResponse topTrends(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String region,
			@RequestParam(required = false) TrendCategory category,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		Selection selected = this.regionService.select(region, CurrentUser.id(jwt));
		return this.trendService.topTrends(selected.code(), category, page, size).withStatus(selected.status());
	}

	@GetMapping("/{id}")
	TrendDetail detail(@PathVariable long id, @RequestParam(required = false) String region) {
		return this.trendService.detail(id, this.regionService.resolve(region));
	}

	@GetMapping("/{id}/history")
	TrendHistory history(@PathVariable long id, @RequestParam(required = false) String region,
			@RequestParam(defaultValue = "52") @Min(1) @Max(260) int weeks) {
		return this.trendService.history(id, this.regionService.resolve(region), weeks);
	}

}
