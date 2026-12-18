package com.newstrust.infrastructure.adapter.out.persistence;

import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public class ExternalEvidenceEmbeddable {

    @Column(name = "title", nullable = false, columnDefinition = "TEXT")
    private String title;

    @Column(name = "url", nullable = false, columnDefinition = "TEXT")
    private String url;

    @Column(name = "domain", nullable = false, length = 255)
    private String domain;

    @Column(name = "snippet", nullable = false, columnDefinition = "TEXT")
    private String snippet;

    @Column(name = "fact_checking_agency", nullable = false)
    private boolean factCheckingAgency;

    @Enumerated(EnumType.STRING)
    @Column(name = "stance", nullable = false, length = 30)
    private EvidenceStance stance;

    protected ExternalEvidenceEmbeddable() {
        // JPA
    }

    public static ExternalEvidenceEmbeddable fromDomain(ExternalEvidence evidence) {
        ExternalEvidenceEmbeddable e = new ExternalEvidenceEmbeddable();
        e.title = evidence.title();
        e.url = evidence.url();
        e.domain = evidence.domain();
        e.snippet = evidence.snippet();
        e.factCheckingAgency = evidence.factCheckingAgency();
        e.stance = evidence.stance();
        return e;
    }

    public ExternalEvidence toDomain() {
        return new ExternalEvidence(title, url, domain, snippet, factCheckingAgency, stance);
    }
}
