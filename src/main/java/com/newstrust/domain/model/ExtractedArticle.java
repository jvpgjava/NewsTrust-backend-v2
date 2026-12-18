package com.newstrust.domain.model;

import java.util.Objects;

/**
 * Artigo jornalístico extraído de uma URL pública pelo extrator protegido contra SSRF.
 */
public record ExtractedArticle(
        String url,
        String domain,
        String title,
        String content,
        String author,
        String publishedAt
) {

    public ExtractedArticle {
        Objects.requireNonNull(url, "url nao pode ser nula");
        Objects.requireNonNull(domain, "domain nao pode ser nulo");
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel extrair o titulo do artigo");
        }
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel extrair conteudo textual suficiente do artigo");
        }
    }
}
