package com.newstrust.application.service;

import com.newstrust.domain.guardrail.InputGuard;
import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.ContentType;
import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.CrossVerificationResult;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.model.PedagogicalExplanation;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.model.SimilarNewsMatch;
import com.newstrust.domain.model.SourceReputation;
import com.newstrust.domain.model.TextAnalysisReport;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.out.DisseminationPatternPort;
import com.newstrust.domain.port.out.EmbeddingGeneratorPort;
import com.newstrust.domain.port.out.ExternalVerificationPort;
import com.newstrust.domain.port.out.LlmExplanationPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.SimilaritySearchPort;
import com.newstrust.domain.port.out.SourceReputationPort;
import com.newstrust.domain.port.out.TextConsistencyAnalyzerPort;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import com.newstrust.domain.service.CrossVerificationScorer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Orquestra o caso de uso de analise de conteudo:
 * 1) Inspeciona a entrada com {@link InputGuard} (deteccao de prompt injection e SSRF);
 * 2) Executa concorrentemente em virtual threads: embedding, analise textual detalhada (T),
 *    reputacao da fonte (R), sinais de disseminacao (D) e verificacao cruzada externa em allowlist;
 * 3) Consulta RAG interno (pgvector) e calcula o fator V via {@link CrossVerificationScorer#scoreDetailed}
 *    com corte de relevancia e exclusao de autovazamento;
 * 4) Delega o score final ao dominio puro ({@link CredibilityScoreCalculator});
 * 5) Gera explicacao pedagogica e passos de leitura lateral validados pela guarda de saida e persiste.
 */
@Service
public class AnalyzeNewsContentService implements AnalyzeNewsContentUseCase {

    private static final Logger log = LoggerFactory.getLogger(AnalyzeNewsContentService.class);
    private static final int TOP_K_SIMILAR_NEWS = 5;
    private static final int MAX_EXTERNAL_EVIDENCE = 5;
    private static final ExternalVerificationPort NOOP_EXTERNAL_VERIFICATION = (t, c, max) -> List.of();

    private final EmbeddingGeneratorPort embeddingGeneratorPort;
    private final SimilaritySearchPort similaritySearchPort;
    private final NewsAnalysisRepositoryPort newsAnalysisRepositoryPort;
    private final LlmExplanationPort llmExplanationPort;
    private final SourceReputationPort sourceReputationPort;
    private final TextConsistencyAnalyzerPort textConsistencyAnalyzerPort;
    private final DisseminationPatternPort disseminationPatternPort;
    private final ExternalVerificationPort externalVerificationPort;
    private final CredibilityScoreCalculator credibilityScoreCalculator;
    private final CrossVerificationScorer crossVerificationScorer;
    private final ScoreWeights activeScoreWeights;

    @Autowired
    public AnalyzeNewsContentService(EmbeddingGeneratorPort embeddingGeneratorPort,
                                      SimilaritySearchPort similaritySearchPort,
                                      NewsAnalysisRepositoryPort newsAnalysisRepositoryPort,
                                      LlmExplanationPort llmExplanationPort,
                                      SourceReputationPort sourceReputationPort,
                                      TextConsistencyAnalyzerPort textConsistencyAnalyzerPort,
                                      DisseminationPatternPort disseminationPatternPort,
                                      ExternalVerificationPort externalVerificationPort,
                                      CredibilityScoreCalculator credibilityScoreCalculator,
                                      CrossVerificationScorer crossVerificationScorer,
                                      ScoreWeights activeScoreWeights) {
        this.embeddingGeneratorPort = embeddingGeneratorPort;
        this.similaritySearchPort = similaritySearchPort;
        this.newsAnalysisRepositoryPort = newsAnalysisRepositoryPort;
        this.llmExplanationPort = llmExplanationPort;
        this.sourceReputationPort = sourceReputationPort;
        this.textConsistencyAnalyzerPort = textConsistencyAnalyzerPort;
        this.disseminationPatternPort = disseminationPatternPort;
        this.externalVerificationPort = externalVerificationPort == null
                ? NOOP_EXTERNAL_VERIFICATION : externalVerificationPort;
        this.credibilityScoreCalculator = credibilityScoreCalculator;
        this.crossVerificationScorer = crossVerificationScorer;
        this.activeScoreWeights = activeScoreWeights;
    }

    public AnalyzeNewsContentService(EmbeddingGeneratorPort embeddingGeneratorPort,
                                      SimilaritySearchPort similaritySearchPort,
                                      NewsAnalysisRepositoryPort newsAnalysisRepositoryPort,
                                      LlmExplanationPort llmExplanationPort,
                                      SourceReputationPort sourceReputationPort,
                                      TextConsistencyAnalyzerPort textConsistencyAnalyzerPort,
                                      DisseminationPatternPort disseminationPatternPort,
                                      CredibilityScoreCalculator credibilityScoreCalculator,
                                      CrossVerificationScorer crossVerificationScorer,
                                      ScoreWeights activeScoreWeights) {
        this(embeddingGeneratorPort, similaritySearchPort, newsAnalysisRepositoryPort, llmExplanationPort,
                sourceReputationPort, textConsistencyAnalyzerPort, disseminationPatternPort,
                NOOP_EXTERNAL_VERIFICATION, credibilityScoreCalculator, crossVerificationScorer, activeScoreWeights);
    }

