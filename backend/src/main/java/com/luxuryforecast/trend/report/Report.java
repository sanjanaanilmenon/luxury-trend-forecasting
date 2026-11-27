package com.luxuryforecast.trend.report;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "reports")
public class Report {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private ReportStatus status;

	@Column(nullable = false)
	private String region;

	@Column(columnDefinition = "text")
	private String content;

	@JdbcTypeCode(SqlTypes.JSON)
	private List<Citation> citations;

	@Column(columnDefinition = "text")
	private String error;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "completed_at")
	private Instant completedAt;

	protected Report() {
	}

	public Report(Long userId, String region) {
		this.userId = userId;
		this.region = region;
		this.status = ReportStatus.PENDING;
		this.createdAt = Instant.now();
	}

	public void markRunning() {
		this.status = ReportStatus.RUNNING;
	}

	public void complete(String content, List<Citation> citations) {
		this.status = ReportStatus.COMPLETED;
		this.content = content;
		this.citations = List.copyOf(citations);
		this.completedAt = Instant.now();
	}

	public void fail(String error) {
		this.status = ReportStatus.FAILED;
		this.error = error;
		this.completedAt = Instant.now();
	}

	public Long getId() {
		return this.id;
	}

	public Long getUserId() {
		return this.userId;
	}

	public ReportStatus getStatus() {
		return this.status;
	}

	public String getRegion() {
		return this.region;
	}

	public String getContent() {
		return this.content;
	}

	public List<Citation> getCitations() {
		return this.citations;
	}

	public String getError() {
		return this.error;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getCompletedAt() {
		return this.completedAt;
	}

}
