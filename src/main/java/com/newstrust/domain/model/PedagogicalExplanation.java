package com.newstrust.domain.model;

import java.util.List;

/**
 * Saida explicativa e pedagogica ja validada pela guarda de saida:
 * explicacoes em linguagem natural, passos concretos de leitura lateral
 * (Wineburg & McGrew, Secao 2.1 do artigo) e flags de auditoria da guarda.
 */
public record PedagogicalExplanation(
        List<String> explanations,
        List<String> lateralReadingSteps,
        List<String> outputGuardFlags
) {

    public PedagogicalExplanation {
        explanations = explanations == null ? List.of() : List.copyOf(explanations);
        lateralReadingSteps = lateralReadingSteps == null ? List.of() : List.copyOf(lateralReadingSteps);
        outputGuardFlags = outputGuardFlags == null ? List.of() : List.copyOf(outputGuardFlags);
    }
}
