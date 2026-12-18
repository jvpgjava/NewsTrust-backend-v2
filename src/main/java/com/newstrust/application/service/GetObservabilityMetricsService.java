package com.newstrust.application.service;

import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.AnalysisTrace;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.ObservabilitySnapshot;
import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.port.in.GetObservabilityMetricsUseCase;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.PilotAssessmentRepositoryPort;
import com.newstrust.domain.port.out.SourceAnalysisRepositoryPort;
import com.newstrust.domain.service.CohensKappaCalculator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agrega metricas reais de observabilidade, acionamento de guardrails (input/output),
 * latencias medias por estagio e concordancia do piloto (Kappa de Cohen) a partir do
 * historico persistido.
 */
@Service
public class GetObservabilityMetricsService implements GetObservabilityMetricsUseCase {

    private final NewsAnalysisRepositoryPort newsRepository;
    private final SourceAnalysisRepositoryPort sourceRepository;
    private final PilotAssessmentRepositoryPort pilotRepository;
    private final CohensKappaCalculator kappaCalculator;
    private final String activeAiProvider;
    private final String activeModelName;

    @Autowired
    public GetObservabilityMetricsService(
            NewsAnalysisRepositoryPort newsRepository,
            SourceAnalysisRepositoryPort sourceRepository,
            PilotAssessmentRepositoryPort pilotRepository,
            CohensKappaCalculator kappaCalculator,
            @Value("${newstrust.ai.provider:gemini}") String activeAiProvider,
            @Value("${newstrust.ai.gemini.chat-model:gemini-2.5-flash}") String geminiModelName,
            @Value("${newstrust.ai.openai.chat-model:z-ai/glm-5.3-flash}") String openaiModelName
    ) {
        this.newsRepository = newsRepository;
        this.sourceRepository = sourceRepository;
        this.pilotRepository = pilotRepository;
        this.kappaCalculator = kappaCalculator == null ? new CohensKappaCalculator() : kappaCalculator;
        this.activeAiProvider = activeAiProvider;
        this.activeModelName = "openai-compatible".equalsIgnoreCase(activeAiProvider)
                ? openaiModelName
                : geminiModelName;
    }

    @Override
    public ObservabilitySnapshot snapshot() {
        List<NewsAnalysis> analyses = newsRepository.findAll();
        long totalSources = sourceRepository.findAll().size();
        List<PilotAssessment> assessments = pilotRepository.findAll();

        Map<String, Long> riskDistribution = new LinkedHashMap<>();
        riskDistribution.put(RiskLevel.LOW_RISK.name(), 0L);
        riskDistribution.put(RiskLevel.ATTENTION.name(), 0L);
        riskDistribution.put(RiskLevel.HIGH_RISK.name(), 0L);

        long promptInjections = 0;
        long outputGuardFallbacks = 0;
        long llmUnavailableFallbacks = 0;
        long totalLatencySum = 0;
        long crossLatencySum = 0;
        long traceCount = 0;

        for (NewsAnalysis analysis : analyses) {
            String level = analysis.score().riskLevel().name();
            riskDistribution.merge(level, 1L, Long::sum);

            AnalysisInsights insights = analysis.insights();
            if (insights == null) {
                continue;
            }
            if (insights.promptInjectionDetected()) {
                promptInjections++;
            }
            if (insights.guardrailFlags() != null) {
                boolean hadOutputFallback = insights.guardrailFlags().stream()
                        .anyMatch(f -> f.startsWith("output:") && !f.equals("output:llm_unavailable_fallback"));
                if (hadOutputFallback) {
                    outputGuardFallbacks++;
                }
                if (insights.guardrailFlags().contains("output:llm_unavailable_fallback")) {
                    llmUnavailableFallbacks++;
                }
            }
            AnalysisTrace trace = insights.trace();
            if (trace != null && trace.totalLatencyMs() > 0) {
                totalLatencySum += trace.totalLatencyMs();
                crossLatencySum += trace.verificationMs();
                traceCount++;
            }
        }

        double avgTotalMs = traceCount == 0 ? 0.0 : round2((double) totalLatencySum / traceCount);
        double avgCrossMs = traceCount == 0 ? 0.0 : round2((double) crossLatencySum / traceCount);

        var kappaSummary = kappaCalculator.calculate(assessments);
        long contested = kappaSummary.contestedCount();
        Double kappa = kappaSummary.cohensKappa() == null ? null : round4(kappaSummary.cohensKappa());

        return new ObservabilitySnapshot(
                analyses.size(),
                totalSources,
                Map.copyOf(riskDistribution),
                promptInjections,
                outputGuardFallbacks,
                llmUnavailableFallbacks,
                avgTotalMs,
                avgCrossMs,
                assessments.size(),
                contested,
                kappa,
                activeAiProvider,
                activeModelName,
                Instant.now()
        );
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
