package com.luxuryforecast.trend.content;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TrendArticleRepository extends JpaRepository<TrendArticle, TrendArticle.Id> {

	@Query("""
			select ta from TrendArticle ta join fetch ta.article a join fetch a.source
			where ta.trend.id = :trendId order by ta.relevance desc
			""")
	List<TrendArticle> findForTrend(Long trendId, Limit limit);

}
