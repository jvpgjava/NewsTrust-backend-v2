package com.newstrust.application.service;

import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.PilotKappaSummary;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.PilotAssessmentRepositoryPort;
import com.newstrust.domain.service.CohensKappaCalculator;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PilotAndKappaTest {

    private final CohensKappaCalculator calculator = new CohensKappaCalculator();

    @Test
    void calculatesExactCohensKappaAndContingencyMatrix() {
        List<PilotAssessment> pairs = List.of(
                pair(RiskLevel.LOW_RISK, RiskLevel.LOW_RISK, false),
                pair(RiskLevel.LOW_RISK, RiskLevel.LOW_RISK, false),
                pair(RiskLevel.ATTENTION, RiskLevel.ATTENTION, false),
                pair(RiskLevel.HIGH_RISK, RiskLevel.HIGH_RISK, false),
                pair(RiskLevel.HIGH_RISK, RiskLevel.ATTENTION, true)
        );

        PilotKappaSummary summary = calculator.calculate(pairs);

        // N=5, agreed=4 => po = 0.8
        // Human: LOW=2, ATT=1, HIGH=2; System: LOW=2, ATT=2, HIGH=1
        // pe = (2/5*2/5) + (1/5*2/5) + (2/5*1/5) = 0.16 + 0.08 + 0.08 = 0.32
        // kappa = (0.8 - 0.32) / (1 - 0.32) = 0.48 / 0.68 = 0.705882...
        assertThat(summary.totalAssessments()).isEqualTo(5);
        assertThat(summary.agreedCount()).isEqualTo(4);
        assertThat(summary.contestedCount()).isEqualTo(1);
        assertThat(summary.observedAgreement()).isCloseTo(0.8, within(1e-6));
        assertThat(summary.expectedAgreement()).isCloseTo(0.32, within(1e-6));
        assertThat(summary.cohensKappa()).isCloseTo(0.48 / 0.68, within(1e-6));
        assertThat(summary.contingencyMatrix().get("HIGH_RISK").get("ATTENTION")).isEqualTo(1L);
    }

    @Test
    void recordsJudgmentContestsAndNeutralizesCsvFormulaInjection() {
        UUID analysisId = UUID.randomUUID();
        CredibilityScore score = new CredibilityScoreCalculator().calculate(
                CredibilityFactors.withoutDisseminationData(90, 85, 85), ScoreWeights.DEFAULT);
        NewsAnalysis analysis = new NewsAnalysis(
                analysisId, "Titulo", "Conteudo valido", "https://g1.globo.com/a",
                new Embedding(new float[]{0.1f}), score, List.of(), Instant.now()
        );

        NewsAnalysisRepositoryPort analysisRepo = mock(NewsAnalysisRepositoryPort.class);
        when(analysisRepo.findById(analysisId)).thenReturn(Optional.of(analysis));

        List<PilotAssessment> store = new ArrayList<>();
        PilotAssessmentRepositoryPort pilotRepo = new PilotAssessmentRepositoryPort() {
            @Override
            public PilotAssessment save(PilotAssessment assessment) {
                store.removeIf(p -> p.id().equals(assessment.id()));
                store.add(assessment);
                return assessment;
            }

            @Override
            public Optional<PilotAssessment> findById(UUID id) {
                return store.stream().filter(p -> p.id().equals(id)).findFirst();
            }

            @Override
            public List<PilotAssessment> findAll() {
                return List.copyOf(store);
            }

            @Override
            public List<PilotAssessment> findBySessionCode(String sessionCode) {
                return store.stream().filter(p -> p.sessionCode().equals(sessionCode)).toList();
            }
        };

        ManagePilotAssessmentService service = new ManagePilotAssessmentService(analysisRepo, pilotRepo, calculator);
        PilotAssessment recorded = service.recordJudgment(
                analysisId, "=HYPERLINK(\"http://evil\")", RiskLevel.ATTENTION, "Achei duvidoso", Instant.now());

        assertThat(recorded.agreed()).isFalse();
        assertThat(recorded.contested()).isFalse();

        PilotAssessment contested = service.contest(recorded.id(), "Fonte secundaria contradiz o trecho.");
        assertThat(contested.contested()).isTrue();
        assertThat(contested.contestationReason()).contains("Fonte secundaria");

        String csv = service.exportAnonymizedCsv(null);
        assertThat(csv).contains("'=HYPERLINK(");
        assertThat(csv).contains("ATTENTION,LOW_RISK");
    }

    private static PilotAssessment pair(RiskLevel human, RiskLevel system, boolean contested) {
        return new PilotAssessment(
                UUID.randomUUID(), UUID.randomUUID(), "turma-a",
                human, "", system, 50.0, contested, contested ? "divergencia" : "",
                Instant.now(), Instant.now()
        );
    }
}
