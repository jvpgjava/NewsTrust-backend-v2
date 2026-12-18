package com.newstrust.application.service;

import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.PilotKappaSummary;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.port.in.ManagePilotAssessmentUseCase;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.domain.port.out.PilotAssessmentRepositoryPort;
import com.newstrust.domain.service.CohensKappaCalculator;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class ManagePilotAssessmentService implements ManagePilotAssessmentUseCase {

    private final NewsAnalysisRepositoryPort newsAnalysisRepository;
    private final PilotAssessmentRepositoryPort pilotRepository;
    private final CohensKappaCalculator kappaCalculator;

    public ManagePilotAssessmentService(NewsAnalysisRepositoryPort newsAnalysisRepository,
                                        PilotAssessmentRepositoryPort pilotRepository,
                                        CohensKappaCalculator kappaCalculator) {
        this.newsAnalysisRepository = newsAnalysisRepository;
        this.pilotRepository = pilotRepository;
        this.kappaCalculator = kappaCalculator;
    }

    @Override
    public PilotAssessment recordJudgment(
            UUID newsAnalysisId,
            String sessionCode,
            RiskLevel humanJudgment,
            String humanJustification,
            Instant humanSubmittedAt
    ) {
        NewsAnalysis analysis = newsAnalysisRepository.findById(newsAnalysisId)
                .orElseThrow(() -> new NoSuchElementException("Analise nao encontrada: " + newsAnalysisId));

        Instant now = Instant.now();
        PilotAssessment assessment = new PilotAssessment(
                UUID.randomUUID(),
                analysis.id(),
                sessionCode,
                humanJudgment,
                humanJustification,
                analysis.score().riskLevel(),
                analysis.score().value(),
                false,
                "",
                humanSubmittedAt == null ? now : humanSubmittedAt,
                now
        );
        return pilotRepository.save(assessment);
    }

    @Override
    public PilotAssessment contest(UUID assessmentId, String contestationReason) {
        PilotAssessment existing = pilotRepository.findById(assessmentId)
                .orElseThrow(() -> new NoSuchElementException("Avaliacao do piloto nao encontrada: " + assessmentId));
        return pilotRepository.save(existing.withContestation(contestationReason));
    }

    @Override
    public PilotKappaSummary computeMetrics(String sessionCode) {
        return kappaCalculator.calculate(loadScope(sessionCode));
    }

    @Override
    public String exportAnonymizedCsv(String sessionCode) {
        List<PilotAssessment> rows = loadScope(sessionCode);
        StringBuilder csv = new StringBuilder();
        csv.append("assessment_id,news_analysis_id,session_code,human_judgment,system_risk_level,system_score,agreed,contested,human_submitted_at\n");
        for (PilotAssessment row : rows) {
            csv.append(row.id()).append(',')
                    .append(row.newsAnalysisId()).append(',')
                    .append(csvEscape(row.sessionCode())).append(',')
                    .append(row.humanJudgment().name()).append(',')
                    .append(row.systemRiskLevel().name()).append(',')
                    .append(String.format(Locale.ROOT, "%.2f", row.systemScore())).append(',')
                    .append(row.agreed()).append(',')
                    .append(row.contested()).append(',')
                    .append(row.humanSubmittedAt())
                    .append('\n');
        }
        return csv.toString();
    }

    private List<PilotAssessment> loadScope(String sessionCode) {
        if (sessionCode == null || sessionCode.isBlank()) {
            return pilotRepository.findAll();
        }
        return pilotRepository.findBySessionCode(sessionCode.trim());
    }

    /** Neutraliza formula injection em planilhas (CSV injection: =, +, -, @). */
    private static String csvEscape(String value) {
        String safe = value == null ? "" : value.replace("\r", " ").replace("\n", " ").trim();
        if (!safe.isEmpty() && ("=+-@".indexOf(safe.charAt(0)) >= 0)) {
            safe = "'" + safe;
        }
        if (safe.contains(",") || safe.contains("\"")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
