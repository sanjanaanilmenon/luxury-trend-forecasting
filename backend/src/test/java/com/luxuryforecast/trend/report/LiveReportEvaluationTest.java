package com.luxuryforecast.trend.report;

import java.time.Duration;

import com.luxuryforecast.trend.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Evaluates the configured model for real, which costs money. Runs only with {@code OPENAI_API_KEY} and
 * {@code RUN_LIVE_AI_EVAL=true} set: {@code ./mvnw test -Dtest=LiveReportEvaluationTest}.
 */
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_AI_EVAL", matches = "true")
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "app.ai.api-key=${OPENAI_API_KEY}")
@ActiveProfiles("test")
class LiveReportEvaluationTest {

	@Autowired
	private AiReportWriter writer;

	@Test
	void modelFollowsTheCitationRules() {
		ReportDraft draft = this.writer.write(TestContexts.standard(), Duration.ofSeconds(45))
			.orElseThrow(() -> new AssertionError("The report failed or was rejected; see the log"));
		ReportEvaluationTest.assertMarkersMatchCitations(draft);
		assertThat(draft.content()).contains("## Summary", ReportValidator.DATA_LABEL);
	}

}
