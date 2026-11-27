package com.luxuryforecast.trend.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response bodies for {@code /api/auth}. */
public final class AuthDtos {

	private AuthDtos() {
	}

	/** @param defaultRegion optional ISO 3166-2 code; the configured default region is used when blank */
	public record RegisterRequest(@NotBlank @Email String email, @NotBlank @Size(min = 8, max = 128) String password,
			String defaultRegion) {
	}

	public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
	}

	public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds) {
	}

}
