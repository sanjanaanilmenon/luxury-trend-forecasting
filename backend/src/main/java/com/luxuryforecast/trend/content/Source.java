package com.luxuryforecast.trend.content;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A secondary content source (RSS feed, YouTube, Reddit, Wikimedia), used for citations, not scoring. */
@Entity
@Table(name = "sources")
public class Source {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SourceType type;

	@Column(nullable = false, unique = true, length = 2048)
	private String url;

	@Column(name = "credibility_weight", nullable = false)
	private double credibilityWeight;

	protected Source() {
	}

	public Source(String name, SourceType type, String url, double credibilityWeight) {
		this.name = name;
		this.type = type;
		this.url = url;
		this.credibilityWeight = credibilityWeight;
	}

	public Long getId() {
		return this.id;
	}

	public String getName() {
		return this.name;
	}

	public SourceType getType() {
		return this.type;
	}

	public String getUrl() {
		return this.url;
	}

	public double getCredibilityWeight() {
		return this.credibilityWeight;
	}

}
