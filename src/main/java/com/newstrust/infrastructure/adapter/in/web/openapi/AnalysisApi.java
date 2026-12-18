package com.newstrust.infrastructure.adapter.in.web.openapi;

import com.newstrust.domain.model.RiskLevel;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.BatchEvaluationRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.BatchEvaluationResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.CompareNewsRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.AdvancedAnalysisDtos.CompareNewsResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.ArticleUrlAnalysisRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.NewsContentAnalysisRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.NewsContentAnalysisResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.ScoringProfilesResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.SourceAnalysisRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.SourceAnalysisResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@Tag(name = "Analise", description = "Analise de credibilidade de noticias (texto, URL, imagem, audio, comparacao, lote) e fontes")
@RequestMapping("/api/analysis")
public interface AnalysisApi {

    @Operation(summary = "Analisa o conteudo textual de uma noticia")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Analise concluida com sucesso",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = NewsContentAnalysisResponse.class))),
            @ApiResponse(responseCode = "400", description = "Dados de entrada invalidos",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/content")
    ResponseEntity<NewsContentAnalysisResponse> analyzeContent(@Valid @RequestBody NewsContentAnalysisRequest request);

    @Operation(summary = "Lista o historico recente de analises com filtro opcional por busca e faixa de risco")
    @GetMapping("/content")
    List<NewsContentAnalysisResponse> listContentAnalyses(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) RiskLevel riskLevel,
            @RequestParam(defaultValue = "20") int limit);

    @Operation(summary = "Recupera uma analise completa pelo ID (link compartilhavel)")
    @GetMapping("/content/{id}")
    NewsContentAnalysisResponse getContentAnalysis(@PathVariable UUID id);

    @Operation(summary = "Extrai e analisa automaticamente uma noticia a partir da sua URL")
    @PostMapping("/url")
    ResponseEntity<NewsContentAnalysisResponse> analyzeArticleUrl(@Valid @RequestBody ArticleUrlAnalysisRequest request);

    @Operation(summary = "Analisa multimodalmente um print de WhatsApp ou post de rede social")
    @PostMapping(value = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<NewsContentAnalysisResponse> analyzeImage(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String sourceUrl,
            @RequestParam(required = false) String scoringProfile);

    @Operation(summary = "Transcreve e analisa um audio encaminhado (WhatsApp OGG/MP3/WAV/M4A/WEBM ate 10 MB)")
    @PostMapping(value = "/audio", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<NewsContentAnalysisResponse> analyzeAudio(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String sourceUrl,
            @RequestParam(required = false) String scoringProfile);

    @Operation(summary = "Compara duas versoes de uma noticia lado a lado (ex.: boato vs. reportagem)")
    @PostMapping("/compare")
    ResponseEntity<CompareNewsResponse> compareNews(@Valid @RequestBody CompareNewsRequest request);

    @Operation(summary = "Avalia um lote de noticias (ate 25) com matriz de confusao, precisao, recall e F1")
    @PostMapping("/batch")
    ResponseEntity<BatchEvaluationResponse> evaluateBatch(@Valid @RequestBody BatchEvaluationRequest request);

    @Operation(summary = "Analisa a credibilidade de uma fonte (URL)")
    @PostMapping("/source")
    ResponseEntity<SourceAnalysisResponse> analyzeSource(@Valid @RequestBody SourceAnalysisRequest request);

    @Operation(summary = "Lista os perfis de pesos configurados (default, election, public-health)")
    @GetMapping("/profiles")
    ScoringProfilesResponse listScoringProfiles();
}
