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

	@Test
	void removesBracketedDatesInsteadOfFailing() {
		ReportDraft draft = validate("Coats sell well. [2026-12-30][1]\n\nFlats lead. [1-2-3][3]");
		assertThat(draft.content()).isEqualTo("Coats sell well. [1]\n\nFlats lead. [2]\n");
	}

	@Test
	void unsupportedFiguresInHeadingsAreRemoved() {
		assertThat(validate("### Linen: searches up 400%\nCoats sell. [1]").content())
			.isEqualTo("### Linen\n\nCoats sell. [1]\n");
		assertThat(validate("### Searches up 400%\nCoats sell. [1]").content()).isEqualTo("Coats sell. [1]\n");
	}

	@Test
	void keepsHeadingsWithSupportedFiguresAndYears() {
		assertThat(validate("### Flats: 35% of arrivals [3]\nFlats lead. [3]").content())
			.startsWith("### Flats: 35% of arrivals\n");
		assertThat(validate("## Outlook for 2027\nCoats sell. [1]").content()).startsWith("## Outlook for 2027\n");
	}

	private ReportDraft validate(String text) {
		return ReportValidator.validate(text, this.context).orElseThrow();
	}

}
