package com.newstrust.application.service;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.AnalysisTrace;
import com.newstrust.domain.model.ContentType;
import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.EvidenceCoverage;
import com.newstrust.domain.model.FeedSyncReport;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.RssFeedItem;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.port.in.SyncTrustedFeedsUseCase;
import com.newstrust.domain.port.out.EmbeddingGeneratorPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.TrustedRssFeedPort;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;

/**
 * Sincroniza itens de feeds RSS oficiais (checadores e imprensa consolidada) no RAG/pgvector:
 * - Checagens que desmentem boatos ("e falso", "boato", "fake") sao indexadas com score baixo
 *   para que futuras submissoes do boato sejam sinalizadas como alto risco no RAG;
 * - Reportagens confirmadas de veiculos de referencia sao indexadas como baixo risco.
 */
@Service
public class SyncTrustedFeedsService implements SyncTrustedFeedsUseCase {

    private static final Logger log = LoggerFactory.getLogger(SyncTrustedFeedsService.class);
    private static final List<String> DEBUNK_HEADLINE_MARKERS = List.of(
            "e falso", "falso que", "boato", "fake", "mentira", "enganoso", "desment", "farsa", "nao e verdade",
            "es falso", "bulo", "hoax", "false", "debunked", "misleading"
    );

    private final TrustedRssFeedPort rssFeedPort;
    private final EmbeddingGeneratorPort embeddingGeneratorPort;
    private final NewsAnalysisRepositoryPort newsAnalysisRepositoryPort;
    private final CredibilityScoreCalculator scoreCalculator;

    public SyncTrustedFeedsService(TrustedRssFeedPort rssFeedPort,
                                   EmbeddingGeneratorPort embeddingGeneratorPort,
                                   NewsAnalysisRepositoryPort newsAnalysisRepositoryPort,
                                   CredibilityScoreCalculator scoreCalculator) {
        this.rssFeedPort = rssFeedPort;
        this.embeddingGeneratorPort = embeddingGeneratorPort;
        this.newsAnalysisRepositoryPort = newsAnalysisRepositoryPort;
        this.scoreCalculator = scoreCalculator;
    }

    @Override
    public FeedSyncReport syncNow(int maxPerFeed) {
        int clampedLimit = Math.max(1, Math.min(20, maxPerFeed));
        List<RssFeedItem> items = rssFeedPort.fetchRecentItems(clampedLimit);
        int indexed = 0;
        int skipped = 0;
        Set<String> sources = new LinkedHashSet<>();

        for (RssFeedItem item : items) {
            sources.add(item.sourceDomain());
            if (newsAnalysisRepositoryPort.existsBySourceUrlOrTitle(item.url(), item.title())) {
                skipped++;
                continue;
            }
            try {
                String textForEmbedding = SafeText.sanitizeForLlm(item.title() + "\n\n" + item.summary(), 3000);
                Embedding embedding = embeddingGeneratorPort.generate(textForEmbedding);

                boolean isDebunkingHoax = item.factCheckingAgency() && isDebunkHeadline(item.title());
                CredibilityFactors factors = isDebunkingHoax
                        ? new CredibilityFactors(20.0, 25.0, 10.0, OptionalDouble.of(20.0))
                        : new CredibilityFactors(92.0, 90.0, 90.0, OptionalDouble.empty());

                CredibilityScore score = scoreCalculator.calculate(factors, ScoreWeights.DEFAULT);
                AnalysisInsights insights = new AnalysisInsights(
                        ContentType.FACTUAL_CLAIM,
                        List.of(),
                        List.of("Indexado via feed oficial de " + item.sourceDomain()),
                        List.of(),
                        List.of(),
                        false,
                        List.of(),
                        EvidenceCoverage.HIGH,
                        new AnalysisTrace("default", "rss-ingestor", 0.0, AnalysisTrace.CURRENT_PROMPT_VERSION, 0, 0, 0, 0, 0)
                );

                NewsAnalysis analysis = new NewsAnalysis(
                        UUID.randomUUID(),
                        item.title(),
                        item.summary(),
                        item.url(),
                        embedding,
                        score,
                        List.of(isDebunkingHoax
                                ? "Registro de checagem oficial (" + item.sourceDomain() + ") indicando alegação falsa/desmentida."
                                : "Registro de reportagem de fonte consolidada (" + item.sourceDomain() + ")."),
                        item.publishedAt(),
                        insights
                );
                newsAnalysisRepositoryPort.save(analysis);
                indexed++;
            } catch (Exception e) {
                log.warn("Falha ao indexar item RSS '{}' de {}", item.title(), item.sourceDomain(), e);
            }
        }

        return new FeedSyncReport(items.size(), indexed, skipped, List.copyOf(sources), Instant.now());
    }

    private static boolean isDebunkHeadline(String title) {
        String norm = SafeText.normalizeForMatching(title);
        return DEBUNK_HEADLINE_MARKERS.stream().anyMatch(norm::contains);
    }
}
