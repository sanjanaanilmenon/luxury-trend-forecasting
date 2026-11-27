package com.luxuryforecast.trend.region;

import java.util.List;

import com.luxuryforecast.trend.region.RegionService.Region;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RegionController {

	private final RegionService regionService;

	RegionController(RegionService regionService) {
		this.regionService = regionService;
	}

	@GetMapping("/api/regions")
	List<Region> regions() {
		return this.regionService.available();
	}

}
