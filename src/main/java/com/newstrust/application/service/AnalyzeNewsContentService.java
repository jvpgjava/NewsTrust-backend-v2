package com.newstrust.application.service;

import com.newstrust.domain.guardrail.InputGuard;
import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.AnalysisTrace;
import com.newstrust.domain.model.AtomicClaim;
import com.newstrust.domain.model.ContentType;
import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.CrossVerificationResult;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.EvidenceCoverage;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.model.PedagogicalExplanation;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.model.SimilarNewsMatch;
import com.newstrust.domain.model.SourceReputation;
import com.newstrust.domain.model.TextAnalysisReport;
import com.newstrust.domain.model.TextHighlight;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.out.ClaimDecomposerPort;
import com.newstrust.domain.port.out.DisseminationPatternPort;
import com.newstrust.domain.port.out.EmbeddingGeneratorPort;
import com.newstrust.domain.port.out.ExternalVerificationPort;
import com.newstrust.domain.port.out.LlmExplanationPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.SimilaritySearchPort;
import com.newstrust.domain.port.out.SourceReputationPort;
import com.newstrust.domain.port.out.TextConsistencyAnalyzerPort;
import com.newstrust.domain.service.AnachronismDetector;
import com.newstrust.domain.service.AtomicClaimEvaluator;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import com.newstrust.domain.service.CrossVerificationScorer;
import com.newstrust.domain.service.ScoringProfileRegistry;
import com.newstrust.domain.service.TextHighlightDetector;
import com.newstrust.domain.service.UncertaintyAndCalibrationCalculator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/**
 * Orquestra o pipeline completo de verificacao de noticias do NewsTrust:
 * 1) Guarda de entrada (prompt injection + SSRF) e resolucao do perfil de pesos;
 * 2) Execucao paralela em virtual threads: embedding, consistencia textual (T),
 *    reputacao da fonte + RDAP (R), disseminacao (D), decomposicao em alegacoes
 *    atomicas e verificacao cruzada externa (Fact Check API + allowlist + stance);
 * 3) Busca hibrida RAG (pgvector + tsvector) + deteccao de surto viral 24h (Fator D real);
 * 4) Avaliacao individual por alegacao atomica, destaques inline (XAI), detector de
 *    anacronismo temporal, margem de incerteza e calibracao proporcional;
 * 5) Score deterministico puro + explicacao pedagogica validada pela guarda de saida.
 */
@Service
public class AnalyzeNewsContentService implements AnalyzeNewsContentUseCase {

    private static final Logger log = LoggerFactory.getLogger(AnalyzeNewsContentService.class);
    private static final int TOP_K_SIMILAR_NEWS = 5;
    private static final int MAX_EXTERNAL_EVIDENCE = 6;
    private static final long VIRAL_BURST_THRESHOLD_24H = 4L;
    private static final double VIRAL_BURST_SIMILARITY = 0.85;

    private static final ExternalVerificationPort NOOP_EXTERNAL_VERIFICATION = (t, c, max) -> List.of();
    private static final ClaimDecomposerPort DEFAULT_CLAIM_DECOMPOSER = (t, c) -> List.of(t);

    private final EmbeddingGeneratorPort embeddingGeneratorPort;
    private final SimilaritySearchPort similaritySearchPort;
    private final NewsAnalysisRepositoryPort newsAnalysisRepositoryPort;
    private final LlmExplanationPort llmExplanationPort;
    private final SourceReputationPort sourceReputationPort;
    private final TextConsistencyAnalyzerPort textConsistencyAnalyzerPort;
    private final DisseminationPatternPort disseminationPatternPort;
    private final ExternalVerificationPort externalVerificationPort;
    private final ClaimDecomposerPort claimDecomposerPort;
    private final CredibilityScoreCalculator credibilityScoreCalculator;
    private final CrossVerificationScorer crossVerificationScorer;
    private final ScoringProfileRegistry scoringProfileRegistry;
    private final TextHighlightDetector textHighlightDetector;
    private final AnachronismDetector anachronismDetector;
    private final UncertaintyAndCalibrationCalculator calibrationCalculator;
    private final AtomicClaimEvaluator atomicClaimEvaluator;
    private final String configuredModelName;
    private final double configuredTemperature;

