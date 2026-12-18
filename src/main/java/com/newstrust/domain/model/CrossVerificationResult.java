package com.newstrust.domain.model;

import java.util.List;

/**
 * Resultado auditavel do fator V (verificacao cruzada), unindo correspondencias
 * internas relevantes (ja filtradas contra baixa similaridade e autovazamento) e
 * evidencias externas verificadas em allowlist.
 */
public record CrossVerificationResult(
        double score,
        boolean isBaseline,
        List<SimilarNewsMatch> relevantInternalMatches,
        List<ExternalEvidence> externalEvidence,
        List<String> verificationNotes
) {

    public CrossVerificationResult {
        if (score < 0.0 || score > 100.0) {
            throw new IllegalArgumentException("score deve estar entre 0 e 100: " + score);
        }
        relevantInternalMatches = relevantInternalMatches == null ? List.of() : List.copyOf(relevantInternalMatches);
        externalEvidence = externalEvidence == null ? List.of() : List.copyOf(externalEvidence);
        verificationNotes = verificationNotes == null ? List.of() : List.copyOf(verificationNotes);
    }
}
