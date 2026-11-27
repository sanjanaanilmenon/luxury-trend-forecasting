package com.luxuryforecast.trend.competitor;

import java.util.List;

import com.luxuryforecast.trend.common.CurrentUser;
import com.luxuryforecast.trend.common.PageResponse;
import com.luxuryforecast.trend.competitor.CompetitorDtos.CompetitorActivityResponse;
import com.luxuryforecast.trend.competitor.CompetitorDtos.CompetitorResponse;
import com.luxuryforecast.trend.competitor.CompetitorDtos.CreateCompetitorRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/competitors")
@Validated
class CompetitorController {

	private final CompetitorService service;

	CompetitorController(CompetitorService service) {
		this.service = service;
	}

	@GetMapping
	PageResponse<CompetitorResponse> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.list(CurrentUser.id(jwt), page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	CompetitorResponse add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateCompetitorRequest request) {
		return this.service.add(CurrentUser.id(jwt), request);
	}

	@DeleteMapping("/{id:\\d+}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		this.service.remove(CurrentUser.id(jwt), id);
	}

	@GetMapping("/{id:\\d+}/activity")
	CompetitorActivityResponse activity(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@RequestParam(defaultValue = "90") @Min(1) @Max(365) int days) {
		return this.service.activity(CurrentUser.id(jwt), id, days);
	}

	@GetMapping("/compare")
	List<CompetitorActivityResponse> compare(@AuthenticationPrincipal Jwt jwt, @RequestParam List<Long> ids,
			@RequestParam(defaultValue = "90") @Min(1) @Max(365) int days) {
		return this.service.compare(CurrentUser.id(jwt), ids, days);
	}

}
