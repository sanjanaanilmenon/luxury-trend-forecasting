package com.luxuryforecast.trend.content;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Cleaned article text from a secondary source. The {@code embedding vector(1536)} column is not mapped here; it
 * will be read and written with native pgvector queries when the RAG pipeline is added.
 */
@Entity
@Table(name = "articles")
public class Article {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "source_id")
	private Source source;

	@Column(nullable = false, unique = true, length = 2048)
	private String url;

	@Column(nullable = false, length = 1000)
	private String title;

	@Column(columnDefinition = "text")
	private String content;

	@Column(name = "published_at")
	private Instant publishedAt;

	protected Article() {
	}

	public Article(Source source, String url, String title, String content, Instant publishedAt) {
		this.source = source;
		this.url = url;
		this.title = title;
		this.content = content;
		this.publishedAt = publishedAt;
	}

	public Long getId() {
		return this.id;
	}

	public Source getSource() {
		return this.source;
	}

	public String getUrl() {
		return this.url;
	}

	public String getTitle() {
		return this.title;
	}

	public String getContent() {
		return this.content;
	}

	public Instant getPublishedAt() {
		return this.publishedAt;
	}

}
