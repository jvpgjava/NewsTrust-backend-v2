package com.newstrust.domain.model;

/**
 * Entrada do caso de uso de analise de conteudo: titulo + corpo de uma noticia,
 * URL de origem opcional e perfil de pesos opcional (default, election, public-health).
 */
public record NewsContentSubmission(String title, String content, String sourceUrl, String scoringProfile) {

    public NewsContentSubmission {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title nao pode ser vazio");
        }
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("content nao pode ser vazio");
        }
        scoringProfile = (scoringProfile == null || scoringProfile.isBlank()) ? null : scoringProfile.trim();
    }

    public NewsContentSubmission(String title, String content, String sourceUrl) {
        this(title, content, sourceUrl, null);
    }

    public boolean hasSourceUrl() {
        return sourceUrl != null && !sourceUrl.isBlank();
    }
}
