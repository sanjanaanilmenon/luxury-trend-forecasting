package com.luxuryforecast.trend.content;

import java.util.List;

import com.luxuryforecast.trend.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;

/** The migration's sources, and that the test profile leaves them alone. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContentTestProfileTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private SourceRepository sources;

	@Autowired
	private List<ContentSource> clients;

	@Autowired
	private BrandAttentionSource attention;

	@Test
	void seedsTheCuratedSources() {
		assertThat(this.sources.findAll()).extracting(Source::getName)
			.contains("Vogue", "Business of Fashion", "WWD", "Highsnobiety", "YouTube", "Reddit", "Wikimedia");
		assertThat(this.sources.findAll()).filteredOn(s -> !s.getName().equals("Wikimedia"))
			.allSatisfy(s -> assertThat(this.clients).filteredOn(c -> c.supports(s)).hasSize(1));
	}

	@Test
	void everySourceIsOffInTheTestProfile() {
		assertThat(this.clients).hasSize(3).noneMatch(ContentSource::enabled);
		assertThat(this.attention.enabled()).isFalse();
	}

	@Test
	void theEndpointNeedsTheSecret() {
		assertThat(this.mvc.post().uri("/internal/ingest/content")).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.post().uri("/internal/ingest/content").header("X-Internal-Secret", "wrong"))
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

}
