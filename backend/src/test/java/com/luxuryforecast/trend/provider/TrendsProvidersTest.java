package com.luxuryforecast.trend.provider;

import com.luxuryforecast.trend.config.AppProperties;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** Provider selection with the real application.yaml. */
class TrendsProvidersTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withInitializer(new ConfigDataApplicationContextInitializer())
		.withUserConfiguration(Config.class);

	@Test
	void onlySelectedProvidersNeedCredentials() {
		this.runner.withPropertyValues("app.trends.provider=mock", "app.trends.fallback-provider=csv").run(context -> {
			TrendsProviders providers = context.getBean(TrendsProviders.class);
			assertThat(providers.primary().name()).isEqualTo("mock");
			assertThat(providers.fallback()).map(TrendsProvider::name).contains("csv");
		});
	}

	@Test
	void fallbackCanBeTurnedOff() {
		for (String fallback : new String[] { "none", "", "mock" }) {
			this.runner.withPropertyValues("app.trends.provider=mock", "app.trends.fallback-provider=" + fallback)
				.run(context -> assertThat(context.getBean(TrendsProviders.class).fallback()).isEmpty());
		}
	}

	@Test
	void missingCredentialsStopTheStart() {
		this.runner
			.withPropertyValues("app.trends.provider=dataforseo", "app.trends.dataforseo.login=",
					"app.trends.dataforseo.password=")
			.run(context -> assertThat(context).getFailure()
				.rootCause()
				.hasMessageContaining("DATAFORSEO_LOGIN and DATAFORSEO_PASSWORD"));
		this.runner
			.withPropertyValues("app.trends.provider=mock", "app.trends.fallback-provider=serpapi",
					"app.trends.serpapi.api-key=")
			.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("SERPAPI_API_KEY"));
	}

	@Test
	void unknownNameStopsTheStart() {
		this.runner.withPropertyValues("app.trends.provider=typo")
			.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("'typo'"));
	}

	@Configuration
	@EnableConfigurationProperties(AppProperties.class)
	@Import({ TrendsProviders.class, MockTrendsProvider.class, CsvTrendsProvider.class, SerpApiTrendsProvider.class,
			DataForSeoTrendsProvider.class, GoogleTrendsCsvParser.class })
	static class Config {

		@Bean
		JsonMapper jsonMapper() {
			return JsonMapper.builder().build();
		}

	}

}
