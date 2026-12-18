package com.newstrust.infrastructure.adapter.out.ai.provider;

import com.newstrust.domain.guardrail.SafeText;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Modelo de embeddings local, deterministico e sem dependencia de rede (768 dimensoes,
 * L2-normalizado) baseado em feature hashing com sinal de unigramas, bigramas de palavras
 * e n-gramas de caracteres (3 e 4 caracteres).
 * <p>
 * Permite rodar o NewsTrust completo com pgvector VECTOR(768) junto a qualquer LLM
 * OpenAI-compatible (ou totalmente offline), mantendo agrupamento semantico real em
 * portugues, espanhol e ingles.
 */
public class LocalFeatureHashingEmbeddingModel implements EmbeddingModel {

    private static final Set<String> STOPWORDS = Set.of(
            "a", "o", "as", "os", "de", "da", "do", "das", "dos", "e", "em", "no", "na", "nos", "nas",
            "um", "uma", "uns", "umas", "para", "por", "com", "sem", "que", "se", "ao", "aos", "ou",
            "foi", "sao", "ser", "esta", "este", "isso", "mais", "como", "mas", "nao", "pelo", "pela",
            "the", "and", "for", "that", "this", "with", "from", "are", "was", "were", "have", "has",
            "el", "la", "los", "las", "del", "con", "una", "uno", "son"
    );

    private final int dimensions;

    public LocalFeatureHashingEmbeddingModel(int dimensions) {
        if (dimensions <= 0) {
            throw new IllegalArgumentException("Dimensao do embedding deve ser positiva.");
        }
        this.dimensions = dimensions;
    }

    @Override
    public Response<List<Embedding>> embedAll(List<TextSegment> textSegments) {
        List<Embedding> embeddings = new ArrayList<>(textSegments.size());
        for (TextSegment segment : textSegments) {
            embeddings.add(Embedding.from(encode(segment == null ? "" : segment.text())));
        }
        return Response.from(embeddings);
    }

    @Override
    public int dimension() {
        return dimensions;
    }

    public float[] encode(String text) {
        float[] vector = new float[dimensions];
        String normalized = SafeText.normalizeForMatching(text == null ? "" : text);
        if (normalized.isBlank()) {
            vector[0] = 1.0f;
            return vector;
        }

        String[] rawTokens = normalized.split("[^\\p{L}\\p{N}]+");
        List<String> tokens = new ArrayList<>();
        for (String token : rawTokens) {
            if (token.length() >= 2 && !STOPWORDS.contains(token)) {
                tokens.add(token);
            }
        }
        if (tokens.isEmpty()) {
            for (String token : rawTokens) {
                if (!token.isBlank()) {
                    tokens.add(token);
                }
            }
        }

        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            // Unigrama de palavra (peso maior para termos tematicos)
            addFeature(vector, "w:" + token, 2.2f);

            // Bigrama de palavras adjacentes (captura entidades compostas e frases-chave)
            if (i + 1 < tokens.size()) {
                addFeature(vector, "b:" + token + "_" + tokens.get(i + 1), 1.6f);
            }

            // N-gramas de caracteres (captura radicais, flexoes e cognatos PT/ES/EN)
            if (token.length() >= 4) {
                String padded = "#" + token + "#";
                for (int c = 0; c <= padded.length() - 3; c++) {
                    addFeature(vector, "c3:" + padded.substring(c, c + 3), 0.45f);
                }
                for (int c = 0; c <= padded.length() - 4; c++) {
                    addFeature(vector, "c4:" + padded.substring(c, c + 4), 0.55f);
                }
            }
        }

        normalizeL2(vector);
        return vector;
    }

    private void addFeature(float[] vector, String feature, float weight) {
        long h1 = fnv1a64(feature, 0xcbf29ce484222325L);
        long h2 = fnv1a64(feature, 0x84222325cbf29ce4L);
        int bucket = (int) (Long.remainderUnsigned(h1, dimensions));
        float sign = ((h2 & 1L) == 0L) ? 1.0f : -1.0f;
        vector[bucket] += sign * weight;
    }

    private static long fnv1a64(String input, long seed) {
        long hash = seed;
        for (int i = 0; i < input.length(); i++) {
            hash ^= input.charAt(i);
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    private static void normalizeL2(float[] vector) {
        double sumSq = 0.0;
        for (float v : vector) {
            sumSq += (double) v * v;
        }
        if (sumSq <= 1e-12) {
            vector[0] = 1.0f;
            return;
        }
        float invNorm = (float) (1.0 / Math.sqrt(sumSq));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= invNorm;
        }
    }
}
