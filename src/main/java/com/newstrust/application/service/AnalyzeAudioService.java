package com.newstrust.application.service;

import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.ExtractedAudioClaim;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.port.in.AnalyzeAudioUseCase;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.out.AudioClaimExtractorPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

@Service
public class AnalyzeAudioService implements AnalyzeAudioUseCase {

    public static final int MAX_AUDIO_BYTES = 10 * 1024 * 1024; // 10 MB

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "audio/ogg", "audio/mpeg", "audio/mp3", "audio/wav", "audio/x-wav",
            "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/webm", "audio/aac", "application/ogg"
    );

    private final AudioClaimExtractorPort audioExtractor;
    private final AnalyzeNewsContentUseCase analyzeNewsContentUseCase;
    private final NewsAnalysisRepositoryPort newsAnalysisRepository;

    public AnalyzeAudioService(AudioClaimExtractorPort audioExtractor,
                               AnalyzeNewsContentUseCase analyzeNewsContentUseCase,
                               NewsAnalysisRepositoryPort newsAnalysisRepository) {
        this.audioExtractor = audioExtractor;
        this.analyzeNewsContentUseCase = analyzeNewsContentUseCase;
        this.newsAnalysisRepository = newsAnalysisRepository;
    }

    @Override
    public NewsAnalysis analyzeAudio(byte[] audioBytes, String mimeType, String sourceUrl, String scoringProfile) {
        String normalizedMime = validateAndNormalize(audioBytes, mimeType);
        ExtractedAudioClaim extracted = audioExtractor.extractFromAudio(audioBytes, normalizedMime);

        NewsContentSubmission submission = new NewsContentSubmission(
                extracted.title(),
                extracted.transcript(),
                sourceUrl,
                scoringProfile
        );

        NewsAnalysis analysis = analyzeNewsContentUseCase.analyze(submission);
        if (extracted.audioSignals().isEmpty()) {
            return analysis;
        }

        Set<String> mergedSignals = new LinkedHashSet<>(analysis.insights().manipulationSignals());
        mergedSignals.addAll(extracted.audioSignals());

        AnalysisInsights orig = analysis.insights();
        AnalysisInsights enriched = new AnalysisInsights(
                orig.contentType(),
                new ArrayList<>(mergedSignals),
                orig.qualitySignals(),
                orig.externalEvidence(),
                orig.lateralReadingSteps(),
                orig.promptInjectionDetected(),
                orig.guardrailFlags(),
                orig.evidenceCoverage(),
                orig.trace(),
                orig.atomicClaims(),
                orig.highlights(),
                orig.anachronismWarning(),
                orig.uncertaintyMargin(),
                orig.rebalancedScore()
        );

        NewsAnalysis updated = new NewsAnalysis(
                analysis.id(),
                analysis.title(),
                analysis.content(),
                analysis.sourceUrl(),
                analysis.embedding(),
                analysis.score(),
                analysis.aiGeneratedExplanations(),
                analysis.createdAt(),
                enriched
        );
        return newsAnalysisRepository.save(updated);
    }

    private static String validateAndNormalize(byte[] audioBytes, String mimeType) {
        if (audioBytes == null || audioBytes.length == 0) {
            throw new IllegalArgumentException("Envie um arquivo de audio nao vazio para analise.");
        }
        if (audioBytes.length > MAX_AUDIO_BYTES) {
            throw new IllegalArgumentException("Audio excede o limite maximo permitido de 10 MB.");
        }
        String raw = mimeType == null ? "" : mimeType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_MIME_TYPES.contains(raw)) {
            throw new IllegalArgumentException("Formato de audio nao suportado. Use OGG (WhatsApp), MP3, WAV, M4A ou WEBM.");
        }
        if ("application/ogg".equals(raw)) {
            return "audio/ogg";
        }
        if ("audio/mp3".equals(raw)) {
            return "audio/mpeg";
        }
        if ("audio/x-wav".equals(raw)) {
            return "audio/wav";
        }
        if ("audio/m4a".equals(raw) || "audio/x-m4a".equals(raw)) {
            return "audio/mp4";
        }
        return raw;
    }
}
