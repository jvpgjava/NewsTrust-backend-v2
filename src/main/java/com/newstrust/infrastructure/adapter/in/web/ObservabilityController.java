package com.newstrust.infrastructure.adapter.in.web;

import com.newstrust.domain.port.in.GetObservabilityMetricsUseCase;
import com.newstrust.infrastructure.adapter.in.web.dto.ObservabilityResponse;
import com.newstrust.infrastructure.adapter.in.web.openapi.ObservabilityApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/metrics")
public class ObservabilityController implements ObservabilityApi {

    private final GetObservabilityMetricsUseCase observabilityMetricsUseCase;

    public ObservabilityController(GetObservabilityMetricsUseCase observabilityMetricsUseCase) {
        this.observabilityMetricsUseCase = observabilityMetricsUseCase;
    }

    @Override
    @GetMapping("/observability")
    public ResponseEntity<ObservabilityResponse> getObservability() {
        return ResponseEntity.ok(ObservabilityResponse.fromDomain(observabilityMetricsUseCase.snapshot()));
    }
}
