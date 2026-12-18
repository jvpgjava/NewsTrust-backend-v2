package com.newstrust.domain.model;

import java.util.Objects;

/**
 * Evidencia externa recuperada de fontes em allowlist (agencias de checagem e
 * veiculos jornalisticos consolidados) para compor o fator V (verificacao cruzada)
 * e apoiar a leitura lateral do usuario (artigo, Secoes 2.1 e 3.2).
 */
public record ExternalEvidence(
        String title,
        String url,
        String domain,
        String snippet,
        boolean factCheckingAgency,
        EvidenceStance stance
) {

    public ExternalEvidence {
        Objects.requireNonNull(title, "title nao pode ser nulo");
        Objects.requireNonNull(url, "url nao pode ser nulo");
        Objects.requireNonNull(domain, "domain nao pode ser nulo");
        snippet = snippet == null ? "" : snippet;
        Objects.requireNonNull(stance, "stance nao pode ser nulo");
    }
}