    @Autowired
    public AnalyzeNewsContentService(EmbeddingGeneratorPort embeddingGeneratorPort,
                                      SimilaritySearchPort similaritySearchPort,
                                      NewsAnalysisRepositoryPort newsAnalysisRepositoryPort,
                                      LlmExplanationPort llmExplanationPort,
                                      SourceReputationPort sourceReputationPort,
                                      TextConsistencyAnalyzerPort textConsistencyAnalyzerPort,
                                      DisseminationPatternPort disseminationPatternPort,
                                      ExternalVerificationPort externalVerificationPort,
                                      ClaimDecomposerPort claimDecomposerPort,
                                      CredibilityScoreCalculator credibilityScoreCalculator,
                                      CrossVerificationScorer crossVerificationScorer,
                                      ScoringProfileRegistry scoringProfileRegistry,
                                      TextHighlightDetector textHighlightDetector,
                                      AnachronismDetector anachronismDetector,
                                      UncertaintyAndCalibrationCalculator calibrationCalculator,
                                      AtomicClaimEvaluator atomicClaimEvaluator,
                                      @Value("${newstrust.ai.provider:gemini}") String aiProvider,
                                      @Value("${newstrust.ai.gemini.chat-model:gemini}") String geminiModelName,
                                      @Value("${newstrust.ai.openai.chat-model:z-ai/glm-5.3-flash}") String openaiModelName,
                                      @Value("${newstrust.ai.gemini.temperature:0.0}") double configuredTemperature) {
        this(embeddingGeneratorPort, similaritySearchPort, newsAnalysisRepositoryPort, llmExplanationPort,
                sourceReputationPort, textConsistencyAnalyzerPort, disseminationPatternPort,
                externalVerificationPort, claimDecomposerPort, credibilityScoreCalculator, crossVerificationScorer,
                scoringProfileRegistry, textHighlightDetector, anachronismDetector, calibrationCalculator,
                atomicClaimEvaluator,
                "openai-compatible".equalsIgnoreCase(aiProvider) ? openaiModelName : geminiModelName,
                configuredTemperature);
    }

