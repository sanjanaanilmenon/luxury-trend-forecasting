package com.luxuryforecast.trend.ai;

/** Generates text from a prompt. The bean only exists when an API key is configured. */
public interface ChatClient {

	/**
	 * Returns the complete generated text.
	 * @throws AiException if the call fails or the text was cut off
	 */
	String complete(ChatRequest request);

	/**
	 * @param instructions trusted instructions
	 * @param input data to work on; may contain untrusted text
	 * @param maxOutputTokens hard cap on generated (billed) tokens
	 */
	record ChatRequest(String instructions, String input, int maxOutputTokens) {
	}

}
