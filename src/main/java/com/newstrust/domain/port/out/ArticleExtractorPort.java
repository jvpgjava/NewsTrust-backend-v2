package com.newstrust.domain.port.out;

import com.newstrust.domain.model.ExtractedArticle;

/**
 * Extrai titulo, corpo limpo e metadados de uma URL de noticia publica,
 * garantindo protecao contra SSRF, redirecionamentos inseguros e payloads excessivos.
 */
public interface ArticleExtractorPort {

    ExtractedArticle extract(String url);
}
