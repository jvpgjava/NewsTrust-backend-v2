package com.newstrust.domain.model;

import java.util.List;

/**
 * Alegacao e sinais visuais extraidos de uma captura de tela (WhatsApp, redes sociais,
 * manchete impressa) pela analise multimodal.
 */
public record ExtractedImageClaim(
        String title,
        String content,
        List<String> visualSignals
) {

    public ExtractedImageClaim {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel extrair um titulo legivel da imagem.");
        }
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel extrair texto ou alegacao verificavel da imagem.");
        }
        visualSignals = visualSignals == null ? List.of() : List.copyOf(visualSignals);
    }
}
