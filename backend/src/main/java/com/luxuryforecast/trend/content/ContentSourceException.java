package com.luxuryforecast.trend.content;

/** A source could not be read. Messages never contain credentials or response bodies. */
public class ContentSourceException extends RuntimeException {

	private final int status;

	ContentSourceException(String message) {
		this(message, 0);
	}

	/** @param status HTTP status, or 0 when the failure was not an HTTP error */
	ContentSourceException(String message, int status) {
		super(message);
		this.status = status;
	}

	int status() {
		return this.status;
	}

}
