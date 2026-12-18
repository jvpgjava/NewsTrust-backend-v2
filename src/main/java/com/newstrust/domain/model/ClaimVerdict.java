package com.newstrust.domain.model;

/**
 * Veredito individual para cada alegacao atomica extraida do texto (padrao SAFE / FactScore).
 */
public enum ClaimVerdict {
    SUPPORTED,
    REFUTED,
    DISPUTED,
    UNVERIFIED,
    OPINION_ONLY
}
