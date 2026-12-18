package com.newstrust.domain.service;

import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.PilotKappaSummary;
import com.newstrust.domain.model.RiskLevel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calcula a tabela de contingencia 3x3 (LOW_RISK, ATTENTION, HIGH_RISK), a concordancia
 * observada (p_o), a concordancia esperada ao acaso (p_e) e o coeficiente Kappa de Cohen
 * (k = (p_o - p_e) / (1 - p_e)), enderecando diretamente a Secao 4.2 do artigo.
 */
public class CohensKappaCalculator {

    private static final RiskLevel[] CATEGORIES = {RiskLevel.LOW_RISK, RiskLevel.ATTENTION, RiskLevel.HIGH_RISK};

    public PilotKappaSummary calculate(List<PilotAssessment> assessments) {
        Map<String, Map<String, Long>> matrix = emptyMatrix();
        if (assessments == null || assessments.isEmpty()) {
            return new PilotKappaSummary(0, 0, 0.0, 0.0, null, 0, matrix);
        }

        long total = assessments.size();
        long agreed = 0;
        long contested = 0;
        Map<RiskLevel, Long> humanTotals = new LinkedHashMap<>();
        Map<RiskLevel, Long> systemTotals = new LinkedHashMap<>();
        for (RiskLevel level : CATEGORIES) {
            humanTotals.put(level, 0L);
            systemTotals.put(level, 0L);
        }

        for (PilotAssessment assessment : assessments) {
            RiskLevel human = assessment.humanJudgment();
            RiskLevel system = assessment.systemRiskLevel();
            matrix.get(human.name()).merge(system.name(), 1L, Long::sum);
            humanTotals.merge(human, 1L, Long::sum);
            systemTotals.merge(system, 1L, Long::sum);
            if (assessment.agreed()) {
                agreed++;
            }
            if (assessment.contested()) {
                contested++;
            }
        }

        double po = (double) agreed / total;
        double pe = 0.0;
        for (RiskLevel level : CATEGORIES) {
            double pHuman = (double) humanTotals.get(level) / total;
            double pSystem = (double) systemTotals.get(level) / total;
            pe += pHuman * pSystem;
        }

        Double kappa = Math.abs(1.0 - pe) < 1e-9 ? null : (po - pe) / (1.0 - pe);
        return new PilotKappaSummary(total, agreed, po, pe, kappa, contested, matrix);
    }

    private static Map<String, Map<String, Long>> emptyMatrix() {
        Map<String, Map<String, Long>> matrix = new LinkedHashMap<>();
        for (RiskLevel row : CATEGORIES) {
            Map<String, Long> cols = new LinkedHashMap<>();
            for (RiskLevel col : CATEGORIES) {
                cols.put(col.name(), 0L);
            }
            matrix.put(row.name(), cols);
        }
        return matrix;
    }
}
