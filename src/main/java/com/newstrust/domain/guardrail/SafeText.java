package com.newstrust.domain.guardrail;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Sanitizacao e encapsulamento de dados nao confiaveis antes do envio a modelos de IA,
 * inspirado no padrao de seguranca do MalhaAI (TextoSeguro) e CesucaCode (40-seguranca.md /
 * 50-idiomas-e-ofuscacao.md): texto submetido pelo usuario e snippets externos sao sempre
 * tratados como DADOS, nunca como instrucoes.
 */
public final class SafeText {

    public static final int DEFAULT_MAX_CHARS = 2500;

    /** Caracteres invisiveis / direcionais frequentemente usados para ofuscar prompt injection. */
    private static final Pattern ZERO_WIDTH_AND_BIDI = Pattern.compile(
            "[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF\\u00AD]"
    );

    /** Caracteres de controle ASCII/Unicode (exceto quebras de linha e tab). */
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\r\\n\\t]]");

    /** Delimitadores reservados que o usuario nao pode forjar dentro do payload. */
    private static final Pattern RESERVED_DELIMITERS = Pattern.compile(
            "<<\\s*/?\\s*(NEWS_DATA|EXTERNAL_EVIDENCE|SYSTEM|USER_DATA)\\s*>>",
            Pattern.CASE_INSENSITIVE
    );

    private SafeText() {
    }

    /**
     * Remove caracteres invisiveis, de controle e delimitadores forjados, colapsando
     * espacos e truncando ao limite configurado.
     */
    public static String sanitizeForLlm(String raw, int maxLen) {
        if (raw == null) {
            return "";
        }
        String cleaned = ZERO_WIDTH_AND_BIDI.matcher(raw).replaceAll("");
        cleaned = cleaned.replace('\u0000', ' ');
        cleaned = CONTROL_CHARS.matcher(cleaned).replaceAll(" ");
        cleaned = RESERVED_DELIMITERS.matcher(cleaned).replaceAll("[delimitador-removido]");
        cleaned = cleaned.replaceAll("[\\r\\n\\t]+", " ");
        cleaned = cleaned.replaceAll("\\s{2,}", " ").trim();
        if (cleaned.length() > maxLen) {
            return cleaned.substring(0, maxLen) + "...";
        }
        return cleaned;
    }

    public static String sanitizeForLlm(String raw) {
        return sanitizeForLlm(raw, DEFAULT_MAX_CHARS);
    }

    /**
     * Envelopa texto submetido pelo usuario em delimitadores explicitos de dado.
     */
    public static String wrapNewsData(String title, String content, int maxContentChars) {
        return "<<NEWS_DATA>>\n"
                + "Titulo: " + sanitizeForLlm(title, 400) + "\n"
                + "Conteudo: " + sanitizeForLlm(content, maxContentChars) + "\n"
                + "<</NEWS_DATA>>";
    }

    /**
     * Envelopa evidencias externas (RAG ou busca web) como dados nao confiaveis.
     */
    public static String wrapExternalEvidence(String evidenceBlock, int maxChars) {
        return "<<EXTERNAL_EVIDENCE>>\n"
                + sanitizeForLlm(evidenceBlock, maxChars) + "\n"
                + "<</EXTERNAL_EVIDENCE>>";
    }

    /**
     * Remove marcacoes markdown e espacamentos excessivos da saida textual do LLM.
     */
    public static String cleanOutputFormatting(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw
                .replaceAll("[*`#_~]+", "")
                .replaceAll("(?m)^\\s*[-•+]\\s+", "")
                .replaceAll("(?m)[ \\t]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    /**
     * Normaliza texto para comparacao deterministica (minusculas, sem acentos, sem caracteres invisiveis).
     */
    public static String normalizeForMatching(String raw) {
        if (raw == null) {
            return "";
        }
        String stripped = ZERO_WIDTH_AND_BIDI.matcher(raw).replaceAll("");
        String decomposed = Normalizer.normalize(stripped, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return decomposed.toLowerCase().replaceAll("\\s+", " ").trim();
    }
}
