package com.newstrust.domain.model;

/**
 * Comparacao lado a lado entre duas versoes de uma mesma pauta
 * (ex.: mensagem viral de grupo vs. reportagem jornalistica original).
 */
public record NewsComparisonResult(
        NewsAnalysis left,
        NewsAnalysis right,
        double scoreDelta,
        double reputationDelta,
        double textDelta,
        double verificationDelta,
        double disseminationDelta,
        String summary
) {
}
