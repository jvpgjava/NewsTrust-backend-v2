package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.BatchEvaluationReport;
import com.newstrust.domain.model.NewsComparisonResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public final class AdvancedAnalysisDtos {

    private AdvancedAnalysisDtos() {
    }

    public record CompareNewsRequest(
            @NotNull @Valid NewsContentAnalysisRequest left,
            @NotNull @Valid NewsContentAnalysisRequest right
    ) {
    }

    public record CompareNewsResponse(
            NewsContentAnalysisResponse left,
            NewsContentAnalysisResponse right,
            double scoreDelta,
            double reputationDelta,
            double textDelta,
            double verificationDelta,
            double disseminationDelta,
            String summary
    ) {
        public static CompareNewsResponse from(NewsComparisonResult r) {
            return new CompareNewsResponse(
                    NewsContentAnalysisResponse.from(r.left()),
                    NewsContentAnalysisResponse.from(r.right()),
                    r.scoreDelta(),
                    r.reputationDelta(),
                    r.textDelta(),
                    r.verificationDelta(),
                    r.disseminationDelta(),
                    r.summary()
            );
        }
    }

    public record BatchItemRequest(
            @NotNull @Valid NewsContentAnalysisRequest item,
            Boolean expectedReliable
    ) {
    }

    public record BatchEvaluationRequest(
            @NotEmpty(message = "items nao pode ser vazio") List<@Valid BatchItemRequest> items
    ) {
    }

    public record BatchItemOutcomeResponse(
            NewsContentAnalysisResponse analysis,
            Boolean expectedReliable,
            boolean predictedReliable,
            Boolean matchedExpected
    ) {
    }

    public record BatchEvaluationResponse(
            List<BatchItemOutcomeResponse> items,
            int totalCount,
            int labeledCount,
            Double accuracy,
            Double precisionFalse,
            Double recallFalse,
            Double f1False,
            Double precisionReliable,
            Double recallReliable,
            Double f1Reliable,
            Double macroF1,
            int tpFalse,
            int fnFalse,
            int tpReliable,
            int fnReliable
    ) {
        public static BatchEvaluationResponse from(BatchEvaluationReport r) {
            return new BatchEvaluationResponse(
                    r.items().stream()
                            .map(o -> new BatchItemOutcomeResponse(
                                    NewsContentAnalysisResponse.from(o.analysis()),
                                    o.expectedReliable(),
                                    o.predictedReliable(),
                                    o.matchedExpected()))
                            .toList(),
                    r.totalCount(), r.labeledCount(),
                    r.accuracy(), r.precisionFalse(), r.recallFalse(), r.f1False(),
                    r.precisionReliable(), r.recallReliable(), r.f1Reliable(), r.macroF1(),
                    r.tpFalse(), r.fnFalse(), r.tpReliable(), r.fnReliable()
            );
        }
    }
}
