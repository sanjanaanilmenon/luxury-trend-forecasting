package com.luxuryforecast.trend.provider;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A raw provider response (or imported CSV), cached so repeat requests within its lifetime cost nothing. */
@Entity
@Table(name = "provider_responses")
public class ProviderResponse {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String provider;

	@Column(name = "request_key", nullable = false, columnDefinition = "text")
	private String requestKey;

	@Column(nullable = false)
	private String region;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private String payload;

	@Column(name = "fetched_at", nullable = false)
	private Instant fetchedAt;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	protected ProviderResponse() {
	}

	public ProviderResponse(String provider, String requestKey, String region, String payload, Instant fetchedAt,
			Instant expiresAt) {
		this.provider = provider;
		this.requestKey = requestKey;
		this.region = region;
		this.payload = payload;
		this.fetchedAt = fetchedAt;
		this.expiresAt = expiresAt;
	}

	public Long getId() {
		return this.id;
	}

	public String getProvider() {
		return this.provider;
	}

	public String getRequestKey() {
		return this.requestKey;
	}

	public String getRegion() {
		return this.region;
	}

	public String getPayload() {
		return this.payload;
	}

	public Instant getFetchedAt() {
		return this.fetchedAt;
	}

	public Instant getExpiresAt() {
		return this.expiresAt;
	}

}
