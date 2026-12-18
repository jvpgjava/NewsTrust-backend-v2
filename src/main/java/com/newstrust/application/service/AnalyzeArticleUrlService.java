package com.newstrust.application.service;

import com.newstrust.domain.model.ExtractedArticle;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.port.in.AnalyzeArticleUrlUseCase;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.out.ArticleExtractorPort;
import org.springframework.stereotype.Service;

/**
 * Orquestra a analise de noticia por URL: valida dominio publico (anti-SSRF),
 * extrai titulo e texto principal da pagina e delega ao caso de uso de conteudo.
 */
@Service
public class AnalyzeArticleUrlService implements AnalyzeArticleUrlUseCase {

    private final ArticleExtractorPort articleExtractorPort;
    private final AnalyzeNewsContentUseCase analyzeNewsContentUseCase;

    public AnalyzeArticleUrlService(ArticleExtractorPort articleExtractorPort,
                                    AnalyzeNewsContentUseCase analyzeNewsContentUseCase) {
        this.articleExtractorPort = articleExtractorPort;
        this.analyzeNewsContentUseCase = analyzeNewsContentUseCase;
    }

    @Override
    public NewsAnalysis analyzeUrl(String url, String scoringProfile) {
        // Fail-fast contra SSRF e URLs invalidas
        UrlDomainExtractor.extract(url);
        ExtractedArticle article = articleExtractorPort.extract(url);
        NewsContentSubmission submission = new NewsContentSubmission(
                article.title(),
                article.content(),
                article.url(),
                scoringProfile
        );
        return analyzeNewsContentUseCase.analyze(submission);
    }
}
