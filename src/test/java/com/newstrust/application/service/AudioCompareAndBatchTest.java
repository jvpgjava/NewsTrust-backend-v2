package com.newstrust.application.service;

import com.newstrust.domain.model.BatchEvaluationItem;
import com.newstrust.domain.model.BatchEvaluationReport;
import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.ExtractedAudioClaim;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsComparisonResult;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.out.AudioClaimExtractorPort;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AudioCompareAndBatchTest {

    private final CredibilityScoreCalculator calculator = new CredibilityScoreCalculator();

    @Test
    void analyzesWhatsAppOggAudioMergesAudioSignalsAndRejectsInvalidMime() {
        AudioClaimExtractorPort extractor = mock(AudioClaimExtractorPort.class);
        AnalyzeNewsContentUseCase analyzeUseCase = mock(AnalyzeNewsContentUseCase.class);
        NewsAnalysisRepositoryPort repo = mock(NewsAnalysisRepositoryPort.class);

        AnalyzeAudioService service = new AnalyzeAudioService(extractor, analyzeUseCase, repo);

        assertThatThrownBy(() -> service.analyzeAudio(new byte[]{1, 2}, "application/pdf", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("OGG");

        when(extractor.extractFromAudio(any(), anyString())).thenReturn(new ExtractedAudioClaim(
                "Audio viral sobre imposto no Pix",
                "Gente repasse esse audio para todos os grupos agora, vao taxar o Pix amanha.",
                List.of("Tom alarmista ou de panico na fala")
        ));
        NewsAnalysis base = sampleAnalysis("Audio viral sobre imposto no Pix", 25, 20, 15, Instant.now());
        when(analyzeUseCase.analyze(any())).thenReturn(base);
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        NewsAnalysis result = service.analyzeAudio(new byte[]{1, 2, 3}, "audio/ogg; codecs=opus", null, "default");
        assertThat(result.insights().manipulationSignals()).contains("Tom alarmista ou de panico na fala");
    }

    @Test
    void comparesTwoNewsVersionsSideBySideAndComputesExactDeltas() {
        AnalyzeNewsContentUseCase analyzeUseCase = submission -> submission.title().contains("Boato")
                ? sampleAnalysis(submission.title(), 20, 20, 10, Instant.now())
                : sampleAnalysis(submission.title(), 90, 95, 90, Instant.now());

        CompareNewsService service = new CompareNewsService(analyzeUseCase);
        NewsComparisonResult cmp = service.compare(
                new NewsContentSubmission("Boato viral", "Conteudo sensacionalista longo.", null),
                new NewsContentSubmission("Reportagem oficial", "Conteudo sobrio e verificado.", "https://g1.globo.com/a")
        );

        assertThat(cmp.reputationDelta()).isEqualTo(70.0);
        assertThat(cmp.textDelta()).isEqualTo(75.0);
        assertThat(cmp.verificationDelta()).isEqualTo(80.0);
        assertThat(cmp.scoreDelta()).isPositive();
        assertThat(cmp.summary()).contains("Versão B");
    }

    @Test
    void evaluatesLabeledBatchAndComputesConfusionMatrixAndMacroF1() {
        AnalyzeNewsContentUseCase analyzeUseCase = submission -> submission.title().startsWith("OK")
                ? sampleAnalysis(submission.title(), 90, 90, 90, Instant.now())
                : sampleAnalysis(submission.title(), 20, 20, 10, Instant.now());

        EvaluateBatchService service = new EvaluateBatchService(analyzeUseCase);
        BatchEvaluationReport report = service.evaluateBatch(List.of(
                new BatchEvaluationItem(new NewsContentSubmission("OK 1", "Texto confiavel completo.", null), true),
                new BatchEvaluationItem(new NewsContentSubmission("OK 2", "Outro texto confiavel completo.", null), true),
                new BatchEvaluationItem(new NewsContentSubmission("FAKE 1", "Texto falso completo aqui.", null), false),
                new BatchEvaluationItem(new NewsContentSubmission("FAKE 2", "Outro texto falso completo.", null), false)
        ));

        assertThat(report.totalCount()).isEqualTo(4);
        assertThat(report.labeledCount()).isEqualTo(4);
        assertThat(report.accuracy()).isCloseTo(1.0, within(1e-6));
        assertThat(report.macroF1()).isCloseTo(1.0, within(1e-6));
        assertThat(report.tpReliable()).isEqualTo(2);
        assertThat(report.tpFalse()).isEqualTo(2);
    }

    @Test
    void filtersHistoryByQueryAndRiskLevelOrderedNewestFirst() {
        Instant t1 = Instant.parse("2026-12-17T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-17T12:00:00Z");
        NewsAnalysis older = sampleAnalysis("Boato sobre vacina", 20, 20, 10, t1);
        NewsAnalysis newer = sampleAnalysis("Reportagem sobre vacina no SUS", 90, 90, 90, t2);

        NewsAnalysisRepositoryPort repo = mock(NewsAnalysisRepositoryPort.class);
        when(repo.findAll()).thenReturn(List.of(older, newer));
        when(repo.findById(newer.id())).thenReturn(Optional.of(newer));

        GetAnalysisHistoryService service = new GetAnalysisHistoryService(repo);

        assertThat(service.findById(newer.id())).contains(newer);
        assertThat(service.listRecent("vacina", null, 10)).containsExactly(newer, older);
        assertThat(service.listRecent("vacina", RiskLevel.HIGH_RISK, 10)).containsExactly(older);
    }

    private NewsAnalysis sampleAnalysis(String title, double r, double t, double v, Instant at) {
        CredibilityScore score = calculator.calculate(
                CredibilityFactors.withoutDisseminationData(r, t, v), ScoreWeights.DEFAULT);
        return new NewsAnalysis(
                UUID.randomUUID(), title, "Conteudo de teste suficientemente longo.",
                null, new Embedding(new float[]{0.1f, 0.2f}), score, List.of(), at
        );
    }
}
