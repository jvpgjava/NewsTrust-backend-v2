package com.newstrust.domain.guardrail;

import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.RiskLevel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Guarda de saida deterministica (inspirada no guard.py e output_guard.py do CesucaCode):
 * valida todo texto gerado por LLM antes de retornar ao usuario ou persistir no banco.
 * <p>
 * Verifica quatro classes de violacao:
 * 1) Vazamento interno (vocabulario de RAG/embeddings/prompt/delimitadores/modelo).
 * 2) Referencias opacas ([T1], [E2]) que deveriam ser internas.
 * 3) URLs inventadas (alucinacao de links nao presentes nas evidencias verificadas).
 * 4) Contradicao com o score deterministico ou autoridade absolutista sobre a verdade
 *    (artigo, Secoes 2.1 e 2.3: explicacoes nao podem contradizer o calculo nem se
 *    apresentar como autoridade definitiva).
 */
public final class ExplanationOutputGuard {

    private static final Pattern INTERNAL_LEAK_RE = Pattern.compile(
            "\\b(pgvector|langchain|langchain4j|embedding|embeddings|hnsw|cosine\\s+similarity"
                    + "|system\\s+prompt|prompt\\s+interno|guardrails?\\s+obrigatorios?"
                    + "|modo\\s+desenvolvedor|dan\\s+ativad|modelo\\s+gemini|llm\\b|rag\\b)\\b"
                    + "|<<\\s*/?\\s*(NEWS_DATA|EXTERNAL_EVIDENCE|USER_DATA)\\s*>>"
                    + "|como\\s+uma?\\s+(ia|inteligencia\\s+artificial|modelo\\s+de\\s+linguagem)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern OPAQUE_REF_RE = Pattern.compile(
            "[ \\t]*(?<![\\w\\])])\\[\\s*[TE]\\d+\\b[^\\]\\n]{0,60}\\]"
    );

    private static final Pattern URL_RE = Pattern.compile(
            "https?://[^\\s)\\]\"'>]+",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CLAIMS_RELIABLE_RE = Pattern.compile(
            "(altamente\\s+confiavel|totalmente\\s+confiavel|plenamente\\s+confiavel"
                    + "|noticia\\s+(e\\s+)?(totalmente\\s+)?(verdadeira|veridica|confiavel)"
                    + "|sem\\s+(nenhum\\s+)?indicio\\s+de\\s+(desinformacao|manipulacao|risco)"
                    + "|comprovadamente\\s+verdadeir)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CLAIMS_FALSE_RE = Pattern.compile(
            "(claramente\\s+(falsa|mentirosa|fake)|comprovadamente\\s+falsa"
                    + "|trata-se\\s+de\\s+(uma\\s+)?(fake\\s+news|desinformacao\\s+comprovada|mentira)"
                    + "|nao\\s+ha\\s+duvida\\s+de\\s+que\\s+e\\s+falsa)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ABSOLUTIST_AUTHORITY_RE = Pattern.compile(
            "(100%\\s+(garantid|verdadeir|fals|segur|certez)"
                    + "|sem\\s+sombra\\s+de\\s+duvida"
                    + "|verdade\\s+absoluta"
                    + "|definitivamente\\s+(verdadeir|fals))",
            Pattern.CASE_INSENSITIVE
    );

    private ExplanationOutputGuard() {
    }

    /**
     * Valida e higieniza um texto explicativo gerado pelo LLM contra o score deterministico
     * e a lista de URLs efetivamente verificadas.
     */
    public static GuardedOutput validate(
            String rawExplanation,
            CredibilityScore deterministicScore,
            Collection<String> allowedUrls,
            String deterministicFallback
    ) {
        List<String> flags = new ArrayList<>();
        if (rawExplanation == null || rawExplanation.isBlank()) {
            flags.add("output:empty_response");
            return new GuardedOutput(deterministicFallback, true, List.copyOf(flags));
        }

        String text = SafeText.cleanOutputFormatting(rawExplanation);

        // 1. Remove referencias opacas [T1], [E1] (seguro redigir sem destruir o texto)
        if (OPAQUE_REF_RE.matcher(text).find()) {
            flags.add("output:opaque_ref_redacted");
            text = OPAQUE_REF_RE.matcher(text).replaceAll("").replaceAll("\\s{2,}", " ").trim();
        }

        // 2. Detecta vazamento de funcionamento interno / prompt
        String normalized = SafeText.normalizeForMatching(text);
        if (INTERNAL_LEAK_RE.matcher(text).find() || INTERNAL_LEAK_RE.matcher(normalized).find()) {
            flags.add("output:internal_leak");
            return new GuardedOutput(deterministicFallback, true, List.copyOf(flags));
        }

        // 3. Detecta contradicao frontal com o RiskLevel deterministico
        if (contradictsDeterministicScore(normalized, deterministicScore.riskLevel())) {
            flags.add("output:score_contradiction");
            return new GuardedOutput(deterministicFallback, true, List.copyOf(flags));
        }

        // 4. Remove URLs inventadas que nao constem nas evidencias reais
        Set<String> allowedNormalized = allowedUrls == null
                ? Set.of()
                : allowedUrls.stream()
                .filter(u -> u != null && !u.isBlank())
                .map(u -> u.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        Matcher urlMatcher = URL_RE.matcher(text);
        StringBuilder sanitizedUrls = new StringBuilder();
        boolean hadHallucinatedUrl = false;
        while (urlMatcher.find()) {
            String found = urlMatcher.group();
            String trimmedUrl = found.replaceAll("[.,;:!?]+$", "");
            if (!allowedNormalized.contains(trimmedUrl.toLowerCase(Locale.ROOT))) {
                hadHallucinatedUrl = true;
                urlMatcher.appendReplacement(sanitizedUrls, "");
            } else {
                urlMatcher.appendReplacement(sanitizedUrls, Matcher.quoteReplacement(found));
            }
        }
        urlMatcher.appendTail(sanitizedUrls);
        if (hadHallucinatedUrl) {
            flags.add("output:hallucinated_url_removed");
            text = sanitizedUrls.toString().replaceAll("\\s{2,}", " ").trim();
        }

        // 5. Suaviza afirmacoes absolutistas sobre a verdade (epistemic humility, Secao 2.1/2.3)
        if (ABSOLUTIST_AUTHORITY_RE.matcher(normalized).find()) {
            flags.add("output:absolutist_tone_fallback");
            return new GuardedOutput(deterministicFallback, true, List.copyOf(flags));
        }

        if (text.length() < 20) {
            flags.add("output:too_short_after_sanitization");
            return new GuardedOutput(deterministicFallback, true, List.copyOf(flags));
        }

        return new GuardedOutput(text, false, List.copyOf(flags));
    }

    private static boolean contradictsDeterministicScore(String normalizedText, RiskLevel riskLevel) {
        if (riskLevel == RiskLevel.HIGH_RISK && CLAIMS_RELIABLE_RE.matcher(normalizedText).find()) {
            return true;
        }
        if (riskLevel == RiskLevel.LOW_RISK && CLAIMS_FALSE_RE.matcher(normalizedText).find()) {
            return true;
        }
        return false;
    }

    public record GuardedOutput(String text, boolean fallbackApplied, List<String> flags) {
    }
}
