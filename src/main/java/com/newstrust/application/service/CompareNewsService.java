package com.newstrust.application.service;

import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.NewsComparisonResult;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.port.in.AnalyzeNewsContentUseCase;
import com.newstrust.domain.port.in.CompareNewsUseCase;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Service
public class CompareNewsService implements CompareNewsUseCase {

    private final AnalyzeNewsContentUseCase analyzeUseCase;

    public CompareNewsService(AnalyzeNewsContentUseCase analyzeUseCase) {
        this.analyzeUseCase = analyzeUseCase;
    }

    @Override
    public NewsComparisonResult compare(NewsContentSubmission leftSubmission, NewsContentSubmission rightSubmission) {
        try (ExecutorService vt = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<NewsAnalysis> leftFuture = vt.submit(() -> analyzeUseCase.analyze(leftSubmission));
            Future<NewsAnalysis> rightFuture = vt.submit(() -> analyzeUseCase.analyze(rightSubmission));

            NewsAnalysis left = await(leftFuture);
            NewsAnalysis right = await(rightFuture);

            CredibilityFactors lf = left.score().factors();
            CredibilityFactors rf = right.score().factors();

            double scoreDelta = round1(right.score().value() - left.score().value());
            double repDelta = round1(rf.sourceReputation() - lf.sourceReputation());
            double textDelta = round1(rf.textualConsistency() - lf.textualConsistency());
            double verDelta = round1(rf.crossVerification() - lf.crossVerification());
            double dissDelta = round1(
                    rf.disseminationPattern().orElse(CredibilityScoreCalculator.NEUTRAL_DISSEMINATION_BASELINE)
                            - lf.disseminationPattern().orElse(CredibilityScoreCalculator.NEUTRAL_DISSEMINATION_BASELINE)
            );

            String summary = buildSummary(left, right, scoreDelta);
            return new NewsComparisonResult(left, right, scoreDelta, repDelta, textDelta, verDelta, dissDelta, summary);
        }
    }

    private static String buildSummary(NewsAnalysis left, NewsAnalysis right, double scoreDelta) {
        if (Math.abs(scoreDelta) < 3.0) {
            return String.format(Locale.ROOT,
                    "As duas versões obtiveram pontuações muito próximas (A: %.1f vs. B: %.1f). Compare os sinais individuais de cada fator.",
                    left.score().value(), right.score().value());
        }
        String higher = scoreDelta > 0 ? "Versão B" : "Versão A";
        return String.format(Locale.ROOT,
                "A %s apresentou credibilidade %.1f pontos superior (A: %.1f [%s] vs. B: %.1f [%s]). "
                        + "Sinais de manipulação detectados: A=%d, B=%d.",
                higher, Math.abs(scoreDelta),
                left.score().value(), left.score().riskLevel().name(),
                right.score().value(), right.score().riskLevel().name(),
                left.insights().manipulationSignals().size(),
                right.insights().manipulationSignals().size());
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static NewsAnalysis await(Future<NewsAnalysis> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AnalysisOrchestrationException("Comparacao interrompida", e);
        } catch (ExecutionException e) {
            throw new AnalysisOrchestrationException("Falha ao comparar noticias", e.getCause());
        }
    }
}
