package com.newstrust.infrastructure.adapter.out.websearch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newstrust.application.service.AnalyzeImageService;
import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.EvidenceCoverage;
import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.model.ExtractedArticle;
import com.newstrust.domain.model.ExtractedImageClaim;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.out.MultimodalClaimExtractorPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import com.newstrust.domain.service.ScoringProfileRegistry;
import com.newstrust.infrastructure.adapter.out.ai.StructuredJsonParser;
import com.newstrust.infrastructure.adapter.out.extractor.SsrfSafeArticleExtractorAdapter;
import com.newstrust.infrastructure.cache.TtlCache;
import dev.langchain4j.model.chat.ChatModel;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FactCheckStanceAndExtractorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void googleFactCheckParsesStructuredClaimReviewsAndRatings() {
        String sampleJson = """
                {
                  "claims": [
                    {
                      "text": "Cha de limao cura pneumonia em 24 horas",
                      "claimReview": [
                        {
                          "publisher": { "name": "Aos Fatos", "site": "aosfatos.org" },
                          "url": "https://aosfatos.org/noticias/falso-cha-limao/",
                          "title": "E falso que cha de limao cure pneumonia",
                          "textualRating": "Falso"
                        }
                      ]
                    }
                  ]
                }
                """;
        GoogleFactCheckAdapter adapter = new GoogleFactCheckAdapter("", "https://example.com", 5, objectMapper);
        List<ExternalEvidence> evidence = adapter.parseResponse(sampleJson, 5);

        assertThat(evidence).hasSize(1);
        assertThat(evidence.getFirst().domain()).isEqualTo("aosfatos.org");
        assertThat(evidence.getFirst().factCheckingAgency()).isTrue();
        assertThat(evidence.getFirst().stance()).isEqualTo(EvidenceStance.DEBUNKS);
        assertThat(GoogleFactCheckAdapter.mapTextualRating("Verdadeiro")).isEqualTo(EvidenceStance.CONFIRMS);
        assertThat(GoogleFactCheckAdapter.mapTextualRating("Parcialmente verdadeiro")).isEqualTo(EvidenceStance.INCONCLUSIVE);
    }

    @Test
    void stanceVerifierCatchesSubtleNegationAndProtectsOfficialFactCheckDebunk() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.chat(anyString())).thenReturn("""
                {"stances":[
                  {"index":0,"stance":"CONTRADICTS"},
                  {"index":1,"stance":"CONFIRMS"}
                ]}
                """);

        LangChainStanceVerifier verifier = new LangChainStanceVerifier(chatModel, new StructuredJsonParser(objectMapper));
        ExternalEvidence subtleNews = new ExternalEvidence(
                "Estudo descarta ligacao entre vacina e efeito X",
                "https://g1.globo.com/saude/estudo",
                "g1.globo.com",
                "Pesquisadores concluiram que nao ha relacao causal.",
                false,
                EvidenceStance.CONFIRMS
        );
        ExternalEvidence officialDebunk = new ExternalEvidence(
                "E falso que vacina cause efeito X",
                "https://lupa.uol.com.br/checagem/vacina",
                "lupa.uol.com.br",
                "Classificacao oficial: Falso.",
                true,
                EvidenceStance.DEBUNKS
        );

        List<ExternalEvidence> refined = verifier.refineStances(
                "Estudo prova que vacina causa efeito X",
                "Texto alegando ligacao causal.",
                List.of(subtleNews, officialDebunk)
        );

        // Item 0: LLM capturou negacao sutil (CONFIRMS -> CONTRADICTS)
        assertThat(refined.get(0).stance()).isEqualTo(EvidenceStance.CONTRADICTS);
        // Item 1: Guardrail impediu LLM de reverter DEBUNKS oficial de agencia para CONFIRMS
        assertThat(refined.get(1).stance()).isEqualTo(EvidenceStance.DEBUNKS);
    }

    @Test
    void ssrfSafeExtractorParsesCleanArticleAndRejectsUnsafeUrls() {
        String html = """
                <html>
                  <head>
                    <meta property="og:title" content="IBGE divulga IPCA de 0,38%" />
                    <meta name="author" content="Redacao Economia" />
                    <script>alert('malicious')</script>
                  </head>
                  <body>
                    <nav><p>Menu de navegacao que deve ser removido completamente do texto</p></nav>
                    <article>
                      <p>Segundo o IBGE, o indice oficial de inflacao desacelerou em maio de 2026 com recuo nos alimentos.</p>
                      <p>Analistas ouvidos pela reportagem destacaram que o resultado ficou dentro das projecoes do mercado.</p>
                    </article>
                  </body>
                </html>
                """;

        ExtractedArticle extracted = SsrfSafeArticleExtractorAdapter.parseHtml(
                "https://g1.globo.com/economia/ipca", "g1.globo.com", html);

        assertThat(extracted.title()).isEqualTo("IBGE divulga IPCA de 0,38%");
        assertThat(extracted.author()).isEqualTo("Redacao Economia");
        assertThat(extracted.content()).contains("desacelerou em maio de 2026");
        assertThat(extracted.content()).doesNotContain("alert('malicious')");
        assertThat(extracted.content()).doesNotContain("Menu de navegacao");

        SsrfSafeArticleExtractorAdapter adapter = new SsrfSafeArticleExtractorAdapter(5);
        assertThatThrownBy(() -> adapter.extract("http://127.0.0.1:8080/internal"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void analyzeImageServiceValidatesMimeAndMergesVisualSignals() {
        MultimodalClaimExtractorPort extractor = mock(MultimodalClaimExtractorPort.class);
        AnalyzeNewsContentUseCase contentUseCase = mock(AnalyzeNewsContentUseCase.class);
        NewsAnalysisRepositoryPort repo = mock(NewsAnalysisRepositoryPort.class);

        AnalyzeImageService service = new AnalyzeImageService(extractor, contentUseCase, repo);

        assertThatThrownBy(() -> service.analyzeImage(new byte[]{1, 2}, "application/pdf", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PNG, JPEG ou WEBP");

        when(extractor.extractFromImage(any(), anyString())).thenReturn(new ExtractedImageClaim(
                "Print viral sobre taxa do Pix",
                "Mensagem encaminhada com frequencia afirma cobranca de imposto no Pix.",
                List.of("Selo 'Encaminhada com frequencia'")
        ));

        CredibilityScore score = new CredibilityScoreCalculator().calculate(
                CredibilityFactors.withoutDisseminationData(50, 40, 20), ScoreWeights.DEFAULT);
        NewsAnalysis baseAnalysis = new NewsAnalysis(
                UUID.randomUUID(), "Print viral sobre taxa do Pix", "Mensagem...", null,
                new Embedding(new float[]{0.1f}), score, List.of(), Instant.now()
        );
        when(contentUseCase.analyze(any())).thenReturn(baseAnalysis);
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        NewsAnalysis result = service.analyzeImage(new byte[]{1, 2, 3}, "image/png", null, "election");

        assertThat(result.insights().manipulationSignals()).contains("Selo 'Encaminhada com frequencia'");
    }

    @Test
    void resolvesScoringProfilesEvaluatesEvidenceCoverageAndCachesValues() {
        ScoringProfileRegistry registry = new ScoringProfileRegistry("default", Map.of(
                "default", ScoreWeights.DEFAULT,
                "election", new ScoreWeights(0.20, 0.20, 0.50, 0.10),
                "public-health", new ScoreWeights(0.50, 0.20, 0.20, 0.10)
        ));

        assertThat(registry.resolve(null).name()).isEqualTo("default");
        assertThat(registry.resolve("election").weights().crossVerificationWeight()).isEqualTo(0.50);
        assertThat(registry.resolve("public-health").weights().reputationWeight()).isEqualTo(0.50);
        assertThatThrownBy(() -> registry.resolve("inexistente")).isInstanceOf(IllegalArgumentException.class);

        assertThat(EvidenceCoverage.evaluate(true, true)).isEqualTo(EvidenceCoverage.HIGH);
        assertThat(EvidenceCoverage.evaluate(true, false)).isEqualTo(EvidenceCoverage.MODERATE);
        assertThat(EvidenceCoverage.evaluate(false, false)).isEqualTo(EvidenceCoverage.LIMITED);

        TtlCache<String, String> cache = new TtlCache<>(Duration.ofMinutes(5), 32);
        cache.put("k1", "v1");
        assertThat(cache.get("k1")).contains("v1");
    }
}
