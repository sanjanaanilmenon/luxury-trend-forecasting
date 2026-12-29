package com.luxuryforecast.trend.ai;

import java.util.List;

/** Turns text into vectors. The bean only exists when an API key is configured. */
public interface EmbeddingClient {

	/** Size of the {@code articles.embedding} column. */
	int DIMENSIONS = 1536;

	/**
	 * Returns one vector of {@link #DIMENSIONS} values per text, in the same order.
	 * @throws AiException if the call fails
	 */
	List<float[]> embed(List<String> texts);

}
