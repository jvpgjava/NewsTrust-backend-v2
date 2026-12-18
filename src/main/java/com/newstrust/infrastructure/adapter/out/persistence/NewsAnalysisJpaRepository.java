package com.newstrust.infrastructure.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NewsAnalysisJpaRepository extends JpaRepository<NewsAnalysisEntity, UUID> {

    @Query(value = """
            SELECT id, (1 - (embedding <=> CAST(:embeddingLiteral AS vector))) AS similarity
            FROM news_analysis
            ORDER BY embedding <=> CAST(:embeddingLiteral AS vector)
            LIMIT :limit
            """, nativeQuery = true)
    List<NewsSimilarityProjection> findNearestByEmbedding(@Param("embeddingLiteral") String embeddingLiteral,
                                                           @Param("limit") int limit);

    /**
     * Busca hibrida (pgvector + full-text em portugues via tsvector/GIN):
     * combina similaridade semantica de cosseno (75%) com correspondencia lexica exata
     * de entidades, nomes proprios, siglas e numeros (25%), inspirada no retrieval hibrido do CesucaCode.
     */
    @Query(value = """
            WITH query_ts AS (
                SELECT plainto_tsquery('portuguese', :queryText) AS q
            )
            SELECT n.id,
                   LEAST(1.0,
                       0.75 * GREATEST(0.0, 1 - (n.embedding <=> CAST(:embeddingLiteral AS vector)))
                     + 0.25 * LEAST(1.0, COALESCE(ts_rank_cd(n.search_vector, query_ts.q), 0.0) * 2.0)
                   ) AS similarity
            FROM news_analysis n, query_ts
            ORDER BY similarity DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<NewsSimilarityProjection> findHybridByEmbeddingAndText(@Param("embeddingLiteral") String embeddingLiteral,
                                                                 @Param("queryText") String queryText,
                                                                 @Param("limit") int limit);

    /**
     * Conta submissoes muito similares nas ultimas horas para detectar surto viral real no Fator D.
     */
    @Query(value = """
            SELECT COUNT(*)
            FROM news_analysis
            WHERE created_at >= :since
              AND (1 - (embedding <=> CAST(:embeddingLiteral AS vector))) >= :minSimilarity
            """, nativeQuery = true)
    long countRecentSimilar(@Param("embeddingLiteral") String embeddingLiteral,
                             @Param("minSimilarity") double minSimilarity,
                             @Param("since") Instant since);

    boolean existsBySourceUrl(String sourceUrl);

    boolean existsByTitleIgnoreCase(String title);
}
