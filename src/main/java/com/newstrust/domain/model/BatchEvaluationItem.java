package com.newstrust.domain.model;

import java.util.List;

public record BatchEvaluationItem(
        NewsContentSubmission submission,
        Boolean expectedReliable
) {
}
