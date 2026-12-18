package com.newstrust.domain.model;

import java.util.Map;

/**
 * Metricas agregadas de concordancia entre julgamentos humanos e faixas de risco do
 * NewsTrust (artigo, Secao 4.2), incluindo tabela de contingencia 3x3 e Kappa de Cohen.
 */
public record PilotKappaSummary(
        long totalAssessments,
        long agreedCount,
        double observedAgreement,
        double expectedAgreement,
        Double cohensKappa,
        long contestedCount,
        Map<String, Map<String, Long>> contingencyMatrix
) {
}
