package com.newstrust.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Metadados explicaveis, pedagogicos e de reprodutibilidade produzidos durante a analise:
 * tipo editorial, sinais de manipulacao/qualidade, evidencias externas, passos de leitura
 * lateral, cobertura de evidencias, trace, alegacoes atomicas verificadas, destaques inline
 * (XAI), alerta de anacronismo temporal, margem de incerteza e score recalibrado.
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
        AnalysisTrace trace,
        List<AtomicClaim> atomicClaims,
        List<TextHighlight> highlights,
        String anachronismWarning,
        double uncertaintyMargin,
        Double rebalancedScore
) {

    public static final AnalysisInsights EMPTY = new AnalysisInsights(
            ContentType.UNCLEAR, List.of(), List.of(), List.of(), List.of(),
            false, List.of(), EvidenceCoverage.LIMITED, AnalysisTrace.EMPTY,
            List.of(), List.of(), null, 0.0, null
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
        atomicClaims = atomicClaims == null ? List.of() : List.copyOf(atomicClaims);
        highlights = highlights == null ? List.of() : List.copyOf(highlights);
        anachronismWarning = (anachronismWarning == null || anachronismWarning.isBlank()) ? null : anachronismWarning.trim();
    }

    public AnalysisInsights(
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
        this(contentType, manipulationSignals, qualitySignals, externalEvidence, lateralReadingSteps,
                promptInjectionDetected, guardrailFlags, evidenceCoverage, trace,
                List.of(), List.of(), null, 0.0, null);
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
                promptInjectionDetected, guardrailFlags, EvidenceCoverage.LIMITED, AnalysisTrace.EMPTY,
                List.of(), List.of(), null, 0.0, null);
    }
}
