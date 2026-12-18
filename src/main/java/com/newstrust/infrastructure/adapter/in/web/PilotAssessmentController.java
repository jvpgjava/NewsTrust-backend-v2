package com.newstrust.infrastructure.adapter.in.web;

import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.port.in.ManagePilotAssessmentUseCase;
import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotAssessmentRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotAssessmentResponse;
import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotContestationRequest;
import com.newstrust.infrastructure.adapter.in.web.dto.PilotDtos.PilotMetricsResponse;
import com.newstrust.infrastructure.adapter.in.web.openapi.PilotAssessmentApi;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class PilotAssessmentController implements PilotAssessmentApi {

    private final ManagePilotAssessmentUseCase pilotUseCase;

    public PilotAssessmentController(ManagePilotAssessmentUseCase pilotUseCase) {
        this.pilotUseCase = pilotUseCase;
    }

    @Override
    public ResponseEntity<PilotAssessmentResponse> recordJudgment(PilotAssessmentRequest request) {
        PilotAssessment saved = pilotUseCase.recordJudgment(
                request.newsAnalysisId(),
                request.sessionCode(),
                request.humanJudgment(),
                request.humanJustification(),
                request.humanSubmittedAt()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(PilotAssessmentResponse.from(saved));
    }

    @Override
    public ResponseEntity<PilotAssessmentResponse> contest(UUID id, PilotContestationRequest request) {
        PilotAssessment updated = pilotUseCase.contest(id, request.contestationReason());
        return ResponseEntity.ok(PilotAssessmentResponse.from(updated));
    }

    @Override
    public PilotMetricsResponse metrics(String sessionCode) {
        return PilotMetricsResponse.from(pilotUseCase.computeMetrics(sessionCode));
    }

    @Override
    public ResponseEntity<String> exportCsv(String sessionCode) {
        String csv = pilotUseCase.exportAnonymizedCsv(sessionCode);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"newstrust-pilot-assessments.csv\"")
                .body(csv);
    }
}
