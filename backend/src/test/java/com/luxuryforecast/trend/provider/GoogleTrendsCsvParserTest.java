package com.luxuryforecast.trend.provider;

import java.time.LocalDate;

import com.luxuryforecast.trend.provider.GoogleTrendsCsvParser.CsvFormatException;
import com.luxuryforecast.trend.provider.GoogleTrendsCsvParser.ParsedCsv;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class GoogleTrendsCsvParserTest {

	private final GoogleTrendsCsvParser parser = new GoogleTrendsCsvParser();

	@Test
	void parsesHeaderBlockRegionSuffixAndBelowOne() {
		String csv = """
				﻿Category: All categories

				Week,quiet luxury: (United States),"coquette, style: (United States)",fashion: (United States)
				2025-01-05,40,<1,80
				2025-01-12,42,3,78
				""";

		ParsedCsv parsed = this.parser.parse(csv);

		assertThat(parsed.terms()).containsExactly("quiet luxury", "coquette, style", "fashion");
		assertThat(parsed.regionName()).isEqualTo("United States");
		assertThat(parsed.series().get("coquette, style")).extracting(WeeklyPoint::value).containsExactly(0.5, 3.0);
		assertThat(parsed.series().get("fashion").get(0).weekStart()).isEqualTo(LocalDate.of(2025, 1, 5));
	}

	@Test
	void rejectsNonWeeklyRows() {
		String csv = """
				Week,linen
				2025-01-05,40
				2025-01-06,41
				""";
		assertThatExceptionOfType(CsvFormatException.class).isThrownBy(() -> this.parser.parse(csv))
			.withMessageContaining("one week apart");
	}

	@Test
	void rejectsFileWithoutHeader() {
		assertThatExceptionOfType(CsvFormatException.class).isThrownBy(() -> this.parser.parse("a,b\n1,2"));
	}

}
