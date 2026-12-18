package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.ObservabilitySnapshot;

import java.time.Instant;
import java.util.Map;

public record ObservabilityResponse(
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
    public static ObservabilityResponse fromDomain(ObservabilitySnapshot s) {
        return new ObservabilityResponse(
                s.totalNewsAnalyses(),
                s.totalSourceAnalyses(),
                s.riskDistribution(),
                s.promptInjectionDetectedCount(),
                s.outputGuardFallbackCount(),
                s.llmUnavailableFallbackCount(),
                s.averageTotalLatencyMs(),
                s.averageCrossVerificationLatencyMs(),
                s.pilotAssessmentsCount(),
                s.pilotContestedCount(),
                s.pilotCohensKappa(),
                s.activeAiProvider(),
                s.activeModelName(),
                s.generatedAt()
        );
    }
}
