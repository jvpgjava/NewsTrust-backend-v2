package com.newstrust.domain.port.in;

import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.PilotKappaSummary;
import com.newstrust.domain.model.RiskLevel;

import java.time.Instant;
import java.util.UUID;

/**
 * Casos de uso do modo educacional / estudo piloto controlado (Secoes 4.2 e 4.3 do artigo):
 * registro independente de julgamento humano, contestacao do score, calculo de Kappa de Cohen
 * e exportacao anonimizada em CSV.
 */
public interface ManagePilotAssessmentUseCase {

    PilotAssessment recordJudgment(
            UUID newsAnalysisId,
            String sessionCode,
            RiskLevel humanJudgment,
            String humanJustification,
            Instant humanSubmittedAt
    );

    PilotAssessment contest(UUID assessmentId, String contestationReason);

    PilotKappaSummary computeMetrics(String sessionCode);

    String exportAnonymizedCsv(String sessionCode);
}
