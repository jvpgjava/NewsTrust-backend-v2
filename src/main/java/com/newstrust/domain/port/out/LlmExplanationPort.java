package com.newstrust.domain.port.out;

import com.newstrust.domain.model.CredibilityScore;
import com.newstrust.domain.model.CrossVerificationResult;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.model.PedagogicalExplanation;
import com.newstrust.domain.model.SimilarNewsMatch;
import com.newstrust.domain.model.SourceReputation;
import com.newstrust.domain.model.TextAnalysisReport;

import java.util.List;

/**
 * Gera explicacoes textuais pedagogicas e passos de leitura lateral a partir do
 * contexto verificado. Nunca altera nem recalcula o score deterministico.
 */
public interface LlmExplanationPort {

    List<String> explain(NewsContentSubmission submission, CredibilityScore deterministicScore,
                          List<SimilarNewsMatch> similarNews);

    default PedagogicalExplanation explainWithContext(
            NewsContentSubmission submission,
            CredibilityScore deterministicScore,
            TextAnalysisReport textReport,
            CrossVerificationResult crossVerification,
            SourceReputation sourceReputation
    ) {
        List<String> legacy = explain(submission, deterministicScore, crossVerification.relevantInternalMatches());
        return new PedagogicalExplanation(legacy, List.of(), List.of());
    }
}
