package com.luxuryforecast.trend.auth;

import java.util.Locale;

import com.luxuryforecast.trend.auth.AuthDtos.LoginRequest;
import com.luxuryforecast.trend.auth.AuthDtos.RegisterRequest;
import com.luxuryforecast.trend.auth.AuthDtos.TokenResponse;
import com.luxuryforecast.trend.common.Regions;
import com.luxuryforecast.trend.config.AppProperties;
import com.luxuryforecast.trend.user.Role;
import com.luxuryforecast.trend.user.User;
import com.luxuryforecast.trend.user.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * Registration and login. Every new account gets role USER; promote an admin directly in the database.
 */
@Service
public class AuthService {

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final TokenService tokens;

	private final AppProperties props;

	AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokens, AppProperties props) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.tokens = tokens;
		this.props = props;
	}

	public TokenResponse register(RegisterRequest request) {
		String email = request.email().trim().toLowerCase(Locale.ROOT);
		if (this.users.existsByEmail(email)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
		}
		String region = StringUtils.hasText(request.defaultRegion()) ? Regions.normalize(request.defaultRegion())
				: this.props.trends().defaultRegion();
		User user = this.users.save(new User(email, this.passwordEncoder.encode(request.password()), Role.USER, region));
		return this.tokens.issue(user);
	}

	public TokenResponse login(LoginRequest request) {
		String email = request.email().trim().toLowerCase(Locale.ROOT);
		User user = this.users.findByEmail(email)
			.filter(u -> this.passwordEncoder.matches(request.password(), u.getPasswordHash()))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
		return this.tokens.issue(user);
	}

}
