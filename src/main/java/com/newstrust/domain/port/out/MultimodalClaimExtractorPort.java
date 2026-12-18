package com.newstrust.domain.port.out;

import com.newstrust.domain.model.ExtractedImageClaim;

/**
 * Porta de saida para extracao multimodal (OCR + identificacao de alegacao e sinais
 * visuais de manipulacao/corrente) a partir de imagens e prints de redes sociais.
 */
public interface MultimodalClaimExtractorPort {

    ExtractedImageClaim extractFromImage(byte[] imageBytes, String mimeType);
}
