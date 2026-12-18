package com.newstrust.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Metadados explicaveis, pedagogicos e de reprodutibilidade produzidos durante a analise
 * de conteudo: tipo editorial, sinais de manipulacao (inoculacao), sinais de qualidade,
 * evidencias externas verificadas, passos de leitura lateral, grau de cobertura de evidencias,
 * auditoria de guardrails e trace de execucao.
 */
public record AnalysisInsights(
        ContentType contentType,
        List<String> manipulationSignals,
        List<String> qualitySignals,
        List<ExternalEvidence> externalEvidence,
        List<String> lateralReadingSteps,
        boolean promptInjectionDetected,
        List<String> guardrailFlags,
        EvidenceCoverage evidenceCoverage,
        AnalysisTrace trace
) {

    public static final AnalysisInsights EMPTY = new AnalysisInsights(
            ContentType.UNCLEAR, List.of(), List.of(), List.of(), List.of(),
            false, List.of(), EvidenceCoverage.LIMITED, AnalysisTrace.EMPTY
    );

    public AnalysisInsights {
        Objects.requireNonNull(contentType, "contentType nao pode ser nulo");
        manipulationSignals = manipulationSignals == null ? List.of() : List.copyOf(manipulationSignals);
        qualitySignals = qualitySignals == null ? List.of() : List.copyOf(qualitySignals);
        externalEvidence = externalEvidence == null ? List.of() : List.copyOf(externalEvidence);
        lateralReadingSteps = lateralReadingSteps == null ? List.of() : List.copyOf(lateralReadingSteps);
        guardrailFlags = guardrailFlags == null ? List.of() : List.copyOf(guardrailFlags);
        evidenceCoverage = evidenceCoverage == null ? EvidenceCoverage.LIMITED : evidenceCoverage;
        trace = trace == null ? AnalysisTrace.EMPTY : trace;
    }

    public AnalysisInsights(
            ContentType contentType,
            List<String> manipulationSignals,
            List<String> qualitySignals,
            List<ExternalEvidence> externalEvidence,
            List<String> lateralReadingSteps,
            boolean promptInjectionDetected,
            List<String> guardrailFlags
    ) {
        this(contentType, manipulationSignals, qualitySignals, externalEvidence, lateralReadingSteps,
                promptInjectionDetected, guardrailFlags, EvidenceCoverage.LIMITED, AnalysisTrace.EMPTY);
    }
}
