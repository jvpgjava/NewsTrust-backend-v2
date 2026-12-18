package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.PilotKappaSummary;
import com.newstrust.domain.model.RiskLevel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class PilotDtos {

    private PilotDtos() {
    }

    public record PilotAssessmentRequest(
            @NotNull(message = "newsAnalysisId e obrigatorio") UUID newsAnalysisId,
            String sessionCode,
            @NotNull(message = "humanJudgment e obrigatorio") RiskLevel humanJudgment,
            String humanJustification,
            Instant humanSubmittedAt
    ) {
    }

    public record PilotContestationRequest(
            @NotBlank(message = "contestationReason e obrigatorio") String contestationReason
    ) {
    }

    public record PilotAssessmentResponse(
            UUID id,
            UUID newsAnalysisId,
            String sessionCode,
            String humanJudgment,
            String humanJustification,
            String systemRiskLevel,
            double systemScore,
            boolean agreed,
            boolean contested,
            String contestationReason,
            Instant humanSubmittedAt,
            Instant createdAt
    ) {
        public static PilotAssessmentResponse from(PilotAssessment a) {
            return new PilotAssessmentResponse(
                    a.id(), a.newsAnalysisId(), a.sessionCode(),
                    a.humanJudgment().name(), a.humanJustification(),
                    a.systemRiskLevel().name(), a.systemScore(),
                    a.agreed(), a.contested(), a.contestationReason(),
                    a.humanSubmittedAt(), a.createdAt()
            );
        }
    }

    public record PilotMetricsResponse(
            long totalAssessments,
            long agreedCount,
            double observedAgreement,
            double expectedAgreement,
            Double cohensKappa,
            long contestedCount,
            Map<String, Map<String, Long>> contingencyMatrix
    ) {
        public static PilotMetricsResponse from(PilotKappaSummary s) {
            return new PilotMetricsResponse(
                    s.totalAssessments(), s.agreedCount(),
                    s.observedAgreement(), s.expectedAgreement(),
                    s.cohensKappa(), s.contestedCount(),
                    s.contingencyMatrix()
            );
        }
    }
}
