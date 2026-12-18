package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.ScoreWeights;

public record ScoreWeightsResponse(
        double reputationWeight,
        double textualConsistencyWeight,
        double crossVerificationWeight,
        double disseminationWeight
) {

    public static ScoreWeightsResponse from(ScoreWeights weights) {
        return new ScoreWeightsResponse(
                weights.reputationWeight(),
                weights.textualConsistencyWeight(),
                weights.crossVerificationWeight(),
                weights.disseminationWeight()
        );
    }
}
