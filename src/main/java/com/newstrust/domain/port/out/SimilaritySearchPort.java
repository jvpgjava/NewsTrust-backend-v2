package com.newstrust.domain.port.out;

import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.SimilarNewsMatch;

import java.time.Instant;
import java.util.List;

/**
 * Busca noticias ja processadas por similaridade vetorial (pgvector/HNSW),
 * busca hibrida (vetorial + full-text PostgreSQL tsvector) e contagem temporal
 * para deteccao de surto viral (Fator D).
 */
public interface SimilaritySearchPort {

    List<SimilarNewsMatch> findMostSimilar(Embedding embedding, int limit);

    default List<SimilarNewsMatch> findHybrid(Embedding embedding, String queryText, int limit) {
        return findMostSimilar(embedding, limit);
    }

    default long countRecentSimilar(Embedding embedding, double minSimilarity, Instant since) {
        return 0L;
    }
}
