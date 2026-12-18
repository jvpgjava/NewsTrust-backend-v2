package com.newstrust.domain.port.out;

import com.newstrust.domain.model.PilotAssessment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PilotAssessmentRepositoryPort {

    PilotAssessment save(PilotAssessment assessment);

    Optional<PilotAssessment> findById(UUID id);

    List<PilotAssessment> findAll();

    List<PilotAssessment> findBySessionCode(String sessionCode);
}
