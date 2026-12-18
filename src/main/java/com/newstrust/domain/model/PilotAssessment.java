package com.newstrust.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Registro pareado de avaliacao humana (estudo piloto / atividade de sala de aula)
 * vs. classificacao automatizada do NewsTrust (artigo, Secoes 4.2 e 4.3).
 * <p>
 * Permite preservar registros anonimizados com horario de submissao independente
 * antes da exposicao ao score, suportar contestacao fundamentada pelo estudante e
 * calcular concordancia ajustada ao acaso (Kappa de Cohen).
 */
public record PilotAssessment(
        UUID id,
        UUID newsAnalysisId,
        String sessionCode,
        RiskLevel humanJudgment,
        String humanJustification,
        RiskLevel systemRiskLevel,
        double systemScore,
        boolean contested,
        String contestationReason,
        Instant humanSubmittedAt,
        Instant createdAt
) {

    public PilotAssessment {
        Objects.requireNonNull(id, "id nao pode ser nulo");
        Objects.requireNonNull(newsAnalysisId, "newsAnalysisId nao pode ser nulo");
        Objects.requireNonNull(humanJudgment, "humanJudgment nao pode ser nulo");
        Objects.requireNonNull(systemRiskLevel, "systemRiskLevel nao pode ser nulo");
        Objects.requireNonNull(humanSubmittedAt, "humanSubmittedAt nao pode ser nulo");
        Objects.requireNonNull(createdAt, "createdAt nao pode ser nulo");
        sessionCode = (sessionCode == null || sessionCode.isBlank()) ? "geral" : sessionCode.trim();
        humanJustification = humanJustification == null ? "" : humanJustification.trim();
        contestationReason = contestationReason == null ? "" : contestationReason.trim();
    }

    public boolean agreed() {
        return humanJudgment == systemRiskLevel;
    }

    public PilotAssessment withContestation(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Informe o motivo da contestacao");
        }
        return new PilotAssessment(
                id, newsAnalysisId, sessionCode, humanJudgment, humanJustification,
                systemRiskLevel, systemScore, true, reason.trim(), humanSubmittedAt, createdAt
        );
    }
}