    public AnalyzeNewsContentService(EmbeddingGeneratorPort embeddingGeneratorPort,
                                      SimilaritySearchPort similaritySearchPort,
                                      NewsAnalysisRepositoryPort newsAnalysisRepositoryPort,
                                      LlmExplanationPort llmExplanationPort,
                                      SourceReputationPort sourceReputationPort,
                                      TextConsistencyAnalyzerPort textConsistencyAnalyzerPort,
                                      DisseminationPatternPort disseminationPatternPort,
                                      ExternalVerificationPort externalVerificationPort,
                                      ClaimDecomposerPort claimDecomposerPort,
                                      CredibilityScoreCalculator credibilityScoreCalculator,
                                      CrossVerificationScorer crossVerificationScorer,
                                      ScoringProfileRegistry scoringProfileRegistry,
                                      TextHighlightDetector textHighlightDetector,
                                      AnachronismDetector anachronismDetector,
                                      UncertaintyAndCalibrationCalculator calibrationCalculator,
                                      AtomicClaimEvaluator atomicClaimEvaluator,
                                      String configuredModelName,
                                      double configuredTemperature) {
        this.embeddingGeneratorPort = embeddingGeneratorPort;
        this.similaritySearchPort = similaritySearchPort;
        this.newsAnalysisRepositoryPort = newsAnalysisRepositoryPort;
        this.llmExplanationPort = llmExplanationPort;
        this.sourceReputationPort = sourceReputationPort;
        this.textConsistencyAnalyzerPort = textConsistencyAnalyzerPort;
        this.disseminationPatternPort = disseminationPatternPort;
        this.externalVerificationPort = externalVerificationPort == null
                ? NOOP_EXTERNAL_VERIFICATION : externalVerificationPort;
        this.claimDecomposerPort = claimDecomposerPort == null
                ? DEFAULT_CLAIM_DECOMPOSER : claimDecomposerPort;
        this.credibilityScoreCalculator = credibilityScoreCalculator;
        this.crossVerificationScorer = crossVerificationScorer;
        this.scoringProfileRegistry = scoringProfileRegistry == null
                ? ScoringProfileRegistry.defaultOnly(ScoreWeights.DEFAULT) : scoringProfileRegistry;
        this.textHighlightDetector = textHighlightDetector == null ? new TextHighlightDetector() : textHighlightDetector;
        this.anachronismDetector = anachronismDetector == null ? new AnachronismDetector() : anachronismDetector;
        this.calibrationCalculator = calibrationCalculator == null
                ? new UncertaintyAndCalibrationCalculator() : calibrationCalculator;
        this.atomicClaimEvaluator = atomicClaimEvaluator == null ? new AtomicClaimEvaluator() : atomicClaimEvaluator;
        this.configuredModelName = configuredModelName;
        this.configuredTemperature = configuredTemperature;
    }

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
        this(embeddingGeneratorPort, similaritySearchPort, newsAnalysisRepositoryPort, llmExplanationPort,
                sourceReputationPort, textConsistencyAnalyzerPort, disseminationPatternPort,
                externalVerificationPort, DEFAULT_CLAIM_DECOMPOSER, credibilityScoreCalculator, crossVerificationScorer,
                ScoringProfileRegistry.defaultOnly(activeScoreWeights),
                new TextHighlightDetector(), new AnachronismDetector(),
                new UncertaintyAndCalibrationCalculator(), new AtomicClaimEvaluator(), "gemini", 0.0);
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
                NOOP_EXTERNAL_VERIFICATION, DEFAULT_CLAIM_DECOMPOSER, credibilityScoreCalculator, crossVerificationScorer,
                ScoringProfileRegistry.defaultOnly(activeScoreWeights),
                new TextHighlightDetector(), new AnachronismDetector(),
                new UncertaintyAndCalibrationCalculator(), new AtomicClaimEvaluator(), "gemini", 0.0);
    }

    @Override
    public NewsAnalysis analyze(NewsContentSubmission submission) {
        long totalStart = System.nanoTime();

        ScoringProfileRegistry.ResolvedProfile resolvedProfile = scoringProfileRegistry.resolve(submission.scoringProfile());

        InputGuard.InputInspection inputInspection = InputGuard.inspectText(submission.title(), submission.content());
        if (inputInspection.promptInjectionDetected()) {
            log.warn("Sinais de prompt injection detectados na submissao: {}", inputInspection.flags());
        }

        String validatedDomain = submission.hasSourceUrl()
                ? UrlDomainExtractor.extract(submission.sourceUrl())
                : null;

        String sanitizedForEmbedding = SafeText.sanitizeForLlm(submission.title() + "\n\n" + submission.content(), 4000);

        try (ExecutorService virtualThreads = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<Embedding> embeddingFuture = virtualThreads.submit(
                    () -> embeddingGeneratorPort.generate(sanitizedForEmbedding));
            Future<Timed<TextAnalysisReport>> textReportFuture = virtualThreads.submit(
                    () -> timed(() -> analyzeTextSafely(submission)));
            Future<Timed<SourceReputation>> reputationFuture = virtualThreads.submit(
                    () -> timed(() -> resolveSourceReputation(validatedDomain)));
            Future<OptionalDouble> disseminationFuture = virtualThreads.submit(
                    () -> disseminationPatternPort.analyze(submission));
            Future<Timed<List<ExternalEvidence>>> externalEvidenceFuture = virtualThreads.submit(
                    () -> timed(() -> searchExternalSafely(submission.title(), submission.content(), MAX_EXTERNAL_EVIDENCE)));
            Future<List<String>> claimsFuture = virtualThreads.submit(
                    () -> decomposeClaimsSafely(submission));

            Embedding embedding = await(embeddingFuture);
            List<SimilarNewsMatch> similarNews = searchHybridSafely(embedding, submission.title(), TOP_K_SIMILAR_NEWS);
            long recentSimilar24h = countRecentSafely(embedding);

            Timed<TextAnalysisReport> textTimed = await(textReportFuture);
            Timed<SourceReputation> reputationTimed = await(reputationFuture);
            OptionalDouble textDissemination = await(disseminationFuture);
            Timed<List<ExternalEvidence>> externalTimed = await(externalEvidenceFuture);
            List<String> decomposedClaims = await(claimsFuture);

            TextAnalysisReport textReport = textTimed.value();
            SourceReputation reputation = reputationTimed.value();

            // Enriquecimento por alegacao atomica (captura meias-verdades escondidas no corpo do texto)
            List<ExternalEvidence> mergedExternal = enrichEvidenceWithAtomicClaims(
                    submission, decomposedClaims, externalTimed.value());

            // Fator D real: combina sinais de corrente textual + deteccao de surto viral 24h no banco
            List<String> manipulationSignals = new ArrayList<>(textReport.manipulationSignals());
            OptionalDouble effectiveDissemination = combineDisseminationWithViralBurst(
                    textDissemination, recentSimilar24h, reputation, manipulationSignals);

            CrossVerificationResult crossVerification = crossVerificationScorer.scoreDetailed(
                    submission.title(), similarNews, mergedExternal);

            CredibilityFactors factors = new CredibilityFactors(
                    reputation.reputationScore(),
                    textReport.score(),
                    crossVerification.score(),
                    effectiveDissemination
            );
            CredibilityScore score = credibilityScoreCalculator.calculate(factors, resolvedProfile.weights());

            List<AtomicClaim> evaluatedClaims = atomicClaimEvaluator.evaluate(
                    decomposedClaims, crossVerification.externalEvidence());
            List<TextHighlight> highlights = textHighlightDetector.detect(submission.content());
            String anachronismWarning = anachronismDetector.detect(
                    submission.title(), submission.content(), crossVerification.externalEvidence()).orElse(null);

            boolean hasSourceEvidence = validatedDomain != null;
            boolean hasCrossEvidence = !crossVerification.isBaseline();
            UncertaintyAndCalibrationCalculator.CalibrationResult calibration = calibrationCalculator.evaluate(
                    factors, resolvedProfile.weights(), hasSourceEvidence, hasCrossEvidence);

            Timed<PedagogicalExplanation> explanationTimed = timed(() -> explainSafely(
                    submission, score, textReport, crossVerification, reputation));
            PedagogicalExplanation pedagogical = explanationTimed.value();

            List<String> allGuardrailFlags = new ArrayList<>(inputInspection.flags());
            allGuardrailFlags.addAll(pedagogical.outputGuardFlags());

            ContentType effectiveType = "satira".equalsIgnoreCase(reputation.category())
                    ? ContentType.SATIRE
                    : textReport.contentType();

            EvidenceCoverage coverage = EvidenceCoverage.evaluate(hasSourceEvidence, hasCrossEvidence);

            long totalMs = elapsedMs(totalStart);
            AnalysisTrace trace = new AnalysisTrace(
                    resolvedProfile.name(),
                    configuredModelName,
                    configuredTemperature,
                    AnalysisTrace.CURRENT_PROMPT_VERSION,
                    totalMs,
                    reputationTimed.elapsedMs(),
                    textTimed.elapsedMs(),
                    externalTimed.elapsedMs(),
                    explanationTimed.elapsedMs()
            );

            Set<String> dedupSignals = new LinkedHashSet<>(manipulationSignals);
            AnalysisInsights insights = new AnalysisInsights(
                    effectiveType,
                    List.copyOf(dedupSignals),
                    textReport.qualitySignals(),
                    crossVerification.externalEvidence(),
                    pedagogical.lateralReadingSteps(),
                    inputInspection.promptInjectionDetected(),
                    allGuardrailFlags,
                    coverage,
                    trace,
                    evaluatedClaims,
                    highlights,
                    anachronismWarning,
                    calibration.uncertaintyMargin(),
                    calibration.rebalancedScore()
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

    private List<ExternalEvidence> enrichEvidenceWithAtomicClaims(
            NewsContentSubmission submission,
            List<String> decomposedClaims,
            List<ExternalEvidence> primaryEvidence
    ) {
        Map<String, ExternalEvidence> byUrl = new LinkedHashMap<>();
        for (ExternalEvidence e : primaryEvidence) {
            byUrl.putIfAbsent(e.url(), e);
        }
        String normTitle = SafeText.normalizeForMatching(submission.title());
        int extraQueries = 0;
        for (String claim : decomposedClaims) {
            if (extraQueries >= 2 || byUrl.size() >= MAX_EXTERNAL_EVIDENCE) {
                break;
            }
            String normClaim = SafeText.normalizeForMatching(claim);
            if (normClaim.isBlank() || normClaim.equals(normTitle) || normTitle.contains(normClaim)) {
                continue;
            }
            extraQueries++;
            for (ExternalEvidence extra : searchExternalSafely(claim, claim, 2)) {
                byUrl.putIfAbsent(extra.url(), extra);
            }
        }
        return new ArrayList<>(byUrl.values());
    }

    private static OptionalDouble combineDisseminationWithViralBurst(
            OptionalDouble textDissemination,
            long recentSimilar24h,
            SourceReputation reputation,
            List<String> manipulationSignals
    ) {
        boolean isTrustedOutlet = reputation.reputationScore() >= 80.0;
        if (recentSimilar24h >= VIRAL_BURST_THRESHOLD_24H && !isTrustedOutlet) {
            manipulationSignals.add("Surto de submissões similares detectado nas últimas 24h ("
                    + recentSimilar24h + " ocorrência(s))");
            double burstScore = recentSimilar24h >= 8 ? 12.0 : 22.0;
            return textDissemination.isPresent()
                    ? OptionalDouble.of(Math.min(textDissemination.getAsDouble(), burstScore))
                    : OptionalDouble.of(burstScore);
        }
        return textDissemination;
    }

    private List<SimilarNewsMatch> searchHybridSafely(Embedding embedding, String title, int limit) {
        List<SimilarNewsMatch> hybrid = similaritySearchPort.findHybrid(embedding, title, limit);
        if (hybrid != null && !hybrid.isEmpty()) {
            return hybrid;
        }
        List<SimilarNewsMatch> fallback = similaritySearchPort.findMostSimilar(embedding, limit);
        return fallback == null ? List.of() : fallback;
    }

    private long countRecentSafely(Embedding embedding) {
        try {
            return similaritySearchPort.countRecentSimilar(
                    embedding, VIRAL_BURST_SIMILARITY, Instant.now().minus(Duration.ofHours(24)));
        } catch (Exception e) {
            return 0L;
        }
    }

    private List<String> decomposeClaimsSafely(NewsContentSubmission submission) {
        try {
            List<String> claims = claimDecomposerPort.decompose(submission.title(), submission.content());
            return (claims == null || claims.isEmpty()) ? List.of(submission.title()) : claims;
        } catch (Exception e) {
            return List.of(submission.title());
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

    private List<ExternalEvidence> searchExternalSafely(String title, String content, int maxResults) {
        try {
            List<ExternalEvidence> found = externalVerificationPort.searchEvidence(title, content, maxResults);
            return found == null ? List.of() : found;
        } catch (Exception e) {
            log.warn("Falha na verificacao cruzada externa; prosseguindo apenas com RAG interno", e);
            return List.of();
        }
    }

    private static <T> Timed<T> timed(Supplier<T> supplier) {
        long start = System.nanoTime();
        T value = supplier.get();
        return new Timed<>(value, elapsedMs(start));
    }

    private static long elapsedMs(long startNanos) {
        return Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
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

    private record Timed<T>(T value, long elapsedMs) {
    }
}
