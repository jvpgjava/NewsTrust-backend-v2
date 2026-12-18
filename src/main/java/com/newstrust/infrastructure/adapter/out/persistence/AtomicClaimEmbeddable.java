package com.newstrust.infrastructure.adapter.out.persistence;

import com.newstrust.domain.model.AtomicClaim;
import com.newstrust.domain.model.ClaimVerdict;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public class AtomicClaimEmbeddable {

    @Column(name = "claim", nullable = false, columnDefinition = "TEXT")
    private String claim;

    @Column(name = "verifiable", nullable = false)
    private boolean verifiable;

    @Enumerated(EnumType.STRING)
    @Column(name = "verdict", nullable = false, length = 30)
    private ClaimVerdict verdict;

    @Column(name = "evidence_summary", nullable = false, columnDefinition = "TEXT")
    private String evidenceSummary;

    @Column(name = "source_url", nullable = false, columnDefinition = "TEXT")
    private String sourceUrl;

    @Column(name = "source_domain", nullable = false, length = 255)
    private String sourceDomain;

    protected AtomicClaimEmbeddable() {
        // JPA
    }

    public static AtomicClaimEmbeddable fromDomain(AtomicClaim c) {
        AtomicClaimEmbeddable e = new AtomicClaimEmbeddable();
        e.claim = c.claim();
        e.verifiable = c.verifiable();
        e.verdict = c.verdict();
        e.evidenceSummary = c.evidenceSummary();
        e.sourceUrl = c.sourceUrl();
        e.sourceDomain = c.sourceDomain();
        return e;
    }

    public AtomicClaim toDomain() {
        return new AtomicClaim(claim, verifiable, verdict, evidenceSummary, sourceUrl, sourceDomain);
    }
}
