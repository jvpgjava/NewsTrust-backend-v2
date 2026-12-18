package com.newstrust.infrastructure.adapter.in.web;

import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.model.SourceAnalysis;
import com.newstrust.domain.model.SourceSubmission;
import com.newstrust.domain.port.in.AnalyzeArticleUrlUseCase;
import com.newstrust.domain.port.in.AnalyzeImageUseCase;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.in.AnalyzeSourceUseCase;
import com.newstrust.domain.service.ScoringProfileRegistry;
import com.newstrust.infrastructure.adapter.in.web.dto.ArticleUrlAnalysisRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.NewsContentAnalysisRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.NewsContentAnalysisResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.ScoreWeightsResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.ScoringProfilesResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.SourceAnalysisRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.SourceAnalysisResponse;
import com.newstrust.infrastructure.adapter.in.web.openapi.AnalysisApi;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class AnalysisController implements AnalysisApi {

    private final AnalyzeNewsContentUseCase analyzeNewsContentUseCase;
    private final AnalyzeArticleUrlUseCase analyzeArticleUrlUseCase;
    private final AnalyzeImageUseCase analyzeImageUseCase;
    private final AnalyzeSourceUseCase analyzeSourceUseCase;
    private final ScoringProfileRegistry scoringProfileRegistry;

    public AnalysisController(AnalyzeNewsContentUseCase analyzeNewsContentUseCase,
                               AnalyzeArticleUrlUseCase analyzeArticleUrlUseCase,
                               AnalyzeImageUseCase analyzeImageUseCase,
                               AnalyzeSourceUseCase analyzeSourceUseCase,
                               ScoringProfileRegistry scoringProfileRegistry) {
        this.analyzeNewsContentUseCase = analyzeNewsContentUseCase;
        this.analyzeArticleUrlUseCase = analyzeArticleUrlUseCase;
        this.analyzeImageUseCase = analyzeImageUseCase;
        this.analyzeSourceUseCase = analyzeSourceUseCase;
        this.scoringProfileRegistry = scoringProfileRegistry;
    }

    @Override
    public ResponseEntity<NewsContentAnalysisResponse> analyzeContent(NewsContentAnalysisRequest request) {
        NewsContentSubmission submission = new NewsContentSubmission(
                request.title(), request.content(), request.sourceUrl(), request.scoringProfile());
        NewsAnalysis analysis = analyzeNewsContentUseCase.analyze(submission);
        return ResponseEntity.status(HttpStatus.CREATED).body(NewsContentAnalysisResponse.from(analysis));
    }

    @Override
    public ResponseEntity<NewsContentAnalysisResponse> analyzeArticleUrl(ArticleUrlAnalysisRequest request) {
        NewsAnalysis analysis = analyzeArticleUrlUseCase.analyzeUrl(request.url(), request.scoringProfile());
        return ResponseEntity.status(HttpStatus.CREATED).body(NewsContentAnalysisResponse.from(analysis));
    }

    @Override
    public ResponseEntity<NewsContentAnalysisResponse> analyzeImage(
            MultipartFile file,
            String sourceUrl,
            String scoringProfile
    ) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Envie um arquivo de imagem valido.");
        }
        try {
            NewsAnalysis analysis = analyzeImageUseCase.analyzeImage(
                    file.getBytes(), file.getContentType(), sourceUrl, scoringProfile);
            return ResponseEntity.status(HttpStatus.CREATED).body(NewsContentAnalysisResponse.from(analysis));
        } catch (IOException e) {
            throw new IllegalArgumentException("Nao foi possivel ler o arquivo de imagem enviado.", e);
        }
    }

    @Override
    public ResponseEntity<SourceAnalysisResponse> analyzeSource(SourceAnalysisRequest request) {
        SourceSubmission submission = new SourceSubmission(request.url());
        SourceAnalysis analysis = analyzeSourceUseCase.analyze(submission);
        return ResponseEntity.status(HttpStatus.CREATED).body(SourceAnalysisResponse.from(analysis));
    }

    @Override
    public ScoringProfilesResponse listScoringProfiles() {
        Map<String, ScoreWeightsResponse> mapped = new LinkedHashMap<>();
        scoringProfileRegistry.allProfiles()
                .forEach((name, weights) -> mapped.put(name, ScoreWeightsResponse.from(weights)));
        return new ScoringProfilesResponse(scoringProfileRegistry.defaultProfileName(), mapped);
    }
}
