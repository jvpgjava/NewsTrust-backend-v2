package com.newstrust.domain.model;

/**
 * Grau de cobertura de evidencias efetivamente disponiveis na analise
 * (endereca a limitacao de baselines neutros da Secao 4.4 do artigo):
 * - HIGH: reputacao da fonte (R) informada + verificacao cruzada (V) com evidencia real;
 * - MODERATE: consistencia textual (T) + pelo menos um entre R ou V com evidencia real;
 * - LIMITED: apenas consistencia textual (T) ativa (R e V em baseline neutro 50/100).
 */
public enum EvidenceCoverage {
    HIGH,
    MODERATE,
    LIMITED;

    public static EvidenceCoverage evaluate(boolean hasSourceEvidence, boolean hasCrossVerificationEvidence) {
        if (hasSourceEvidence && hasCrossVerificationEvidence) {
            return HIGH;
        }
        if (hasSourceEvidence || hasCrossVerificationEvidence) {
            return MODERATE;
        }
        return LIMITED;
    }
}
