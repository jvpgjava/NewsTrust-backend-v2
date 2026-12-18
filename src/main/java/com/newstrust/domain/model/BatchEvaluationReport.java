package com.newstrust.domain.model;

import java.util.List;

/**
 * Relatorio consolidado de avaliacao em lote (sala de aula / pesquisa), calculando
 * matriz de confusao, acuracia, precisao, recall e F1 (Falsa, Confiavel e Macro)
 * seguindo a regra binaria da Secao 3.4 do artigo (S >= 70 confiavel; S < 70 nao confiavel).
 */
public record BatchEvaluationReport(
        List<ItemOutcome> items,
        int totalCount,
        int labeledCount,
        Double accuracy,
        Double precisionFalse,
        Double recallFalse,
        Double f1False,
        Double precisionReliable,
        Double recallReliable,
        Double f1Reliable,
        Double macroF1,
        int tpFalse,
        int fnFalse,
        int tpReliable,
        int fnReliable
) {

    public record ItemOutcome(
            NewsAnalysis analysis,
            Boolean expectedReliable,
            boolean predictedReliable,
            Boolean matchedExpected
    ) {
    }
}
