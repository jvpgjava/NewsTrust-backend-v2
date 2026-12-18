package com.newstrust.domain.service;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.ExternalEvidence;

import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detecta sinais de anacronismo temporal / reciclagem de noticias antigas fora de contexto
 * (tatica recorrente de desinformacao: republicar evento de anos atras como se fosse de hoje).
 */
public class AnachronismDetector {

    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(199\\d|20[0-2]\\d)\\b");

    private static final List<String> BREAKING_NOW_MARKERS = List.of(
            "hoje", "agora", "acaba de", "nesta semana", "ontem", "neste momento",
            "urgente", "a partir de amanha", "ultimas horas", "breaking", "just now"
    );

    private static final List<String> RECYCLED_EVIDENCE_MARKERS = List.of(
            "foto antiga", "video antigo", "imagem antiga", "fora de contexto",
            "noticia antiga", "circula desde", "e antigo", "nao e atual",
            "old photo", "old video", "out of context", "recycled"
    );

    public Optional<String> detect(String title, String content, List<ExternalEvidence> evidence, int referenceYear) {
        String normSubmission = SafeText.normalizeForMatching((title == null ? "" : title) + " " + (content == null ? "" : content));
        boolean claimsHappeningNow = BREAKING_NOW_MARKERS.stream().anyMatch(normSubmission::contains);

        // 1) Evidencia externa aponta explicitamente conteudo antigo / fora de contexto
        if (evidence != null) {
            for (ExternalEvidence item : evidence) {
                String normEv = SafeText.normalizeForMatching(item.title() + " " + item.snippet());
                for (String marker : RECYCLED_EVIDENCE_MARKERS) {
                    if (normEv.contains(marker)) {
                        return Optional.of(
                                "Possível conteúdo antigo ou fora de contexto: evidência em " + item.domain()
                                        + " indica reciclagem temporal ('" + marker + "'). Verifique a data original do fato.");
                    }
                }
            }
        }

        // 2) Submissao alega "hoje / agora / urgente" mas cita apenas anos antigos (>= 2 anos atras)
        if (claimsHappeningNow) {
            int maxYearInText = findMaxYear(normSubmission);
            if (maxYearInText > 0 && (referenceYear - maxYearInText) >= 2) {
                return Optional.of(
                        "Alerta de anacronismo: o texto usa linguagem de urgência atual, mas referencia dados ou eventos de "
                                + maxYearInText + " (" + (referenceYear - maxYearInText)
                                + " anos atrás). Confirme se o fato é realmente recente.");
            }
            if (evidence != null && !evidence.isEmpty() && maxYearInText == 0) {
                int maxEvidenceYear = 0;
                for (ExternalEvidence item : evidence) {
                    maxEvidenceYear = Math.max(maxEvidenceYear, findMaxYear(item.title() + " " + item.snippet()));
                }
                if (maxEvidenceYear > 0 && (referenceYear - maxEvidenceYear) >= 2) {
                    return Optional.of(
                            "Alerta de anacronismo: a mensagem sugere fato atual, mas as evidências relacionadas datam de "
                                    + maxEvidenceYear + ". Verifique se trata de notícia antiga reciclada.");
                }
            }
        }

        return Optional.empty();
    }

    public Optional<String> detect(String title, String content, List<ExternalEvidence> evidence) {
        return detect(title, content, evidence, Year.now().getValue());
    }

    private static int findMaxYear(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        Matcher matcher = YEAR_PATTERN.matcher(text);
        int max = 0;
        while (matcher.find()) {
            int y = Integer.parseInt(matcher.group(1));
            if (y > max) {
                max = y;
            }
        }
        return max;
    }
}
