package com.newstrust.domain.port.in;

import com.newstrust.domain.model.BatchEvaluationItem;
import com.newstrust.domain.model.BatchEvaluationReport;

import java.util.List;

public interface EvaluateBatchUseCase {

    BatchEvaluationReport evaluateBatch(List<BatchEvaluationItem> items);
}
