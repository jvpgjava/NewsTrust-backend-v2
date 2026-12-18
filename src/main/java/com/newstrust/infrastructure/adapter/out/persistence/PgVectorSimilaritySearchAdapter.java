package com.newstrust.infrastructure.adapter.out.persistence;

import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.SimilarNewsMatch;
import com.newstrust.domain.port.out.SimilaritySearchPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@Transactional(readOnly = true)
public class PgVectorSimilaritySearchAdapter implements SimilaritySearchPort {

    private static final Logger log = LoggerFactory.getLogger(PgVectorSimilaritySearchAdapter.class);

    private final NewsAnalysisJpaRepository jpaRepository;

    public PgVectorSimilaritySearchAdapter(NewsAnalysisJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public List<SimilarNewsMatch> findMostSimilar(Embedding embedding, int limit) {
        List<NewsSimilarityProjection> projections =
                jpaRepository.findNearestByEmbedding(PgVectorLiterals.toLiteral(embedding), limit);
        return toMatches(projections);
    }

    @Override
    public List<SimilarNewsMatch> findHybrid(Embedding embedding, String queryText, int limit) {
        if (queryText == null || queryText.isBlank()) {
            return findMostSimilar(embedding, limit);
        }
        try {
            List<NewsSimilarityProjection> projections = jpaRepository.findHybridByEmbeddingAndText(
                    PgVectorLiterals.toLiteral(embedding), queryText, limit);
            return toMatches(projections);
        } catch (Exception e) {
            log.debug("Busca hibrida indisponivel; recorrendo a busca vetorial pura", e);
            return findMostSimilar(embedding, limit);
        }
    }

    @Override
    public long countRecentSimilar(Embedding embedding, double minSimilarity, Instant since) {
        try {
            return jpaRepository.countRecentSimilar(PgVectorLiterals.toLiteral(embedding), minSimilarity, since);
        } catch (Exception e) {
            log.debug("Falha ao contar surto recente no pgvector", e);
            return 0L;
        }
    }

    private List<SimilarNewsMatch> toMatches(List<NewsSimilarityProjection> projections) {
        if (projections.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = projections.stream().map(NewsSimilarityProjection::getId).toList();
        Map<UUID, NewsAnalysisEntity> entitiesById = jpaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(NewsAnalysisEntity::getId, Function.identity()));

        List<SimilarNewsMatch> matches = new ArrayList<>(projections.size());
        for (NewsSimilarityProjection projection : projections) {
            NewsAnalysisEntity entity = entitiesById.get(projection.getId());
            if (entity == null) {
                continue;
            }
            matches.add(new SimilarNewsMatch(
                    entity.getId(),
                    entity.getTitle(),
                    clampToUnitInterval(projection.getSimilarity()),
                    RiskLevel.fromScore(entity.getScoreValue())));
        }
        return matches;
    }

    private static double clampToUnitInterval(double similarity) {
        return Math.max(0.0, Math.min(1.0, similarity));
    }
}
