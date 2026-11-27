package com.luxuryforecast.trend.competitor;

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

/** Daily mention count for a competitor, with its z-score against the rolling baseline. */
@Entity
@Table(name = "competitor_activity")
public class CompetitorActivity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "competitor_id")
	private Competitor competitor;

	@Column(name = "date", nullable = false)
	private LocalDate date;

	@Column(name = "mention_count", nullable = false)
	private int mentionCount;

	@Column(name = "z_score")
	private Double zScore;

	protected CompetitorActivity() {
	}

	public CompetitorActivity(Competitor competitor, LocalDate date, int mentionCount, Double zScore) {
		this.competitor = competitor;
		this.date = date;
		this.mentionCount = mentionCount;
		this.zScore = zScore;
	}

	public Long getId() {
		return this.id;
	}

	public Competitor getCompetitor() {
		return this.competitor;
	}

	public LocalDate getDate() {
		return this.date;
	}

	public int getMentionCount() {
		return this.mentionCount;
	}

	public Double getZScore() {
		return this.zScore;
	}

}
