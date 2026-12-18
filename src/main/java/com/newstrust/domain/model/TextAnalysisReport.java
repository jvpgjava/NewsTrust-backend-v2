package com.newstrust.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Resultado detalhado da analise do fator T (consistencia textual), unindo o score
 * numerico (0-100) com sinais interpretaveis para alfabetizacao midiatica:
 * tipo de conteudo (fato, opiniao, satira), tecnicas de manipulacao detectadas
 * (teoria da inoculacao, Secao 2.1 do artigo), sinais de qualidade jornalistica e
 * eventuais inconsistencias internas.
 */
public record TextAnalysisReport(
        double score,
        ContentType contentType,
        List<String> manipulationSignals,
        List<String> qualitySignals,
        List<String> inconsistencies
) {

    public TextAnalysisReport {
        if (score < 0.0 || score > 100.0) {
            throw new IllegalArgumentException("score deve estar entre 0 e 100: " + score);
        }
        Objects.requireNonNull(contentType, "contentType nao pode ser nulo");
        manipulationSignals = manipulationSignals == null ? List.of() : List.copyOf(manipulationSignals);
        qualitySignals = qualitySignals == null ? List.of() : List.copyOf(qualitySignals);
        inconsistencies = inconsistencies == null ? List.of() : List.copyOf(inconsistencies);
    }

    public static TextAnalysisReport scoreOnly(double score) {
        return new TextAnalysisReport(score, ContentType.UNCLEAR, List.of(), List.of(), List.of());
    }
}
