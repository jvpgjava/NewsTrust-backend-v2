package com.newstrust.infrastructure.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PilotAssessmentJpaRepository extends JpaRepository<PilotAssessmentEntity, UUID> {

    List<PilotAssessmentEntity> findBySessionCodeOrderByCreatedAtDesc(String sessionCode);
}
