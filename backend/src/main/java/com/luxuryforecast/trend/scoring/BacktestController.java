package com.luxuryforecast.trend.scoring;

import com.luxuryforecast.trend.common.Regions;
import com.luxuryforecast.trend.scoring.BacktestService.BacktestResult;
import com.luxuryforecast.trend.scoring.BacktestService.Parameters;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only accuracy check on the stored series; it starts no pull. */
@RestController
class BacktestController {

	private final BacktestService backtest;

	BacktestController(BacktestService backtest) {
		this.backtest = backtest;
	}

	@GetMapping("/api/admin/backtest")
	BacktestResult backtest(@RequestParam(defaultValue = "${app.trends.default-region}") String region,
			@RequestParam(defaultValue = "8") @Min(1) @Max(52) int horizonWeeks,
			@RequestParam(defaultValue = "0.15") @DecimalMin("0") @DecimalMax("10") double minGrowth,
			@RequestParam(defaultValue = "2") @Min(0) @Max(TrendScorer.MAX_DURATION_WEEKS) int minDurationWeeks,
			@RequestParam(defaultValue = "0.1") @DecimalMin("0") @DecimalMax("10") double minRise) {
		return this.backtest.run(Regions.normalize(region),
				new Parameters(horizonWeeks, minGrowth, minDurationWeeks, minRise));
	}

}
