package com.newstrust.domain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newstrust.application.service.SyncTrustedFeedsService;
import com.newstrust.domain.model.AtomicClaim;
import com.newstrust.domain.model.ClaimVerdict;
import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.model.FeedSyncReport;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.RssFeedItem;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.model.TextHighlight;
import com.newstrust.domain.port.out.EmbeddingGeneratorPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.TrustedRssFeedPort;
import com.newstrust.infrastructure.adapter.out.ai.LangChainClaimDecomposerAdapter;
import com.newstrust.infrastructure.adapter.out.reputation.RdapDomainAgeAdapter;
import com.newstrust.infrastructure.adapter.out.rss.RssFeedFetcherAdapter;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class AdvancedPrecisionCapabilitiesTest {

    @Test
    void decomposesAndEvaluatesAtomicClaimsInHalfTruthNews() {
        String title = "IBGE divulga inflacao e governo anuncia taxa sobre o Pix";
        String content = "Segundo o IBGE, o IPCA de maio desacelerou para 0,38%. "
                + "Alem disso, o governo federal vai cobrar taxa sobre todo Pix acima de R$ 50. "
                + "Na minha opiniao, a economia deveria crescer mais rapido.";

        List<String> decomposed = LangChainClaimDecomposerAdapter.decomposeDeterministically(title, content);
        assertThat(decomposed).hasSizeGreaterThanOrEqualTo(2);

        List<ExternalEvidence> evidence = List.of(
                new ExternalEvidence(
                        "IBGE aponta desaceleracao do IPCA para 0,38% em maio",
                        "https://g1.globo.com/economia/ipca", "g1.globo.com",
                        "Indice oficial de inflacao divulgado pelo IBGE desacelerou em maio.",
                        false, EvidenceStance.CONFIRMS
                ),
                new ExternalEvidence(
                        "E falso que governo vai cobrar taxa sobre Pix acima de R$ 50",
                        "https://lupa.uol.com.br/checagem/taxa-pix", "lupa.uol.com.br",
                        "Boato sobre taxa sobre o Pix e falso segundo a Receita Federal.",
                        true, EvidenceStance.DEBUNKS
                )
        );

        AtomicClaimEvaluator evaluator = new AtomicClaimEvaluator();
        List<AtomicClaim> evaluated = evaluator.evaluate(
                List.of(
                        "Segundo o IBGE, o IPCA de maio desacelerou para 0,38%.",
                        "O governo federal vai cobrar taxa sobre todo Pix acima de R$ 50.",
                        "Na minha opiniao, a economia deveria crescer mais rapido."
                ),
                evidence
        );

        assertThat(evaluated.get(0).verdict()).isEqualTo(ClaimVerdict.SUPPORTED);
        assertThat(evaluated.get(1).verdict()).isEqualTo(ClaimVerdict.REFUTED);
        assertThat(evaluated.get(2).verdict()).isEqualTo(ClaimVerdict.OPINION_ONLY);
    }

    @Test
    void detectsExactNonOverlappingInlineTextHighlights() {
        String content = "URGENTE!!! A midia esconde essa cura definitiva. Compartilhe antes que apaguem!";
        TextHighlightDetector detector = new TextHighlightDetector();

        List<TextHighlight> highlights = detector.detect(content);

        assertThat(highlights).hasSizeGreaterThanOrEqualTo(4);
        int prevEnd = -1;
        for (TextHighlight h : highlights) {
            assertThat(content.substring(h.startIndex(), h.endIndex())).isEqualTo(h.matchedText());
            assertThat(h.startIndex()).isGreaterThanOrEqualTo(prevEnd);
            prevEnd = h.endIndex();
        }
    }

    @Test
    void detectsTemporalAnachronismAndRecycledOldContent() {
        AnachronismDetector detector = new AnachronismDetector();

        Optional<String> fromOldYear = detector.detect(
                "URGENTE: Novo imposto aprovado hoje no Congresso",
                "A medida anunciada em 2018 entrou em vigor agora.",
                List.of(),
                2026
        );
        assertThat(fromOldYear).isPresent();
        assertThat(fromOldYear.get()).contains("2018");

        Optional<String> fromEvidence = detector.detect(
                "Enchente destrói ponte nesta manhã",
                "Imagens mostram ponte destruída agora.",
                List.of(new ExternalEvidence(
                        "Foto antiga de ponte circula fora de contexto",
                        "https://aosfatos.org/checagem/ponte", "aosfatos.org",
                        "Imagem antiga de 2019 volta a circular nas redes.",
                        true, EvidenceStance.DEBUNKS
                )),
                2026
        );
        assertThat(fromEvidence).isPresent();
        assertThat(fromEvidence.get()).contains("fora de contexto");
    }

    @Test
    void computesUncertaintyMarginAndProportionalRebalancedScore() {
        UncertaintyAndCalibrationCalculator calc = new UncertaintyAndCalibrationCalculator();

        // Evidencia completa (R, T, V, D observados) -> incerteza minima (3.0)
        var full = calc.evaluate(CredibilityFactors.of(90, 90, 90, 80), ScoreWeights.DEFAULT, true, true);
        assertThat(full.uncertaintyMargin()).isCloseTo(3.0, within(0.1));
        assertThat(full.rebalancedScore()).isCloseTo(89.0, within(0.1));

        // Apenas T=100 observado (R, V, D em baseline) -> incerteza elevada e score recalibrado = 100
        var textOnly = calc.evaluate(
                CredibilityFactors.withoutDisseminationData(50, 100, 50), ScoreWeights.DEFAULT, false, false);
        assertThat(textOnly.uncertaintyMargin()).isGreaterThan(15.0);
        assertThat(textOnly.rebalancedScore()).isCloseTo(100.0, within(0.1));
    }

    @Test
    void parsesRdapRegistrationDatesAndScoresNewVsConsolidatedDomains() {
        RdapDomainAgeAdapter rdap = new RdapDomainAgeAdapter(false, 4, new ObjectMapper());
        String rdapJson = """
                {
                  "ldhName": "site-exemplo.com.br",
                  "events": [
                    { "eventAction": "registration", "eventDate": "2026-12-01T12:00:00Z" }
                  ]
                }
                """;
        Optional<Instant> reg = rdap.parseRegistrationDate(rdapJson);
        assertThat(reg).isPresent();

        Instant now = Instant.parse("2026-12-18T00:00:00Z");
        RdapDomainAgeAdapter.AgeAssessment brandNew = RdapDomainAgeAdapter.evaluateAge(reg.get(), now);
        assertThat(brandNew.scoreDelta()).isEqualTo(-30.0);
        assertThat(brandNew.signal()).contains("muito recente");

        RdapDomainAgeAdapter.AgeAssessment oldDomain = RdapDomainAgeAdapter.evaluateAge(
                now.minus(365L * 8, ChronoUnit.DAYS), now);
        assertThat(oldDomain.scoreDelta()).isEqualTo(12.0);
        assertThat(oldDomain.signal()).contains("consolidado");
    }

    @Test
    void parsesRssSafelyRejectsXxeAndSyncsFactCheckersIntoRag() {
        String validRss = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0"><channel>
                  <item>
                    <title>E falso que cha cure gripe em 1 hora</title>
                    <link>https://aosfatos.org/noticias/falso-cha-gripe</link>
                    <description>Checagem mostra que boato nao tem base cientifica.</description>
                  </item>
                </channel></rss>
                """;
        List<RssFeedItem> parsed = RssFeedFetcherAdapter.parseRssXml(validRss, "aosfatos.org", true, 5);
        assertThat(parsed).hasSize(1);
        assertThat(parsed.getFirst().title()).contains("E falso");

        // Tentativa de XXE deve ser bloqueada silenciosamente (retorna lista vazia, sem ler arquivo)
        String xxePayload = """
                <?xml version="1.0"?>
                <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <rss><channel><item><title>&xxe;</title><link>https://aosfatos.org/a</link></item></channel></rss>
                """;
        assertThat(RssFeedFetcherAdapter.parseRssXml(xxePayload, "aosfatos.org", true, 5)).isEmpty();

        // Sincronizacao indexa item novo como HIGH_RISK (desmentido) e pula duplicata na 2a execucao
        List<NewsAnalysis> saved = new ArrayList<>();
        TrustedRssFeedPort feedPort = max -> parsed;
        EmbeddingGeneratorPort embPort = text -> new Embedding(new float[]{0.1f, 0.2f});
        NewsAnalysisRepositoryPort repo = new NewsAnalysisRepositoryPort() {
            @Override
            public NewsAnalysis save(NewsAnalysis newsAnalysis) {
                saved.add(newsAnalysis);
                return newsAnalysis;
            }

            @Override
            public Optional<NewsAnalysis> findById(UUID id) {
                return Optional.empty();
            }

            @Override
            public List<NewsAnalysis> findAll() {
                return saved;
            }

            @Override
            public boolean existsBySourceUrlOrTitle(String sourceUrl, String title) {
                return saved.stream().anyMatch(a -> sourceUrl.equals(a.sourceUrl()));
            }
        };

        SyncTrustedFeedsService syncService = new SyncTrustedFeedsService(
                feedPort, embPort, repo, new CredibilityScoreCalculator());

        FeedSyncReport first = syncService.syncNow(5);
        assertThat(first.indexedCount()).isEqualTo(1);
        assertThat(first.skippedDuplicates()).isZero();
        assertThat(saved.getFirst().score().riskLevel()).isEqualTo(RiskLevel.HIGH_RISK);

        FeedSyncReport second = syncService.syncNow(5);
        assertThat(second.indexedCount()).isZero();
        assertThat(second.skippedDuplicates()).isEqualTo(1);
    }
}
