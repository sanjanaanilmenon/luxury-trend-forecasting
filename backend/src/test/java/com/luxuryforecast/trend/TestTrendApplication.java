package com.luxuryforecast.trend;

import org.springframework.boot.SpringApplication;

/** Local dev run ({@code ./mvnw spring-boot:test-run}): Testcontainers Postgres, mock trends provider. */
public class TestTrendApplication {

	public static void main(String[] args) {
		SpringApplication.from(TrendApplication::main)
			.with(TestcontainersConfiguration.class)
			.withAdditionalProfiles("test")
			.run(args);
	}

}
