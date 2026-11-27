package com.luxuryforecast.trend.trends;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A tracked fashion term, for example "quiet luxury". */
@Entity
@Table(name = "trends")
public class Trend {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true)
	private String label;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TrendCategory category;

	@Column(name = "first_seen_at", nullable = false)
	private Instant firstSeenAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TrendStatus status;

	protected Trend() {
	}

	public Trend(String label, TrendCategory category) {
		this.label = label;
		this.category = category;
		this.firstSeenAt = Instant.now();
		this.status = TrendStatus.ACTIVE;
	}

	public Long getId() {
		return this.id;
	}

	public String getLabel() {
		return this.label;
	}

	public TrendCategory getCategory() {
		return this.category;
	}

	public Instant getFirstSeenAt() {
		return this.firstSeenAt;
	}

	public TrendStatus getStatus() {
		return this.status;
	}

}
