package com.luxuryforecast.trend.content;

import java.io.Serializable;

import com.luxuryforecast.trend.trends.Trend;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/** Links an article to a trend (via embeddings) with a relevance score, for citations. */
@Entity
@Table(name = "trend_articles")
public class TrendArticle {

	@EmbeddedId
	private Id id;

	@MapsId("trendId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trend_id")
	private Trend trend;

	@MapsId("articleId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "article_id")
	private Article article;

	@Column(nullable = false)
	private double relevance;

	protected TrendArticle() {
	}

	public TrendArticle(Trend trend, Article article, double relevance) {
		this.id = new Id(trend.getId(), article.getId());
		this.trend = trend;
		this.article = article;
		this.relevance = relevance;
	}

	public Trend getTrend() {
		return this.trend;
	}

	public Article getArticle() {
		return this.article;
	}

	public double getRelevance() {
		return this.relevance;
	}

	@Embeddable
	public record Id(Long trendId, Long articleId) implements Serializable {
	}

}
