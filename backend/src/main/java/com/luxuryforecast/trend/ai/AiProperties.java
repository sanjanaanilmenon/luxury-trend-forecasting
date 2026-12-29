package com.luxuryforecast.trend.ai;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The {@code app.ai.*} settings.
 *
 * @param apiKey OpenAI key; blank turns the AI features off
 * @param reasoningEffort sent with chat requests; left out when blank
 */
@ConfigurationProperties("app.ai")
public record AiProperties(String apiKey, String baseUrl, String chatModel, String reasoningEffort,
		String embeddingModel, Duration connectTimeout, Duration readTimeout, Linking linking) {

	/** Leaves the key out, so logging the settings cannot expose it. */
	@Override
	public String toString() {
		return "AiProperties[baseUrl=" + this.baseUrl + ", chatModel=" + this.chatModel + ", embeddingModel="
				+ this.embeddingModel + "]";
	}

	/**
	 * @param batchSize articles per embeddings request
	 * @param maxArticleChars article text beyond this is not embedded
	 * @param minRelevance links below this are not stored
	 * @param lookback older articles are not linked
	 */
	public record Linking(int batchSize, int maxArticleChars, double minRelevance, int maxArticlesPerTrend,
			Duration lookback) {
	}

}
