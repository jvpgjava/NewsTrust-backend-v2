package com.newstrust.domain.port.in;

import com.newstrust.domain.model.NewsAnalysis;

/**
 * Caso de uso para analisar uma noticia diretamente a partir do seu link (URL):
 * extrai titulo e corpo com protecao contra SSRF e aciona o pipeline completo R/T/V/D.
 */
public interface AnalyzeArticleUrlUseCase {

    NewsAnalysis analyzeUrl(String url, String scoringProfile);
}
