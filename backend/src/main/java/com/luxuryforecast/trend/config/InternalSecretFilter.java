package com.luxuryforecast.trend.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

/** Guards {@code /internal/**} (called by the scheduled GitHub Actions workflow) with a shared secret header. */
class InternalSecretFilter extends OncePerRequestFilter {

	static final String HEADER = "X-Internal-Secret";

	private final byte[] expected;

	InternalSecretFilter(String secret) {
		this.expected = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String provided = request.getHeader(HEADER);
		boolean ok = this.expected.length > 0 && provided != null
				&& MessageDigest.isEqual(this.expected, provided.getBytes(StandardCharsets.UTF_8));
		if (!ok) {
			response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
			return;
		}
		chain.doFilter(request, response);
	}

}
