package com.newstrust.infrastructure.adapter.in.web.openapi;

import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotAssessmentRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotAssessmentResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotContestationRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotMetricsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

@Tag(name = "Modo Educacional / Piloto", description = "Registro de julgamento previo, contestacao, Kappa de Cohen e exportacao anonimizada")
@RequestMapping("/api/pilot")
public interface PilotAssessmentApi {

    @Operation(summary = "Registra o julgamento independente do estudante pareado a uma analise")
    @PostMapping("/assessments")
    ResponseEntity<PilotAssessmentResponse> recordJudgment(@Valid @RequestBody PilotAssessmentRequest request);

    @Operation(summary = "Registra contestacao fundamentada pelo estudante sobre o score do sistema")
    @PatchMapping("/assessments/{id}/contest")
    ResponseEntity<PilotAssessmentResponse> contest(
            @PathVariable UUID id,
            @Valid @RequestBody PilotContestationRequest request);

    @Operation(summary = "Retorna concordancia observada, Kappa de Cohen e tabela de contingencia 3x3")
    @GetMapping("/metrics")
    PilotMetricsResponse metrics(@RequestParam(required = false) String sessionCode);

    @Operation(summary = "Exporta registros anonimizados em CSV para analise estatistica")
    @GetMapping(value = "/export.csv", produces = "text/csv; charset=UTF-8")
    ResponseEntity<String> exportCsv(@RequestParam(required = false) String sessionCode);
}
