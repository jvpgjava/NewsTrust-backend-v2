package com.newstrust.domain.port.in;

import com.newstrust.domain.model.NewsAnalysis;

/**
 * Caso de uso para verificacao multimodal de prints de WhatsApp ou posts de redes sociais.
 */
public interface AnalyzeImageUseCase {

    NewsAnalysis analyzeImage(byte[] imageBytes, String mimeType, String sourceUrl, String scoringProfile);
}
