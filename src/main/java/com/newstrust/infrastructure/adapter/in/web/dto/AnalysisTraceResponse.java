package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.AnalysisTrace;

public record AnalysisTraceResponse(
        String scoringProfile,
        String modelName,
        double temperature,
        String promptVersion,
        long totalLatencyMs,
        long reputationMs,
        long textMs,
        long verificationMs,
        long explanationMs
) {

    public static AnalysisTraceResponse from(AnalysisTrace trace) {
        return new AnalysisTraceResponse(
                trace.scoringProfile(),
                trace.modelName(),
                trace.temperature(),
                trace.promptVersion(),
                trace.totalLatencyMs(),
                trace.reputationMs(),
                trace.textMs(),
                trace.verificationMs(),
                trace.explanationMs()
        );
    }
}
