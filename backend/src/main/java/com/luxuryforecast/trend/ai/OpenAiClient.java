package com.luxuryforecast.trend.ai;

import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * OpenAI over plain HTTP: the Responses API for text and the Embeddings API for vectors.
 *
 * @see <a href="https://developers.openai.com/api/reference/resources/responses/methods/create">Responses</a>
 * @see <a href="https://developers.openai.com/api/reference/resources/embeddings/methods/create">Embeddings</a>
 */
@Component
@Conditional(OpenAiClient.OnApiKey.class)
class OpenAiClient implements ChatClient, EmbeddingClient {

	private final AiProperties props;

	private final JsonMapper jsonMapper;

	private final RestClient http;

	@Autowired
	OpenAiClient(AiProperties props, JsonMapper jsonMapper) {
		this(props, jsonMapper, RestClient.builder().requestFactory(requestFactory(props)));
	}

	OpenAiClient(AiProperties props, JsonMapper jsonMapper, RestClient.Builder http) {
		this.props = props;
		this.jsonMapper = jsonMapper;
		this.http = http.baseUrl(props.baseUrl())
			.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey().trim())
			.build();
	}

	private static JdkClientHttpRequestFactory requestFactory(AiProperties props) {
		var factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(props.connectTimeout()).build());
		factory.setReadTimeout(props.readTimeout());
		return factory;
	}

	@Override
	public String complete(ChatRequest request) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", this.props.chatModel());
		body.put("instructions", request.instructions());
		body.put("input", request.input());
		body.put("max_output_tokens", request.maxOutputTokens());
		body.put("store", false);
		if (StringUtils.hasText(this.props.reasoningEffort())) {
			body.put("reasoning", Map.of("effort", this.props.reasoningEffort()));
		}
		JsonNode response = post("/responses", body);
		String status = response.path("status").asString("");
		if (!status.equals("completed")) {
			// "incomplete" means the token cap cut the text off, possibly in the middle of a citation.
			throw new AiException("OpenAI response is not complete (status " + safeCode(status) + ", reason "
					+ safeCode(response.path("incomplete_details").path("reason").asString("")) + ")");
		}
		StringBuilder text = new StringBuilder();
		for (JsonNode item : response.path("output")) {
			if (!item.path("type").asString("").equals("message")) {
				continue; // reasoning items come first
			}
			for (JsonNode part : item.path("content")) {
				if (part.path("type").asString("").equals("output_text")) {
					text.append(part.path("text").asString(""));
				}
			}
		}
		if (text.toString().isBlank()) {
			throw new AiException("OpenAI response contains no text");
		}
		return text.toString();
	}

	@Override
	public List<float[]> embed(List<String> texts) {
		if (texts.isEmpty()) {
			return List.of();
		}
		JsonNode response = post("/embeddings", Map.of("model", this.props.embeddingModel(), "input", texts,
				"dimensions", DIMENSIONS, "encoding_format", "float"));
		float[][] vectors = new float[texts.size()][];
		for (JsonNode entry : response.path("data")) {
			int index = entry.path("index").asInt(-1);
			JsonNode values = entry.path("embedding");
			if (index < 0 || index >= vectors.length || values.size() != DIMENSIONS) {
				throw new AiException("OpenAI returned an unexpected embedding");
			}
			float[] vector = new float[DIMENSIONS];
			for (int i = 0; i < DIMENSIONS; i++) {
				vector[i] = (float) values.get(i).asDouble();
			}
			vectors[index] = vector;
		}
		for (float[] vector : vectors) {
			if (vector == null) {
				throw new AiException("OpenAI returned fewer embeddings than requested");
			}
		}
		return List.of(vectors);
	}

	private JsonNode post(String path, Object body) {
		try {
			String raw = this.http.post()
				.uri(path)
				.contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON)
				.body(this.jsonMapper.writeValueAsString(body))
				.retrieve()
				.body(String.class);
			return this.jsonMapper.readTree((raw == null) ? "" : raw);
		}
		catch (RestClientResponseException ex) {
			// The error text can quote part of the key or the prompt, so only the status and code are kept.
			throw new AiException("OpenAI returned HTTP " + ex.getStatusCode().value() + " (code "
					+ errorCode(ex.getResponseBodyAsString()) + ")");
		}
		catch (RestClientException ex) {
			throw new AiException("OpenAI request failed: " + ex.getClass().getSimpleName());
		}
		catch (JacksonException ex) {
			throw new AiException("OpenAI response is not valid JSON");
		}
	}

	private String errorCode(String body) {
		try {
			return safeCode(this.jsonMapper.readTree(body).path("error").path("code").asString(""));
		}
		catch (JacksonException ex) {
			return "unknown";
		}
	}

	private static String safeCode(String code) {
		return code.matches("[a-z_]{1,60}") ? code : "unknown";
	}

	/** A plain property condition would also match the empty default. */
	static class OnApiKey extends SpringBootCondition {

		@Override
		public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
			boolean present = StringUtils.hasText(context.getEnvironment().getProperty("app.ai.api-key"));
			return new ConditionOutcome(present, ConditionMessage.of("app.ai.api-key is " + (present ? "set" : "blank")));
		}

	}

}
