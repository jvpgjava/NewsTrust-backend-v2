package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.ExternalEvidence;

public record ExternalEvidenceResponse(
        String title,
        String url,
        String domain,
        String snippet,
        boolean factCheckingAgency,
        String stance
) {

    public static ExternalEvidenceResponse from(ExternalEvidence evidence) {
        return new ExternalEvidenceResponse(
                evidence.title(),
                evidence.url(),
                evidence.domain(),
                evidence.snippet(),
                evidence.factCheckingAgency(),
                evidence.stance().name()
        );
    }
}
