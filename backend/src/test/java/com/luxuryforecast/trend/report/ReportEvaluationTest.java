package com.luxuryforecast.trend.report;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the evaluation set: example model outputs with the citations and statements that may survive. */
class ReportEvaluationTest {

	private static final Pattern MARKER = Pattern.compile("\\[(\\d+)\\]");

	static Stream<EvalCase> cases() throws IOException {
		try (InputStream in = ReportEvaluationTest.class.getResourceAsStream("/eval/report-cases.json")) {
			return Stream.of(JsonMapper.builder().build().readValue(in, EvalCase[].class));
		}
	}

	@ParameterizedTest
	@MethodSource("cases")
	void citationsAreAccurate(EvalCase example) {
		Optional<ReportDraft> result = ReportValidator.validate(example.output(), TestContexts.standard());

		assertThat(result.isPresent()).isEqualTo(example.accepted());
		result.ifPresent(draft -> {
			assertThat(draft.citations()).extracting(Citation::articleId).containsExactlyElementsOf(example.citedArticles());
			assertThat(draft.content()).contains(example.mustContain().toArray(String[]::new));
			assertThat(draft.content()).doesNotContain(example.mustNotContain().toArray(String[]::new));
			assertMarkersMatchCitations(draft);
		});
	}

	/** Every marker has a stored citation and every stored citation is used, numbered 1..n. */
	static void assertMarkersMatchCitations(ReportDraft draft) {
		List<Integer> markers = MARKER.matcher(draft.content())
			.results()
			.map(m -> Integer.valueOf(m.group(1)))
			.distinct()
			.toList();
		assertThat(draft.citations()).extracting(Citation::index).containsExactlyElementsOf(markers);
		assertThat(markers).isSorted().first().isEqualTo(1);
	}

	record EvalCase(String name, String output, boolean accepted, List<Long> citedArticles, List<String> mustContain,
			List<String> mustNotContain) {

		@Override
		public String toString() {
			return this.name;
		}

	}

}
