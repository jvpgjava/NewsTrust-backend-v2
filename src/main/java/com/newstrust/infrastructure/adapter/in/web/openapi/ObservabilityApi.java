package com.newstrust.infrastructure.adapter.in.web.openapi;

import com.newstrust.infrastructure.adapter.in.web.dto.ObservabilityResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Observabilidade", description = "Telemetria de guardrails, latencias, distribuicao de risco e piloto")
public interface ObservabilityApi {

    @Operation(
            summary = "Consultar metricas de observabilidade e guardrails",
            description = "Retorna contagem de analises, deteccoes de prompt injection, fallbacks da guarda de saida, latencias medias e Kappa de Cohen."
    )
    ResponseEntity<ObservabilityResponse> getObservability();
}
