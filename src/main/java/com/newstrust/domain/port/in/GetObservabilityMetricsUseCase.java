package com.newstrust.domain.port.in;

import com.newstrust.domain.model.ObservabilitySnapshot;

public interface GetObservabilityMetricsUseCase {

    ObservabilitySnapshot snapshot();
}