    @Override
    public NewsAnalysis analyze(NewsContentSubmission submission) {
        InputGuard.InputInspection inputInspection = InputGuard.inspectText(submission.title(), submission.content());
        if (inputInspection.promptInjectionDetected()) {
            log.warn("Sinais de prompt injection detectados na submissao: {}", inputInspection.flags());
        }

        // Valida sourceUrl de imediato (fail-fast contra SSRF / URL invalida antes de acionar IA)
        String validatedDomain = submission.hasSourceUrl()
                ? UrlDomainExtractor.extract(submission.sourceUrl())
                : null;

        String sanitizedForEmbedding = SafeText.sanitizeForLlm(submission.title() + "\n\n" + submission.content(), 4000);

        try (ExecutorService virtualThreads = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<Embedding> embeddingFuture = virtualThreads.submit(
                    () -> embeddingGeneratorPort.generate(sanitizedForEmbedding));
            Future<TextAnalysisReport> textReportFuture = virtualThreads.submit(
                    () -> analyzeTextSafely(submission));
            Future<SourceReputation> reputationFuture = virtualThreads.submit(
                    () -> resolveSourceReputation(validatedDomain));
            Future<OptionalDouble> disseminationFuture = virtualThreads.submit(
                    () -> disseminationPatternPort.analyze(submission));
            Future<List<ExternalEvidence>> externalEvidenceFuture = virtualThreads.submit(
                    () -> searchExternalSafely(submission));

            Embedding embedding = await(embeddingFuture);
            List<SimilarNewsMatch> similarNews = similaritySearchPort.findMostSimilar(embedding, TOP_K_SIMILAR_NEWS);

            TextAnalysisReport textReport = await(textReportFuture);
            SourceReputation reputation = await(reputationFuture);
            OptionalDouble dissemination = await(disseminationFuture);
            List<ExternalEvidence> externalEvidence = await(externalEvidenceFuture);

            CrossVerificationResult crossVerification = crossVerificationScorer.scoreDetailed(
                    submission.title(), similarNews, externalEvidence);

            CredibilityFactors factors = new CredibilityFactors(
                    reputation.reputationScore(),
                    textReport.score(),
                    crossVerification.score(),
                    dissemination
            );
            CredibilityScore score = credibilityScoreCalculator.calculate(factors, activeScoreWeights);

            PedagogicalExplanation pedagogical = explainSafely(
                    submission, score, textReport, crossVerification, reputation);

            List<String> allGuardrailFlags = new ArrayList<>(inputInspection.flags());
            allGuardrailFlags.addAll(pedagogical.outputGuardFlags());

            ContentType effectiveType = "satira".equalsIgnoreCase(reputation.category())
                    ? ContentType.SATIRE
                    : textReport.contentType();

            AnalysisInsights insights = new AnalysisInsights(
                    effectiveType,
                    textReport.manipulationSignals(),
                    textReport.qualitySignals(),
                    crossVerification.externalEvidence(),
                    pedagogical.lateralReadingSteps(),
                    inputInspection.promptInjectionDetected(),
                    allGuardrailFlags
            );

            NewsAnalysis analysis = new NewsAnalysis(
                    UUID.randomUUID(),
                    submission.title(),
                    submission.content(),
                    submission.sourceUrl(),
                    embedding,
                    score,
                    pedagogical.explanations(),
                    Instant.now(),
                    insights
            );

            return newsAnalysisRepositoryPort.save(analysis);
        }
    }

    private TextAnalysisReport analyzeTextSafely(NewsContentSubmission submission) {
        TextAnalysisReport detailed = textConsistencyAnalyzerPort.analyzeDetailed(
                submission.title(), submission.content());
        if (detailed != null) {
            return detailed;
        }
        return TextAnalysisReport.scoreOnly(
                textConsistencyAnalyzerPort.analyze(submission.title(), submission.content()));
    }

    private PedagogicalExplanation explainSafely(
            NewsContentSubmission submission,
            CredibilityScore score,
            TextAnalysisReport textReport,
            CrossVerificationResult crossVerification,
            SourceReputation reputation
    ) {
        PedagogicalExplanation explanation = llmExplanationPort.explainWithContext(
                submission, score, textReport, crossVerification, reputation);
        if (explanation != null) {
            return explanation;
        }
        List<String> legacy = llmExplanationPort.explain(
                submission, score, crossVerification.relevantInternalMatches());
        return new PedagogicalExplanation(legacy == null ? List.of() : legacy, List.of(), List.of());
    }

    private SourceReputation resolveSourceReputation(String validatedDomain) {
        if (validatedDomain == null) {
            return SourceReputation.neutral("desconhecido");
        }
        return sourceReputationPort.lookup(validatedDomain);
    }

    private List<ExternalEvidence> searchExternalSafely(NewsContentSubmission submission) {
        try {
            List<ExternalEvidence> found = externalVerificationPort.searchEvidence(
                    submission.title(), submission.content(), MAX_EXTERNAL_EVIDENCE);
            return found == null ? List.of() : found;
        } catch (Exception e) {
            log.warn("Falha na verificacao cruzada externa; prosseguindo apenas com RAG interno", e);
            return List.of();
        }
    }

    private static <T> T await(Future<T> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AnalysisOrchestrationException("Interrompido aguardando resultado assincrono", e);
        } catch (ExecutionException e) {
            throw new AnalysisOrchestrationException("Falha ao executar chamada assincrona", e.getCause());
        }
    }
}
