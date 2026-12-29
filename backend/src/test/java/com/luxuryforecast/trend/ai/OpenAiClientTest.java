package com.luxuryforecast.trend.ai;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.List;

import com.luxuryforecast.trend.ai.ChatClient.ChatRequest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiClientTest {

	private static final String KEY = "sk-test-not-real";

	private static final ChatRequest REQUEST = new ChatRequest("be brief", "data", 500);

	private final AiProperties props = new AiProperties(KEY, "https://ai.example/v1", "chat-model", "low",
			"embedding-model", Duration.ofSeconds(1), Duration.ofSeconds(1), null);

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final OpenAiClient client = new OpenAiClient(this.props, JsonMapper.builder().build(), this.builder);

	@Test
	void sendsTheTokenCapAndReadsTheMessageAfterReasoningItems() {
		this.server.expect(requestTo("https://ai.example/v1/responses"))
			.andExpect(header("Authorization", "Bearer " + KEY))
			.andExpect(jsonPath("$.model").value("chat-model"))
			.andExpect(jsonPath("$.instructions").value("be brief"))
			.andExpect(jsonPath("$.input").value("data"))
			.andExpect(jsonPath("$.max_output_tokens").value(500))
			.andExpect(jsonPath("$.reasoning.effort").value("low"))
			.andExpect(jsonPath("$.store").value(false))
			.andRespond(withSuccess("""
					{"status":"completed","output":[
						{"type":"reasoning","summary":[]},
						{"type":"message","role":"assistant","content":[
							{"type":"output_text","text":"Hello ","annotations":[]},
							{"type":"output_text","text":"world","annotations":[]}]}]}
					""", MediaType.APPLICATION_JSON));
		assertThat(this.client.complete(REQUEST)).isEqualTo("Hello world");
		this.server.verify();
	}

	@Test
	void rejectsTextCutOffByTheTokenCap() {
		this.server.expect(anything()).andRespond(withSuccess("""
				{"status":"incomplete","incomplete_details":{"reason":"max_output_tokens"},
				"output":[{"type":"message","content":[{"type":"output_text","text":"Half a sen"}]}]}
				""", MediaType.APPLICATION_JSON));
		assertThatExceptionOfType(AiException.class).isThrownBy(() -> this.client.complete(REQUEST))
			.withMessageContaining("max_output_tokens");
	}

	@Test
	void rejectsRefusalsAndInvalidJson() {
		this.server.expect(anything()).andRespond(withSuccess("""
				{"status":"completed","output":[{"type":"message","content":[{"type":"refusal","refusal":"No."}]}]}
				""", MediaType.APPLICATION_JSON));
		this.server.expect(anything()).andRespond(withSuccess("<html>", MediaType.TEXT_HTML));
		assertThatExceptionOfType(AiException.class).isThrownBy(() -> this.client.complete(REQUEST));
		assertThatExceptionOfType(AiException.class).isThrownBy(() -> this.client.complete(REQUEST));
	}

	@Test
	void errorsExposeNeitherTheKeyNorTheProviderMessage() {
		this.server.expect(anything())
			.andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
				.body("{\"error\":{\"message\":\"Incorrect API key provided: " + KEY + "\",\"code\":\"invalid_api_key\"}}"));
		this.server.expect(anything()).andRespond(withException(new IOException("failed with " + KEY)));
		assertThatExceptionOfType(AiException.class).isThrownBy(() -> this.client.complete(REQUEST))
			.withNoCause()
			.withMessage("OpenAI returned HTTP 401 (code invalid_api_key)");
		assertThatExceptionOfType(AiException.class).isThrownBy(() -> this.client.complete(REQUEST))
			.withNoCause()
			.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(KEY));
		assertThat(this.props.toString()).doesNotContain(KEY);
	}

	@Test
	void returnsEmbeddingsInInputOrder() {
		this.server.expect(requestTo("https://ai.example/v1/embeddings"))
			.andExpect(jsonPath("$.model").value("embedding-model"))
			.andExpect(jsonPath("$.dimensions").value(1536))
			.andExpect(jsonPath("$.input.length()").value(2))
			.andRespond(withSuccess("{\"data\":[" + entry(1, "0.5", 1536) + "," + entry(0, "0.25", 1536) + "]}",
					MediaType.APPLICATION_JSON));
		List<float[]> vectors = this.client.embed(List.of("a", "b"));
		assertThat(vectors).hasSize(2);
		assertThat(vectors.get(0)).hasSize(1536).contains(0.25f);
		assertThat(vectors.get(1)).contains(0.5f);
	}

	@Test
	void rejectsMissingOrWronglySizedEmbeddings() {
		this.server.expect(anything())
			.andRespond(withSuccess("{\"data\":[" + entry(0, "0.5", 1536) + "]}", MediaType.APPLICATION_JSON));
		this.server.expect(anything())
			.andRespond(withSuccess("{\"data\":[" + entry(0, "0.5", 3) + "]}", MediaType.APPLICATION_JSON));
		assertThatExceptionOfType(AiException.class).isThrownBy(() -> this.client.embed(List.of("a", "b")));
		assertThatExceptionOfType(AiException.class).isThrownBy(() -> this.client.embed(List.of("a")));
	}

	private static String entry(int index, String value, int size) {
		return "{\"index\":" + index + ",\"embedding\":[" + String.join(",", Collections.nCopies(size, value)) + "]}";
	}

}
