package com.luxuryforecast.trend.report;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReportValidatorTest {

	private final ReportContext context = TestContexts.standard();

	@Test
	void renumbersCitationsInReadingOrder() {
		ReportDraft draft = validate("- Flats lead. [3]\n- Coats sell. [1][3]");
		assertThat(draft.content()).isEqualTo("- Flats lead. [1]\n- Coats sell. [2][1]\n");
		assertThat(draft.citations()).containsExactly(
				new Citation(1, 103L, "Flat shoes take over", "https://news.example/flats"),
				new Citation(2, 101L, "Logo-free tailoring returns", "https://news.example/tailoring"));
	}

	@Test
	void expandsRangesAndMixedMarkers() {
		assertThat(validate("Coats and flats sell. [1-3]").content()).contains("[1][2][3]");
		assertThat(validate("Coats sell. [1, data]").content()).isEqualTo("Coats sell. [1] (Google Trends)\n");
		assertThat(validate("Coats sell. [1-9999]").citations()).hasSize(3);
	}

	@Test
	void joinsWrappedLinesAndDropsEmptySections() {
		ReportDraft draft = validate("# Summary\nCoats sell\nwell. [1]\n\n## Outlook\n### Next\n\n## Empty");
		assertThat(draft.content()).isEqualTo("## Summary\n\nCoats sell well. [1]\n");
	}

	@Test
	void acceptsRoundedFiguresAndSmallCounts() {
		assertThat(validate("Quiet luxury scored 71 in 2026, among the top 3. [1]").content()).contains("71");
		assertThat(ReportValidator.validate("Quiet luxury rose 5%. [1]", this.context)).isEmpty();
	}

	private ReportDraft validate(String text) {
		return ReportValidator.validate(text, this.context).orElseThrow();
	}

}
