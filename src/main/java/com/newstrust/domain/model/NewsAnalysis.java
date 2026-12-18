package com.newstrust.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Resultado persistido da analise de uma noticia: o conteudo original, seu embedding
 * (para futuras buscas RAG), o score deterministico e auditavel, explicacoes textuais
 * validadas pela guarda de saida e os insights pedagogicos (tipo de conteudo, sinais
 * de manipulacao, evidencias externas, leitura lateral e auditoria de guardrails).
 */
public record NewsAnalysis(
        UUID id,
        String title,
        String content,
        String sourceUrl,
        Embedding embedding,
        CredibilityScore score,
        List<String> aiGeneratedExplanations,
        Instant createdAt,
        AnalysisInsights insights
) {

    public NewsAnalysis {
        Objects.requireNonNull(title, "title nao pode ser nulo");
        Objects.requireNonNull(content, "content nao pode ser nulo");
        Objects.requireNonNull(embedding, "embedding nao pode ser nulo");
        Objects.requireNonNull(score, "score nao pode ser nulo");
        Objects.requireNonNull(createdAt, "createdAt nao pode ser nulo");
        aiGeneratedExplanations = aiGeneratedExplanations == null ? List.of() : List.copyOf(aiGeneratedExplanations);
        insights = insights == null ? AnalysisInsights.EMPTY : insights;
    }

    public NewsAnalysis(
            UUID id,
            String title,
            String content,
            String sourceUrl,
            Embedding embedding,
            CredibilityScore score,
            List<String> aiGeneratedExplanations,
            Instant createdAt
    ) {
        this(id, title, content, sourceUrl, embedding, score, aiGeneratedExplanations, createdAt, AnalysisInsights.EMPTY);
    }
}
