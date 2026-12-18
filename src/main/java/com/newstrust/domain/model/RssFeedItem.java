package com.newstrust.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Item recuperado de feed RSS oficial de veiculos confiaveis ou agencias de checagem
 * para enriquecer continuamente a memoria semantica (RAG) do NewsTrust.
 */
public record RssFeedItem(
        String title,
        String summary,
        String url,
        String sourceDomain,
        boolean factCheckingAgency,
        Instant publishedAt
) {

    public RssFeedItem {
        Objects.requireNonNull(title, "title nao pode ser nulo");
        Objects.requireNonNull(url, "url nao pode ser nula");
        Objects.requireNonNull(sourceDomain, "sourceDomain nao pode ser nulo");
        summary = summary == null ? "" : summary;
        publishedAt = publishedAt == null ? Instant.now() : publishedAt;
    }
}
