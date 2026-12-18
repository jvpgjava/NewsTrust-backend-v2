package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.NewsAnalysis;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record NewsContentAnalysisResponse(
        UUID id,
        String title,
        String sourceUrl,
        CredibilityScoreResponse score,
        Instant analyzedAt,
        String contentType,
        List<String> manipulationSignals,
        List<String> qualitySignals,
        List<ExternalEvidenceResponse> externalEvidence,
        List<String> lateralReadingSteps,
        boolean promptInjectionDetected,
        List<String> guardrailFlags,
        String evidenceCoverage,
        AnalysisTraceResponse trace
) {

    public static NewsContentAnalysisResponse from(NewsAnalysis analysis) {
        AnalysisInsights insights = analysis.insights();
        return new NewsContentAnalysisResponse(
                analysis.id(),
                analysis.title(),
                analysis.sourceUrl(),
                CredibilityScoreResponse.from(analysis.score(), analysis.aiGeneratedExplanations()),
                analysis.createdAt(),
                insights.contentType().name(),
                insights.manipulationSignals(),
                insights.qualitySignals(),
                insights.externalEvidence().stream().map(ExternalEvidenceResponse::from).toList(),
                insights.lateralReadingSteps(),
                insights.promptInjectionDetected(),
                insights.guardrailFlags(),
                insights.evidenceCoverage().name(),
                AnalysisTraceResponse.from(insights.trace())
        );
    }
}
