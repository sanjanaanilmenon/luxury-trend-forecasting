package com.luxuryforecast.trend.trends;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One weekly Google Trends interest value for a term in a region (after anchor rescaling, if any). */
@Entity
@Table(name = "trend_interest")
public class TrendInterest {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trend_id")
	private Trend trend;

	@Column(name = "week_start", nullable = false)
	private LocalDate weekStart;

	@Column(nullable = false)
	private String region;

	@Column(nullable = false)
	private double interest;

	protected TrendInterest() {
	}

	public TrendInterest(Trend trend, LocalDate weekStart, String region, double interest) {
		this.trend = trend;
		this.weekStart = weekStart;
		this.region = region;
		this.interest = interest;
	}

	public Long getId() {
		return this.id;
	}

	public Trend getTrend() {
		return this.trend;
	}

	public LocalDate getWeekStart() {
		return this.weekStart;
	}

	public String getRegion() {
		return this.region;
	}

	public double getInterest() {
		return this.interest;
	}

}
