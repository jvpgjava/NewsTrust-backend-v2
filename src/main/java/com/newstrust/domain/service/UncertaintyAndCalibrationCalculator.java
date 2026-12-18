package com.newstrust.domain.service;

import com.newstrust.domain.model.CredibilityFactors;
import com.newstrust.domain.model.ScoreWeights;

/**
 * Calcula a margem de incerteza epistemica (± pontos) decorrente de fatores em baseline
 * neutro (50/100) e o score recalibrado proporcionalmente apenas sobre os fatores
 * efetivamente observados (endereca a limitacao de baselines neutros da Secao 4.4 do artigo).
 */
public class UncertaintyAndCalibrationCalculator {

    private static final double BASE_FLOOR_UNCERTAINTY = 3.0;
    private static final double MISSING_WEIGHT_UNCERTAINTY_SCALE = 25.0;

    public CalibrationResult evaluate(
            CredibilityFactors factors,
            ScoreWeights weights,
            boolean hasSourceEvidence,
            boolean hasCrossVerificationEvidence
    ) {
        boolean hasDissemination = factors.disseminationPattern().isPresent();

        double observedWeight = weights.textualConsistencyWeight();
        double observedWeightedSum = weights.textualConsistencyWeight() * factors.textualConsistency();

        if (hasSourceEvidence) {
            observedWeight += weights.reputationWeight();
            observedWeightedSum += weights.reputationWeight() * factors.sourceReputation();
        }
        if (hasCrossVerificationEvidence) {
            observedWeight += weights.crossVerificationWeight();
            observedWeightedSum += weights.crossVerificationWeight() * factors.crossVerification();
        }
        if (hasDissemination) {
            observedWeight += weights.disseminationWeight();
            observedWeightedSum += weights.disseminationWeight() * factors.disseminationPattern().getAsDouble();
        }

        double missingWeight = Math.max(0.0, 1.0 - observedWeight);
        double uncertaintyMargin = round1(BASE_FLOOR_UNCERTAINTY + missingWeight * MISSING_WEIGHT_UNCERTAINTY_SCALE);

        double rebalancedScore = observedWeight > 1e-6
                ? clamp(observedWeightedSum / observedWeight)
                : 50.0;

        return new CalibrationResult(uncertaintyMargin, round1(rebalancedScore), round1(observedWeight * 100.0));
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(100.0, value));
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    public record CalibrationResult(
            double uncertaintyMargin,
            double rebalancedScore,
            double observedWeightPercent
    ) {
    }
}
