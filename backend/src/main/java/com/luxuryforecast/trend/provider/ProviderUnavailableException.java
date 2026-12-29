package com.luxuryforecast.trend.provider;

/** The provider will not serve any request for now (quota used up, key rejected), so callers should stop trying. */
public class ProviderUnavailableException extends RuntimeException {

	public ProviderUnavailableException(String message) {
		super(message);
	}

}
