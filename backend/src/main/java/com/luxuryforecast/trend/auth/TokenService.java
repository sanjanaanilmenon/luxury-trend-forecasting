package com.luxuryforecast.trend.auth;

import java.time.Instant;
import java.util.List;

import com.luxuryforecast.trend.auth.AuthDtos.TokenResponse;
import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.user.User;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues HS256 JWTs: subject is the user id, {@code roles} holds the user's role. */
@Service
public class TokenService {

	private final JwtEncoder encoder;

	private final AppProperties props;

	TokenService(JwtEncoder encoder, AppProperties props) {
		this.encoder = encoder;
		this.props = props;
	}

	public TokenResponse issue(User user) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer("luxury-trend")
			.issuedAt(now)
			.expiresAt(now.plus(this.props.jwt().ttl()))
			.subject(user.getId().toString())
			.claim("email", user.getEmail())
			.claim("roles", List.of(user.getRole().name()))
			.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = this.encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new TokenResponse(token, "Bearer", this.props.jwt().ttl().toSeconds());
	}

}
