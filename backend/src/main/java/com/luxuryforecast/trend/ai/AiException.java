package com.luxuryforecast.trend.ai;

/** An AI call failed. Messages never contain the key or the provider's own error text. */
public class AiException extends RuntimeException {

	public AiException(String message) {
		super(message);
	}

}
