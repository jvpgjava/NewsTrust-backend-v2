package com.newstrust.infrastructure.adapter.in.web.openapi;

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Analise", description = "Analise de credibilidade de noticias (texto, URL, imagem) e fontes")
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

    @Operation(summary = "Extrai e analisa automaticamente uma noticia a partir da sua URL", description = """
            Valida o dominio contra SSRF, extrai titulo e corpo limpo da materia e executa o pipeline
            completo R/T/V/D com guardrails e verificacao cruzada.""")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Analise concluida com sucesso",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = NewsContentAnalysisResponse.class))),
            @ApiResponse(responseCode = "400", description = "URL invalida, bloqueada por SSRF ou sem texto extraivel",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/url")
    ResponseEntity<NewsContentAnalysisResponse> analyzeArticleUrl(@Valid @RequestBody ArticleUrlAnalysisRequest request);

    @Operation(summary = "Analisa multimodalmente um print de WhatsApp ou post de rede social", description = """
            Recebe imagem PNG, JPEG ou WEBP (ate 5 MB), extrai o texto e sinais visuais via Gemini
            Multimodal com guardrails e executa o pipeline completo R/T/V/D.""")
    @PostMapping(value = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<NewsContentAnalysisResponse> analyzeImage(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String sourceUrl,
            @RequestParam(required = false) String scoringProfile);

    @Operation(summary = "Analisa a credibilidade de uma fonte (URL)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Analise concluida com sucesso",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = SourceAnalysisResponse.class))),
            @ApiResponse(responseCode = "400", description = "Dados de entrada invalidos",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/source")
    ResponseEntity<SourceAnalysisResponse> analyzeSource(@Valid @RequestBody SourceAnalysisRequest request);

    @Operation(summary = "Lista os perfis de pesos configurados (default, election, public-health)")
    @GetMapping("/profiles")
    ScoringProfilesResponse listScoringProfiles();
}
