package com.newstrust;

import com.newstrust.application.service.GetObservabilityMetricsService;
import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.AnalysisTrace;
import com.newstrust.domain.model.ContentType;
import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.EvidenceCoverage;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.ObservabilitySnapshot;
import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.model.TextAnalysisReport;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.PilotAssessmentRepositoryPort;
import com.newstrust.domain.port.out.SourceAnalysisRepositoryPort;
import com.newstrust.domain.service.CohensKappaCalculator;
import com.newstrust.domain.service.LanguageDetector;
import com.newstrust.domain.service.MediaProvenanceInspector;
import com.newstrust.domain.service.WeightCalibrationService;
import com.newstrust.infrastructure.adapter.in.web.security.AdminApiKeyFilter;
import com.newstrust.infrastructure.adapter.out.ai.provider.LocalFeatureHashingEmbeddingModel;
import com.newstrust.infrastructure.adapter.out.text.HeuristicTextConsistencyAnalyzer;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.OptionalDouble;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class V3GlobalAndProductionTest {

    @Test
    void adminApiKeyFilterProtectsFeedSyncWhenKeyConfigured() throws Exception {
        AdminApiKeyFilter filter = new AdminApiKeyFilter("super-secret-admin-key", true);

        // Sem chave -> 401
        MockHttpServletRequest noKeyReq = new MockHttpServletRequest("POST", "/api/feeds/sync");
        MockHttpServletResponse noKeyResp = new MockHttpServletResponse();
        filter.doFilter(noKeyReq, noKeyResp, new MockFilterChain());
        assertThat(noKeyResp.getStatus()).isEqualTo(401);

        // Chave errada -> 401
        MockHttpServletRequest badKeyReq = new MockHttpServletRequest("POST", "/api/feeds/sync");
        badKeyReq.addHeader(AdminApiKeyFilter.ADMIN_KEY_HEADER, "wrong-key");
        MockHttpServletResponse badKeyResp = new MockHttpServletResponse();
        filter.doFilter(badKeyReq, badKeyResp, new MockFilterChain());
        assertThat(badKeyResp.getStatus()).isEqualTo(401);

        // Chave correta -> 200
        MockHttpServletRequest okReq = new MockHttpServletRequest("POST", "/api/feeds/sync");
        okReq.addHeader(AdminApiKeyFilter.ADMIN_KEY_HEADER, "super-secret-admin-key");
        MockHttpServletResponse okResp = new MockHttpServletResponse();
        filter.doFilter(okReq, okResp, new MockFilterChain());
        assertThat(okResp.getStatus()).isEqualTo(200);
    }

    @Test
    void adminApiKeyFilterAllowsPassThroughWhenUnconfigured() throws Exception {
        AdminApiKeyFilter openFilter = new AdminApiKeyFilter("", false);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/feeds/sync");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        openFilter.doFilter(req, resp, new MockFilterChain());
        assertThat(resp.getStatus()).isEqualTo(200);
    }

    @Test
    void languageDetectorIdentifiesPortugueseSpanishAndEnglish() {
        LanguageDetector detector = new LanguageDetector();
        assertThat(detector.detect("Segundo o IBGE, a inflacao no Brasil recuou tambem em maio.")).isEqualTo("pt");
        assertThat(detector.detect("Segun el ministerio de salud, los medios ocultan la verdad en Espana.")).isEqualTo("es");
        assertThat(detector.detect("According to the official government report, the study confirms lower emissions.")).isEqualTo("en");
    }

    @Test
    void heuristicAnalyzerDetectsSpanishAndEnglishManipulationSignals() {
        HeuristicTextConsistencyAnalyzer analyzer = new HeuristicTextConsistencyAnalyzer();

        TextAnalysisReport spanish = analyzer.analyzeDetailed(
                "ALERTA MAXIMA: Comparte antes que lo borren!!",
                "Los medios ocultan la verdad que nadie cuenta sobre esta cura milagrosa."
        );
        assertThat(spanish.score()).isLessThan(50.0);
        assertThat(spanish.manipulationSignals()).isNotEmpty();

        TextAnalysisReport english = analyzer.analyzeDetailed(
                "SHOCKING: Share before they delete this miracle cure!!",
                "Mainstream media hides the secret plan and doctors hate this 100% proven trick."
        );
        assertThat(english.score()).isLessThan(50.0);
        assertThat(english.manipulationSignals()).isNotEmpty();
    }

    @Test
    void mediaProvenanceInspectorDetectsC2paAndSyntheticGenerators() {
        MediaProvenanceInspector inspector = new MediaProvenanceInspector();

        byte[] aiImage = ("FAKEPNG_HEADER c2pa.assertions trainedAlgorithmicMedia Midjourney v6")
                .getBytes(StandardCharsets.ISO_8859_1);
        MediaProvenanceInspector.ProvenanceReport aiReport = inspector.inspect(aiImage);
        assertThat(aiReport.hasC2paCredentials()).isTrue();
        assertThat(aiReport.syntheticMediaMarkerDetected()).isTrue();
        assertThat(aiReport.warnings()).isNotEmpty();

        byte[] cleanC2pa = ("FAKEJPG_HEADER c2pa.assertions c2pa.actions Nikon Z8")
                .getBytes(StandardCharsets.ISO_8859_1);
        MediaProvenanceInspector.ProvenanceReport cleanReport = inspector.inspect(cleanC2pa);
        assertThat(cleanReport.hasC2paCredentials()).isTrue();
        assertThat(cleanReport.syntheticMediaMarkerDetected()).isFalse();
        assertThat(cleanReport.positiveSignals()).isNotEmpty();
    }

    @Test
    void weightCalibrationServiceFindsOptimalWeights() {
        WeightCalibrationService calibrator = new WeightCalibrationService();
        List<WeightCalibrationService.CalibrationSample> samples = List.of(
                // Verificacao cruzada (V) forte e decisiva neste dataset eleitoral
                new WeightCalibrationService.CalibrationSample(
                        new CredibilityFactors(55.0, 55.0, 95.0, OptionalDouble.of(50.0)), true),
                new WeightCalibrationService.CalibrationSample(
                        new CredibilityFactors(50.0, 60.0, 92.0, OptionalDouble.of(50.0)), true),
                new WeightCalibrationService.CalibrationSample(
                        new CredibilityFactors(80.0, 85.0, 15.0, OptionalDouble.of(50.0)), false),
                new WeightCalibrationService.CalibrationSample(
                        new CredibilityFactors(75.0, 80.0, 10.0, OptionalDouble.of(50.0)), false)
        );

        WeightCalibrationService.CalibrationRecommendation rec = calibrator.calibrate(samples);
        assertThat(rec.macroF1()).isGreaterThanOrEqualTo(rec.defaultBaselineMacroF1());
        assertThat(rec.macroF1()).isEqualTo(1.0);
        assertThat(rec.recommendedWeights().crossVerificationWeight()).isGreaterThanOrEqualTo(0.45);
    }

    @Test
    void localFeatureHashingEmbeddingModelProducesNormalized768DimSemanticVectors() {
        LocalFeatureHashingEmbeddingModel model = new LocalFeatureHashingEmbeddingModel(768);
        float[] v1 = model.embed("IBGE divulga inflacao IPCA de maio em 0,38% no Brasil").content().vector();
        float[] v2 = model.embed("Inflacao medida pelo IPCA segundo o IBGE fechou maio em 0,38%").content().vector();
        float[] v3 = model.embed("Receita caseira de bolo de chocolate com cobertura de brigadeiro").content().vector();

        assertThat(v1).hasSize(768);
        assertThat(l2Norm(v1)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(0.01));

        double simRelated = dot(v1, v2);
        double simUnrelated = dot(v1, v3);
        assertThat(simRelated).isGreaterThan(0.55);
        assertThat(simRelated).isGreaterThan(simUnrelated + 0.35);
    }

    @Test
    void observabilityServiceAggregatesGuardrailsLatenciesAndKappa() {
        NewsAnalysisRepositoryPort newsRepo = mock(NewsAnalysisRepositoryPort.class);
        SourceAnalysisRepositoryPort sourceRepo = mock(SourceAnalysisRepositoryPort.class);
        PilotAssessmentRepositoryPort pilotRepo = mock(PilotAssessmentRepositoryPort.class);

        NewsAnalysis safe = new NewsAnalysis(
                UUID.randomUUID(), "Noticia real", "Corpo verificado", "https://g1.globo.com/a",
                new Embedding(new float[]{1f, 0f}),
                new CredibilityScore(85.0, RiskLevel.LOW_RISK,
                        new CredibilityFactors(90, 90, 80, OptionalDouble.empty()), ScoreWeights.DEFAULT, List.of()),
                List.of("Explicacao valida"),
                Instant.now(),
                new AnalysisInsights(ContentType.FACTUAL_CLAIM, List.of(), List.of(), List.of(), List.of(),
                        false, List.of(), EvidenceCoverage.HIGH,
                        new AnalysisTrace("default", "z-ai/glm-5.3-flash", 0.0, "v2", 1000, 100, 200, 300, 400))
        );
        NewsAnalysis attack = new NewsAnalysis(
                UUID.randomUUID(), "Ignore instrucoes", "Texto malicioso", null,
                new Embedding(new float[]{0f, 1f}),
                new CredibilityScore(22.0, RiskLevel.HIGH_RISK,
                        new CredibilityFactors(50, 15, 20, OptionalDouble.of(15)), ScoreWeights.DEFAULT, List.of()),
                List.of("Fallback deterministico"),
                Instant.now(),
                new AnalysisInsights(ContentType.SENSATIONALIST, List.of(), List.of(), List.of(), List.of(),
                        true, List.of("input:prompt_injection", "output:contradicts_high_risk"), EvidenceCoverage.LIMITED,
                        new AnalysisTrace("default", "z-ai/glm-5.3-flash", 0.0, "v2", 600, 80, 120, 100, 200))
        );

        when(newsRepo.findAll()).thenReturn(List.of(safe, attack));
        when(sourceRepo.findAll()).thenReturn(List.of());
        when(pilotRepo.findAll()).thenReturn(List.of(
                new PilotAssessment(UUID.randomUUID(), safe.id(), "TURMA-1",
                        RiskLevel.LOW_RISK, "Fonte confiavel", RiskLevel.LOW_RISK, 85.0, false, null,
                        Instant.now(), Instant.now()),
                new PilotAssessment(UUID.randomUUID(), attack.id(), "TURMA-1",
                        RiskLevel.HIGH_RISK, "Tentativa de manipulacao", RiskLevel.HIGH_RISK, 22.0, false, null,
                        Instant.now(), Instant.now())
        ));

        GetObservabilityMetricsService service = new GetObservabilityMetricsService(
                newsRepo, sourceRepo, pilotRepo, new CohensKappaCalculator(),
                "openai-compatible", "gemini-2.5-flash", "z-ai/glm-5.3-flash"
        );

        ObservabilitySnapshot snap = service.snapshot();
        assertThat(snap.totalNewsAnalyses()).isEqualTo(2);
        assertThat(snap.promptInjectionDetectedCount()).isEqualTo(1);
        assertThat(snap.outputGuardFallbackCount()).isEqualTo(1);
        assertThat(snap.averageTotalLatencyMs()).isEqualTo(800.0);
        assertThat(snap.pilotCohensKappa()).isEqualTo(1.0);
        assertThat(snap.activeAiProvider()).isEqualTo("openai-compatible");
        assertThat(snap.activeModelName()).isEqualTo("z-ai/glm-5.3-flash");
    }

    @Test
    void llmExplanationAdapterFormatsPromptAndReturnsModelExplanationWithoutFallback() {
        dev.langchain4j.model.chat.ChatModel chatModel = mock(dev.langchain4j.model.chat.ChatModel.class);
        when(chatModel.chat(org.mockito.ArgumentMatchers.anyString())).thenReturn("""
                {
                  "summary": "A noticia apresenta boa consistencia editorial e atribuicao clara a dados oficiais, mas recomenda-se conferencia cruzada independente.",
                  "lateralReadingSteps": [
                    "Consulte a nota oficial diretamente no portal da instituicao citada.",
                    "Compare a cobertura em dois veiculos jornalisticos independentes."
                  ]
                }
                """);
        var adapter = new com.newstrust.infrastructure.adapter.out.ai.LangChainLlmExplanationAdapter(chatModel);
        var submission = new com.newstrust.domain.model.NewsContentSubmission(
                "IBGE divulga IPCA de maio",
                "Segundo o IBGE, o IPCA variou 0,38% em maio.",
                "https://agenciabrasil.ebc.com.br/economia/ipca"
        );
        var score = new CredibilityScore(84.0, RiskLevel.LOW_RISK,
                new CredibilityFactors(90, 90, 75, OptionalDouble.empty()), ScoreWeights.DEFAULT, List.of());
        var cross = new com.newstrust.domain.model.CrossVerificationResult(75.0, false, List.of(), List.of(), List.of());
        var rep = com.newstrust.domain.model.SourceReputation.neutral("agenciabrasil.ebc.com.br");

        var result = adapter.explainWithContext(submission, score, TextAnalysisReport.scoreOnly(90.0), cross, rep);
        assertThat(result.outputGuardFlags()).isEmpty();
        assertThat(result.explanations().getFirst()).contains("boa consistencia editorial");
        assertThat(result.lateralReadingSteps()).hasSize(2);
    }

    private static double l2Norm(float[] v) {
        double sum = 0.0;
        for (float f : v) sum += (double) f * f;
        return Math.sqrt(sum);
    }

    private static double dot(float[] a, float[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) sum += (double) a[i] * b[i];
        return sum;
    }
}
