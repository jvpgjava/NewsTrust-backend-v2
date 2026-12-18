package com.newstrust.domain.port.out;

import com.newstrust.domain.model.TextAnalysisReport;

/**
 * Analisa indicadores linguisticos e semanticos do texto (coerencia interna,
 * tecnicas de manipulacao, genero discursivo) e retorna o fator T (0-100)
 * acompanhado de sinais interpretaveis.
 */
public interface TextConsistencyAnalyzerPort {

    double analyze(String title, String content);

    default TextAnalysisReport analyzeDetailed(String title, String content) {
        return TextAnalysisReport.scoreOnly(analyze(title, content));
    }
}
