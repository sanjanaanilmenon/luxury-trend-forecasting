package com.luxuryforecast.trend.competitor;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class CompetitorDtos {

	private CompetitorDtos() {
	}

	public record CreateCompetitorRequest(@NotBlank @Size(max = 200) String brandName,
			@Size(max = 10) List<@NotBlank @Size(max = 200) String> aliases) {
	}

	public record CompetitorResponse(Long id, String brandName, List<String> aliases) {

		static CompetitorResponse of(Competitor c) {
			return new CompetitorResponse(c.getId(), c.getBrandName(), List.copyOf(c.getAliases()));
		}

	}

	public record ActivityPoint(LocalDate date, int mentionCount, Double zScore, boolean spike) {
	}

	public record CompetitorActivityResponse(Long id, String brandName, List<ActivityPoint> activity) {
	}

}
