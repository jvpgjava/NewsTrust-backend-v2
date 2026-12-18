package com.newstrust.domain.service;

import com.newstrust.domain.guardrail.SafeText;

import java.util.Set;

/**
 * Detector deterministico e leve de idioma (PT, ES, EN) para adaptar heuristicas de
 * inoculacao, checagem cruzada IFCN e contexto editorial sem dependencia externa.
 */
public class LanguageDetector {

    private static final Set<String> PT_MARKERS = Set.of(
            "nao", "sao", "tambem", "voce", "pelo", "pela", "pelos", "pelas",
            "segundo", "acordo", "governo", "brasil", "saude", "compartilhe", "repasse",
            "ninguem", "atraves", "apos", "informou", "divulgou", "estao", "isso", "essa", "deste"
    );

    private static final Set<String> ES_MARKERS = Set.of(
            "segun", "gobierno", "salud", "tambien", "comparte", "nadie", "bulo", "enganoso",
            "medios", "verdad", "despues", "informo", "estan", "pero", "donde", "cuando",
            "quienes", "mientras", "porque", "espana", "mexico", "argentina", "colombia", "nosotros"
    );

    private static final Set<String> EN_MARKERS = Set.of(
            "the", "and", "that", "this", "with", "from", "have", "were", "their", "which",
            "according", "government", "health", "share", "before", "delete", "media", "truth",
            "people", "official", "report", "study", "claim", "false", "breaking"
    );

    public String detect(String text) {
        if (text == null || text.isBlank()) {
            return "pt";
        }
        String normalized = SafeText.normalizeForMatching(text);
        String[] tokens = normalized.split("[^a-z]+");

        int pt = 0;
        int es = 0;
        int en = 0;

        for (String token : tokens) {
            if (token.length() < 3) {
                continue;
            }
            if (PT_MARKERS.contains(token)) pt++;
            if (ES_MARKERS.contains(token)) es++;
            if (EN_MARKERS.contains(token)) en++;
        }

        // Padroes morfologicos fortes do portugues (-cao, -oes, -nh-)
        if (normalized.contains("cao ") || normalized.contains("coes ") || normalized.contains("inho")) {
            pt += 2;
        }
        // Padroes fortes do espanhol (cion, las, los, del)
        if (normalized.contains("cion ") || normalized.contains(" los ") || normalized.contains(" las ")) {
            es += 2;
        }

        if (en > pt && en > es && en >= 2) {
            return "en";
        }
        if (es > pt && es >= en && es >= 2) {
            return "es";
        }
        return "pt";
    }
}
