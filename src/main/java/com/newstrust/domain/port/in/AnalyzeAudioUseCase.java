package com.newstrust.domain.port.in;

import com.newstrust.domain.model.NewsAnalysis;

/**
 * Caso de uso para verificacao de audios encaminhados (WhatsApp/Telegram):
 * transcreve via Gemini Multimodal com guardrails e executa o pipeline completo R/T/V/D.
 */
public interface AnalyzeAudioUseCase {

    NewsAnalysis analyzeAudio(byte[] audioBytes, String mimeType, String sourceUrl, String scoringProfile);
}
