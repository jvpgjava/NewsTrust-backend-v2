package com.newstrust.application.service;

import com.newstrust.domain.model.AnalysisInsights;
import com.newstrust.domain.model.ExtractedImageClaim;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.port.in.AnalyzeImageUseCase;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.out.MultimodalClaimExtractorPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.service.MediaProvenanceInspector;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Orquestra a analise multimodal: valida tipo MIME e tamanho da imagem, inspeciona
 * metadados C2PA / sinais de midia sintetica, extrai o texto e sinais visuais via
 * modelo multimodal e executa todo o pipeline deterministico R/T/V/D com guardrails.
 */
@Service
public class AnalyzeImageService implements AnalyzeImageUseCase {

    public static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024; // 5 MB
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of("image/png", "image/jpeg", "image/webp");

    private final MultimodalClaimExtractorPort multimodalExtractor;
    private final AnalyzeNewsContentUseCase analyzeNewsContentUseCase;
    private final NewsAnalysisRepositoryPort newsAnalysisRepository;
    private final MediaProvenanceInspector provenanceInspector;

    public AnalyzeImageService(MultimodalClaimExtractorPort multimodalExtractor,
                               AnalyzeNewsContentUseCase analyzeNewsContentUseCase,
                               NewsAnalysisRepositoryPort newsAnalysisRepository) {
        this.multimodalExtractor = multimodalExtractor;
        this.analyzeNewsContentUseCase = analyzeNewsContentUseCase;
        this.newsAnalysisRepository = newsAnalysisRepository;
        this.provenanceInspector = new MediaProvenanceInspector();
    }

    @Override
    public NewsAnalysis analyzeImage(byte[] imageBytes, String mimeType, String sourceUrl, String scoringProfile) {
        validateImage(imageBytes, mimeType);
        String normalizedMime = mimeType.trim().toLowerCase(Locale.ROOT);

        MediaProvenanceInspector.ProvenanceReport provenance = provenanceInspector.inspect(imageBytes);
        ExtractedImageClaim extracted = multimodalExtractor.extractFromImage(imageBytes, normalizedMime);
        NewsContentSubmission submission = new NewsContentSubmission(
                extracted.title(),
                extracted.content(),
                sourceUrl,
                scoringProfile
        );

        NewsAnalysis analysis = analyzeNewsContentUseCase.analyze(submission);
        if (extracted.visualSignals().isEmpty()
                && provenance.warnings().isEmpty()
                && provenance.positiveSignals().isEmpty()) {
            return analysis;
        }

        // Mescla sinais visuais detectados no print + metadados C2PA / midia sintetica
        Set<String> mergedSignals = new LinkedHashSet<>(analysis.insights().manipulationSignals());
        mergedSignals.addAll(extracted.visualSignals());
        mergedSignals.addAll(provenance.warnings());

        Set<String> mergedQuality = new LinkedHashSet<>(analysis.insights().qualitySignals());
        mergedQuality.addAll(provenance.positiveSignals());

        AnalysisInsights original = analysis.insights();
        AnalysisInsights enrichedInsights = new AnalysisInsights(
                original.contentType(),
                new ArrayList<>(mergedSignals),
                new ArrayList<>(mergedQuality),
                original.externalEvidence(),
                original.lateralReadingSteps(),
                original.promptInjectionDetected(),
                original.guardrailFlags(),
                original.evidenceCoverage(),
                original.trace(),
                original.atomicClaims(),
                original.highlights(),
                original.anachronismWarning(),
                original.uncertaintyMargin(),
                original.rebalancedScore()
        );

        NewsAnalysis enriched = new NewsAnalysis(
                analysis.id(),
                analysis.title(),
                analysis.content(),
                analysis.sourceUrl(),
                analysis.embedding(),
                analysis.score(),
                analysis.aiGeneratedExplanations(),
                analysis.createdAt(),
                enrichedInsights
        );
        return newsAnalysisRepository.save(enriched);
    }

    private static void validateImage(byte[] imageBytes, String mimeType) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new IllegalArgumentException("Envie uma imagem nao vazia para analise.");
        }
        if (imageBytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("Imagem excede o limite maximo permitido de 5 MB.");
        }
        String normalized = mimeType == null ? "" : mimeType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_MIME_TYPES.contains(normalized)) {
            throw new IllegalArgumentException("Formato de imagem nao suportado. Use PNG, JPEG ou WEBP.");
        }
    }
}
