package com.newstrust.domain.model;

import java.util.Objects;

/**
 * Alegacao atomica verificavel decomposta da noticia, com veredito individual e
 * evidencia associada (permite identificar meias-verdades onde apenas 1 trecho e falso).
 */
public record AtomicClaim(
        String claim,
        boolean verifiable,
        ClaimVerdict verdict,
        String evidenceSummary,
        String sourceUrl,
        String sourceDomain
) {

    public AtomicClaim {
        Objects.requireNonNull(claim, "claim nao pode ser nulo");
        Objects.requireNonNull(verdict, "verdict nao pode ser nulo");
        evidenceSummary = evidenceSummary == null ? "" : evidenceSummary;
        sourceUrl = sourceUrl == null ? "" : sourceUrl;
        sourceDomain = sourceDomain == null ? "" : sourceDomain;
    }
}
