package com.newstrust.domain.model;

import java.time.Instant;
import java.util.Map;

/**
 * Instantaneo de observabilidade, saude dos guardrails e telemetria cientifica do sistema.
 */
public record ObservabilitySnapshot(
        long totalNewsAnalyses,
        long totalSourceAnalyses,
        Map<String, Long> riskDistribution,
        long promptInjectionDetectedCount,
        long outputGuardFallbackCount,
        long llmUnavailableFallbackCount,
        double averageTotalLatencyMs,
        double averageCrossVerificationLatencyMs,
        long pilotAssessmentsCount,
        long pilotContestedCount,
        Double pilotCohensKappa,
        String activeAiProvider,
        String activeModelName,
        Instant generatedAt
) {
}
