package com.newstrust.domain.service;

import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.ScoreWeights;

import java.util.List;

/**
 * Calibrador estatistico de pesos (wR, wT, wV, wD) via grid-search deterministico sobre
 * amostras rotuladas, atendendo diretamente a agenda de trabalhos futuros da Secao 4.4
 * do artigo NewsTrust (otimizacao empirica dos pesos do modelo linear S = wR*R + wT*T + wV*V + wD*D).
 */
public class WeightCalibrationService {

    private static final int STEP_PERCENT = 5; // incremento de 0.05
    private static final int MIN_WEIGHT_PERCENT = 5;
    private static final int MAX_WEIGHT_PERCENT = 70;

    private final CredibilityScoreCalculator calculator;

    public WeightCalibrationService(CredibilityScoreCalculator calculator) {
        this.calculator = calculator == null ? new CredibilityScoreCalculator() : calculator;
    }

    public WeightCalibrationService() {
        this(new CredibilityScoreCalculator());
    }

    /**
     * Executa grid-search sobre todas as combinacoes validas de (wR, wT, wV, wD) somando 1.0
     * e retorna a combinacao que maximiza o Macro F1 (com desempate por acuracia e proximidade
     * aos pesos padrao da literatura).
     */
    public CalibrationRecommendation calibrate(List<CalibrationSample> samples) {
        if (samples == null || samples.isEmpty()) {
            throw new IllegalArgumentException("Forneca ao menos uma amostra rotulada para calibracao.");
        }

        ScoreWeights bestWeights = ScoreWeights.DEFAULT;
        Metrics bestMetrics = evaluate(samples, bestWeights);

        for (int r = MIN_WEIGHT_PERCENT; r <= MAX_WEIGHT_PERCENT; r += STEP_PERCENT) {
            for (int t = MIN_WEIGHT_PERCENT; t <= MAX_WEIGHT_PERCENT; t += STEP_PERCENT) {
                for (int v = MIN_WEIGHT_PERCENT; v <= MAX_WEIGHT_PERCENT; v += STEP_PERCENT) {
                    int d = 100 - r - t - v;
                    if (d < MIN_WEIGHT_PERCENT || d > MAX_WEIGHT_PERCENT) {
                        continue;
                    }
                    ScoreWeights candidate = new ScoreWeights(r / 100.0, t / 100.0, v / 100.0, d / 100.0);
                    Metrics m = evaluate(samples, candidate);
                    if (isBetter(m, candidate, bestMetrics, bestWeights)) {
                        bestMetrics = m;
                        bestWeights = candidate;
                    }
                }
            }
        }

        Metrics baseline = evaluate(samples, ScoreWeights.DEFAULT);
        return new CalibrationRecommendation(
                bestWeights,
                round4(bestMetrics.accuracy()),
                round4(bestMetrics.macroF1()),
                round4(baseline.macroF1()),
                samples.size()
        );
    }

    private Metrics evaluate(List<CalibrationSample> samples, ScoreWeights weights) {
        int tp = 0, fp = 0, tn = 0, fn = 0;
        for (CalibrationSample sample : samples) {
            CredibilityScore score = calculator.calculate(sample.factors(), weights);
            boolean predictedReliable = score.riskLevel() == RiskLevel.LOW_RISK;
            if (sample.expectedReliable() && predictedReliable) tp++;
            else if (!sample.expectedReliable() && predictedReliable) fp++;
            else if (!sample.expectedReliable()) tn++;
            else fn++;
        }
        double accuracy = (double) (tp + tn) / samples.size();
        double f1Pos = f1(tp, fp, fn);
        double f1Neg = f1(tn, fn, fp);
        double macroF1 = (f1Pos + f1Neg) / 2.0;
        return new Metrics(accuracy, macroF1);
    }

    private static boolean isBetter(Metrics cand, ScoreWeights candW, Metrics best, ScoreWeights bestW) {
        if (cand.macroF1() > best.macroF1() + 1e-6) return true;
        if (Math.abs(cand.macroF1() - best.macroF1()) <= 1e-6) {
            if (cand.accuracy() > best.accuracy() + 1e-6) return true;
            if (Math.abs(cand.accuracy() - best.accuracy()) <= 1e-6) {
                return distanceFromDefault(candW) < distanceFromDefault(bestW);
            }
        }
        return false;
    }

    private static double distanceFromDefault(ScoreWeights w) {
        return Math.abs(w.reputationWeight() - ScoreWeights.DEFAULT.reputationWeight())
                + Math.abs(w.textualConsistencyWeight() - ScoreWeights.DEFAULT.textualConsistencyWeight())
                + Math.abs(w.crossVerificationWeight() - ScoreWeights.DEFAULT.crossVerificationWeight())
                + Math.abs(w.disseminationWeight() - ScoreWeights.DEFAULT.disseminationWeight());
    }

    private static double f1(int tp, int fp, int fn) {
        int denom = 2 * tp + fp + fn;
        return denom == 0 ? 1.0 : (2.0 * tp) / denom;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    public record CalibrationSample(CredibilityFactors factors, boolean expectedReliable) {
    }

    public record CalibrationRecommendation(
            ScoreWeights recommendedWeights,
            double accuracy,
            double macroF1,
            double defaultBaselineMacroF1,
            int evaluatedSamples
    ) {
    }

    private record Metrics(double accuracy, double macroF1) {
    }
}
