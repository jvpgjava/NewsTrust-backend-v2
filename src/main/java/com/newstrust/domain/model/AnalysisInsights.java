package com.newstrust.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Metadados explicaveis e pedagogicos produzidos durante a analise de conteudo:
 * tipo editorial (fato/opiniao/satira), sinais de manipulacao (teoria da inoculacao),
 * sinais positivos de qualidade jornalistica, evidencias externas verificadas em
 * allowlist, passos praticos de leitura lateral e auditoria de guardrails.
 */
public record AnalysisInsights(
        ContentType contentType,
        List<String> manipulationSignals,
        List<String> qualitySignals,
        List<ExternalEvidence> externalEvidence,
        List<String> lateralReadingSteps,
        boolean promptInjectionDetected,
        List<String> guardrailFlags
) {

    public static final AnalysisInsights EMPTY = new AnalysisInsights(
            ContentType.UNCLEAR, List.of(), List.of(), List.of(), List.of(), false, List.of()
    );

    public AnalysisInsights {
        Objects.requireNonNull(contentType, "contentType nao pode ser nulo");
        manipulationSignals = manipulationSignals == null ? List.of() : List.copyOf(manipulationSignals);
        qualitySignals = qualitySignals == null ? List.of() : List.copyOf(qualitySignals);
        externalEvidence = externalEvidence == null ? List.of() : List.copyOf(externalEvidence);
        lateralReadingSteps = lateralReadingSteps == null ? List.of() : List.copyOf(lateralReadingSteps);
        guardrailFlags = guardrailFlags == null ? List.of() : List.copyOf(guardrailFlags);
    }
}
