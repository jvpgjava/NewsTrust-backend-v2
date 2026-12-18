package com.newstrust.application.service;

import com.newstrust.domain.model.BatchEvaluationItem;
import com.newstrust.domain.model.BatchEvaluationReport;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.in.EvaluateBatchUseCase;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class EvaluateBatchService implements EvaluateBatchUseCase {

    public static final int MAX_BATCH_SIZE = 25;

    private final AnalyzeNewsContentUseCase analyzeUseCase;

    public EvaluateBatchService(AnalyzeNewsContentUseCase analyzeUseCase) {
        this.analyzeUseCase = analyzeUseCase;
    }

    @Override
    public BatchEvaluationReport evaluateBatch(List<BatchEvaluationItem> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Envie ao menos 1 noticia para avaliacao em lote.");
        }
        if (items.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Limite maximo de " + MAX_BATCH_SIZE + " itens por lote.");
        }

        List<BatchEvaluationReport.ItemOutcome> outcomes = new ArrayList<>(items.size());
        int labeled = 0;
        int tpFalse = 0;
        int fnFalse = 0;
        int tpReliable = 0;
        int fnReliable = 0;

        for (BatchEvaluationItem item : items) {
            NewsAnalysis analysis = analyzeUseCase.analyze(item.submission());
            boolean predictedReliable = analysis.score().riskLevel() == RiskLevel.LOW_RISK;
            Boolean matched = null;

            if (item.expectedReliable() != null) {
                labeled++;
                matched = (item.expectedReliable() == predictedReliable);
                if (item.expectedReliable()) {
                    if (predictedReliable) {
                        tpReliable++;
                    } else {
                        fnReliable++;
                    }
                } else {
                    if (!predictedReliable) {
                        tpFalse++;
                    } else {
                        fnFalse++;
                    }
                }
            }
            outcomes.add(new BatchEvaluationReport.ItemOutcome(
                    analysis, item.expectedReliable(), predictedReliable, matched));
        }

        if (labeled == 0) {
            return new BatchEvaluationReport(
                    List.copyOf(outcomes), items.size(), 0,
                    null, null, null, null, null, null, null, null,
                    0, 0, 0, 0
            );
        }

        double accuracy = (double) (tpFalse + tpReliable) / labeled;
        Double precFalse = safeDiv(tpFalse, tpFalse + fnReliable);
        Double recFalse = safeDiv(tpFalse, tpFalse + fnFalse);
        Double f1False = f1(precFalse, recFalse);

        Double precReliable = safeDiv(tpReliable, tpReliable + fnFalse);
        Double recReliable = safeDiv(tpReliable, tpReliable + fnReliable);
        Double f1Reliable = f1(precReliable, recReliable);

        Double macroF1 = (f1False != null && f1Reliable != null) ? (f1False + f1Reliable) / 2.0 : null;

        return new BatchEvaluationReport(
                List.copyOf(outcomes), items.size(), labeled,
                accuracy, precFalse, recFalse, f1False,
                precReliable, recReliable, f1Reliable, macroF1,
                tpFalse, fnFalse, tpReliable, fnReliable
        );
    }

    private static Double safeDiv(int num, int den) {
        return den == 0 ? null : (double) num / den;
    }

    private static Double f1(Double p, Double r) {
        if (p == null || r == null || (p + r) == 0.0) {
            return null;
        }
        return 2.0 * p * r / (p + r);
    }
}
