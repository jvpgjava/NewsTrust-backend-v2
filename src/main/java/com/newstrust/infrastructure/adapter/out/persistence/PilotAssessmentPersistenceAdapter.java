package com.newstrust.infrastructure.adapter.out.persistence;

import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.port.out.PilotAssessmentRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class PilotAssessmentPersistenceAdapter implements PilotAssessmentRepositoryPort {

    private final PilotAssessmentJpaRepository jpaRepository;

    public PilotAssessmentPersistenceAdapter(PilotAssessmentJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public PilotAssessment save(PilotAssessment assessment) {
        return jpaRepository.save(PilotAssessmentEntity.fromDomain(assessment)).toDomain();
    }

    @Override
    public Optional<PilotAssessment> findById(UUID id) {
        return jpaRepository.findById(id).map(PilotAssessmentEntity::toDomain);
    }

    @Override
    public List<PilotAssessment> findAll() {
        return jpaRepository.findAll().stream().map(PilotAssessmentEntity::toDomain).toList();
    }

    @Override
    public List<PilotAssessment> findBySessionCode(String sessionCode) {
        return jpaRepository.findBySessionCodeOrderByCreatedAtDesc(sessionCode).stream()
                .map(PilotAssessmentEntity::toDomain)
                .toList();
    }
}
