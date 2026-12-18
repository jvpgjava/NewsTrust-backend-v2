package com.newstrust.infrastructure.adapter.in.web;

import com.newstrust.domain.model.BatchEvaluationItem;
import com.newstrust.domain.model.BatchEvaluationReport;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsComparisonResult;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.SourceAnalysis;
import com.newstrust.domain.model.SourceSubmission;
import com.newstrust.domain.port.in.AnalyzeArticleUrlUseCase;
import com.newstrust.domain.port.in.AnalyzeAudioUseCase;
import com.newstrust.domain.port.in.AnalyzeImageUseCase;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.in.AnalyzeSourceUseCase;
import com.newstrust.domain.port.in.CompareNewsUseCase;
import com.newstrust.domain.port.in.EvaluateBatchUseCase;
import com.newstrust.domain.port.in.GetAnalysisHistoryUseCase;
import com.newstrust.domain.service.ScoringProfileRegistry;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.BatchEvaluationRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.BatchEvaluationResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.CompareNewsRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.CompareNewsResponse;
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
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

@RestController
public class AnalysisController implements AnalysisApi {

    private final AnalyzeNewsContentUseCase analyzeNewsContentUseCase;
    private final AnalyzeArticleUrlUseCase analyzeArticleUrlUseCase;
    private final AnalyzeImageUseCase analyzeImageUseCase;
    private final AnalyzeAudioUseCase analyzeAudioUseCase;
    private final AnalyzeSourceUseCase analyzeSourceUseCase;
    private final GetAnalysisHistoryUseCase historyUseCase;
    private final CompareNewsUseCase compareNewsUseCase;
    private final EvaluateBatchUseCase evaluateBatchUseCase;
    private final ScoringProfileRegistry scoringProfileRegistry;

    public AnalysisController(AnalyzeNewsContentUseCase analyzeNewsContentUseCase,
                               AnalyzeArticleUrlUseCase analyzeArticleUrlUseCase,
                               AnalyzeImageUseCase analyzeImageUseCase,
                               AnalyzeAudioUseCase analyzeAudioUseCase,
                               AnalyzeSourceUseCase analyzeSourceUseCase,
                               GetAnalysisHistoryUseCase historyUseCase,
                               CompareNewsUseCase compareNewsUseCase,
                               EvaluateBatchUseCase evaluateBatchUseCase,
                               ScoringProfileRegistry scoringProfileRegistry) {
        this.analyzeNewsContentUseCase = analyzeNewsContentUseCase;
        this.analyzeArticleUrlUseCase = analyzeArticleUrlUseCase;
        this.analyzeImageUseCase = analyzeImageUseCase;
        this.analyzeAudioUseCase = analyzeAudioUseCase;
        this.analyzeSourceUseCase = analyzeSourceUseCase;
        this.historyUseCase = historyUseCase;
        this.compareNewsUseCase = compareNewsUseCase;
        this.evaluateBatchUseCase = evaluateBatchUseCase;
        this.scoringProfileRegistry = scoringProfileRegistry;
    }

    @Override
    public ResponseEntity<NewsContentAnalysisResponse> analyzeContent(NewsContentAnalysisRequest request) {
        NewsAnalysis analysis = analyzeNewsContentUseCase.analyze(toSubmission(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(NewsContentAnalysisResponse.from(analysis));
    }

    @Override
    public List<NewsContentAnalysisResponse> listContentAnalyses(String query, RiskLevel riskLevel, int limit) {
        return historyUseCase.listRecent(query, riskLevel, limit).stream()
                .map(NewsContentAnalysisResponse::from)
                .toList();
    }

    @Override
    public NewsContentAnalysisResponse getContentAnalysis(UUID id) {
        NewsAnalysis analysis = historyUseCase.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Analise nao encontrada: " + id));
        return NewsContentAnalysisResponse.from(analysis);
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
    public ResponseEntity<NewsContentAnalysisResponse> analyzeAudio(
            MultipartFile file,
            String sourceUrl,
            String scoringProfile
    ) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Envie um arquivo de audio valido.");
        }
        try {
            NewsAnalysis analysis = analyzeAudioUseCase.analyzeAudio(
                    file.getBytes(), file.getContentType(), sourceUrl, scoringProfile);
            return ResponseEntity.status(HttpStatus.CREATED).body(NewsContentAnalysisResponse.from(analysis));
        } catch (IOException e) {
            throw new IllegalArgumentException("Nao foi possivel ler o arquivo de audio enviado.", e);
        }
    }

    @Override
    public ResponseEntity<CompareNewsResponse> compareNews(CompareNewsRequest request) {
        NewsComparisonResult result = compareNewsUseCase.compare(
                toSubmission(request.left()), toSubmission(request.right()));
        return ResponseEntity.status(HttpStatus.CREATED).body(CompareNewsResponse.from(result));
    }

    @Override
    public ResponseEntity<BatchEvaluationResponse> evaluateBatch(BatchEvaluationRequest request) {
        List<BatchEvaluationItem> domainItems = request.items().stream()
                .map(i -> new BatchEvaluationItem(toSubmission(i.item()), i.expectedReliable()))
                .toList();
        BatchEvaluationReport report = evaluateBatchUseCase.evaluateBatch(domainItems);
        return ResponseEntity.status(HttpStatus.CREATED).body(BatchEvaluationResponse.from(report));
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

    private static NewsContentSubmission toSubmission(NewsContentAnalysisRequest request) {
        return new NewsContentSubmission(
                request.title(), request.content(), request.sourceUrl(), request.scoringProfile());
    }
}
