package com.newstrust.infrastructure.adapter.out.websearch;

import com.newstrust.domain.model.ContentType;
import com.newstrust.domain.model.CrossVerificationResult;
import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.SimilarNewsMatch;
import com.newstrust.domain.model.SourceReputation;
import com.newstrust.domain.service.CrossVerificationScorer;
import com.newstrust.infrastructure.adapter.out.reputation.CuratedBrazilianOutlets;
import com.newstrust.infrastructure.adapter.out.reputation.DomainReputationHeuristics;
import com.newstrust.infrastructure.adapter.out.text.HeuristicTextConsistencyAnalyzer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Valida a precisao das melhorias nos fatores R, T e V:
 * - Matching de subdominios, portais satiricos, dominios institucionais e typosquatting (R);
 * - Preservacao de siglas jornalisticas e sinais da teoria da inoculacao (T);
 * - Corte de similaridade, anti-vazamento de duplicatas, allowlist e dominancia de desmentidos (V).
 */
class CrossVerificationAndReputationTest {

    private final CuratedBrazilianOutlets curated = new CuratedBrazilianOutlets();
    private final DomainReputationHeuristics domainHeuristics = new DomainReputationHeuristics(curated);
    private final HeuristicTextConsistencyAnalyzer textAnalyzer = new HeuristicTextConsistencyAnalyzer();
    private final CrossVerificationScorer crossScorer = new CrossVerificationScorer();

    @Test
    void matchesSubdomainsOfCuratedOutlets() {
        assertThat(curated.reputationFor("economia.estadao.com.br"))
                .hasValue(CuratedBrazilianOutlets.CURATED_REPUTATION_SCORE);
        assertThat(curated.reputationFor("www1.folha.uol.com.br"))
                .hasValue(CuratedBrazilianOutlets.CURATED_REPUTATION_SCORE);
        assertThat(curated.reputationFor("ge.globo.com"))
                .hasValue(CuratedBrazilianOutlets.CURATED_REPUTATION_SCORE);
    }

    @Test
    void detectsSatireInstitutionalAndImpersonationDomains() {
        SourceReputation satire = domainHeuristics.evaluate("sensacionalista.com.br");
        assertThat(satire.category()).isEqualTo("satira");
        assertThat(satire.reputationScore()).isEqualTo(CuratedBrazilianOutlets.SATIRE_REPUTATION_SCORE);

        SourceReputation gov = domainHeuristics.evaluate("saude.gov.br");
        assertThat(gov.category()).isEqualTo("institucional");
        assertThat(gov.reputationScore()).isGreaterThanOrEqualTo(80.0);

        SourceReputation fakeClone = domainHeuristics.evaluate("g1-urgente-brasil.xyz");
        assertThat(fakeClone.category()).isEqualTo("suspeita");
        assertThat(fakeClone.reputationScore()).isLessThan(25.0);
        assertThat(fakeClone.signals()).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void preservesLegitimateBrazilianAcronymsInTextConsistency() {
        var report = textAnalyzer.analyzeDetailed(
                "IBGE e ANVISA divulgam balanco em conjunto com o SUS e a UNESCO",
                "Segundo o IBGE e a ANVISA, o relatorio de 2026 aponta avancos de 12% na cobertura vacinal do SUS."
        );

        assertThat(report.score()).isEqualTo(100.0);
        assertThat(report.contentType()).isEqualTo(ContentType.FACTUAL_CLAIM);
        assertThat(report.manipulationSignals()).isEmpty();
        assertThat(report.qualitySignals()).isNotEmpty();
    }

    @Test
    void filtersUnrelatedAndSelfDuplicateInternalMatchesToPreventDataLeakage() {
        SimilarNewsMatch unrelatedLow = new SimilarNewsMatch(UUID.randomUUID(), "Jogo de futebol", 0.35, RiskLevel.HIGH_RISK);
        SimilarNewsMatch selfDuplicate = new SimilarNewsMatch(UUID.randomUUID(), "Mesma noticia submetida", 0.995, RiskLevel.LOW_RISK);

        CrossVerificationResult result = crossScorer.scoreDetailed(
                "Mesma noticia submetida",
                List.of(unrelatedLow, selfDuplicate),
                List.of()
        );

        assertThat(result.isBaseline()).isTrue();
        assertThat(result.score()).isEqualTo(CrossVerificationScorer.NEUTRAL_BASELINE);
        assertThat(result.relevantInternalMatches()).isEmpty();
        assertThat(result.verificationNotes()).anyMatch(n -> n.contains("autovazamento"));
    }

    @Test
    void factCheckingDebunkDominatesCrossVerificationScore() {
        ExternalEvidence debunk = new ExternalEvidence(
                "E falso que cha de limao quente cure pneumonia em 24 horas",
                "https://aosfatos.org/noticias/falso-cha-limao-pneumonia/",
                "aosfatos.org",
                "Boato que circula no WhatsApp e falso e nao tem respaldo cientifico.",
                true,
                EvidenceStance.DEBUNKS
        );

        CrossVerificationResult result = crossScorer.scoreDetailed(
                "Cha de limao quente cura pneumonia em 24 horas",
                List.of(),
                List.of(debunk)
        );

        assertThat(result.isBaseline()).isFalse();
        assertThat(result.score()).isLessThanOrEqualTo(15.0);
        assertThat(result.verificationNotes()).anyMatch(n -> n.contains("Desmentido"));
    }

    @Test
    void allowlistSearchClassifiesFactCheckerDebunkAndRejectsNonAllowlistedUrl() {
        ExternalEvidence rejected = AllowlistNewsSearchAdapter.classifyHit(
                "Vacina aprovada",
                "Conteudo",
                new AllowlistNewsSearchAdapter.RawHit("Blog qualquer", "https://blog-desconhecido.xyz/post", "Texto")
        );
        assertThat(rejected).isNull();

        ExternalEvidence debunk = AllowlistNewsSearchAdapter.classifyHit(
                "Cha milagroso cura diabetes em tres dias",
                "Receita de cha milagroso promete curar diabetes em tres dias sem remedios.",
                new AllowlistNewsSearchAdapter.RawHit(
                        "E falso que cha milagroso cure diabetes em tres dias",
                        "https://lupa.uol.com.br/jornalismo/2026/cha-milagroso-diabetes",
                        "Checagem da Lupa mostra que a mensagem sobre cura da diabetes e falsa e enganosa."
                )
        );
        assertThat(debunk).isNotNull();
        assertThat(debunk.factCheckingAgency()).isTrue();
        assertThat(debunk.stance()).isEqualTo(EvidenceStance.DEBUNKS);

        ExternalEvidence corroborated = AllowlistNewsSearchAdapter.classifyHit(
                "Banco Central mantem taxa Selic em reuniao do Copom",
                "O Comite de Politica Monetaria do Banco Central decidiu manter a taxa basica de juros.",
                new AllowlistNewsSearchAdapter.RawHit(
                        "Banco Central mantem taxa Selic apos reuniao do Copom",
                        "https://g1.globo.com/economia/noticia/copom-selic.ghtml",
                        "Comite de Politica Monetaria do Banco Central confirma manutencao da taxa basica."
                )
        );
        assertThat(corroborated).isNotNull();
        assertThat(corroborated.stance()).isEqualTo(EvidenceStance.CONFIRMS);
    }
}
