package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.AtomicClaim;

public record AtomicClaimResponse(
        String claim,
        boolean verifiable,
        String verdict,
        String evidenceSummary,
        String sourceUrl,
        String sourceDomain
) {

    public static AtomicClaimResponse from(AtomicClaim c) {
        return new AtomicClaimResponse(
                c.claim(),
                c.verifiable(),
                c.verdict().name(),
                c.evidenceSummary(),
                c.sourceUrl(),
                c.sourceDomain()
        );
    }
}
