package com.luxuryforecast.trend.trends;

import java.time.Instant;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A trend score for one term and region, with its parts (level, growth, duration) in {@code components}. */
@Entity
@Table(name = "trend_scores")
public class TrendScore {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trend_id")
	private Trend trend;

	@Column(nullable = false)
	private String region;

	@Column(name = "scored_at", nullable = false)
	private Instant scoredAt;

	@Column(nullable = false)
	private double score;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private Map<String, Double> components;

	protected TrendScore() {
	}

	public TrendScore(Trend trend, String region, Instant scoredAt, double score, Map<String, Double> components) {
		this.trend = trend;
		this.region = region;
		this.scoredAt = scoredAt;
		this.score = score;
		this.components = components;
	}

	public Long getId() {
		return this.id;
	}

	public Trend getTrend() {
		return this.trend;
	}

	public String getRegion() {
		return this.region;
	}

	public Instant getScoredAt() {
		return this.scoredAt;
	}

	public double getScore() {
		return this.score;
	}

	public Map<String, Double> getComponents() {
		return this.components;
	}

}
