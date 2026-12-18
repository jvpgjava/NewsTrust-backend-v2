package com.newstrust.infrastructure.adapter.out.persistence;

import com.newstrust.domain.model.PilotAssessment;
import com.newstrust.domain.model.RiskLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pilot_assessment")
public class PilotAssessmentEntity {

    @Id
    private UUID id;

    @Column(name = "news_analysis_id", nullable = false)
    private UUID newsAnalysisId;

    @Column(name = "session_code", nullable = false, length = 80)
    private String sessionCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "human_judgment", nullable = false, length = 20)
    private RiskLevel humanJudgment;

    @Column(name = "human_justification", nullable = false, columnDefinition = "TEXT")
    private String humanJustification;

    @Enumerated(EnumType.STRING)
    @Column(name = "system_risk_level", nullable = false, length = 20)
    private RiskLevel systemRiskLevel;

    @Column(name = "system_score", nullable = false)
    private double systemScore;

    @Column(name = "contested", nullable = false)
    private boolean contested;

    @Column(name = "contestation_reason", nullable = false, columnDefinition = "TEXT")
    private String contestationReason;

    @Column(name = "human_submitted_at", nullable = false)
    private Instant humanSubmittedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PilotAssessmentEntity() {
        // JPA
    }

    public static PilotAssessmentEntity fromDomain(PilotAssessment assessment) {
        PilotAssessmentEntity e = new PilotAssessmentEntity();
        e.id = assessment.id();
        e.newsAnalysisId = assessment.newsAnalysisId();
        e.sessionCode = assessment.sessionCode();
        e.humanJudgment = assessment.humanJudgment();
        e.humanJustification = assessment.humanJustification();
        e.systemRiskLevel = assessment.systemRiskLevel();
        e.systemScore = assessment.systemScore();
        e.contested = assessment.contested();
        e.contestationReason = assessment.contestationReason();
        e.humanSubmittedAt = assessment.humanSubmittedAt();
        e.createdAt = assessment.createdAt();
        return e;
    }

    public PilotAssessment toDomain() {
        return new PilotAssessment(
                id, newsAnalysisId, sessionCode, humanJudgment, humanJustification,
                systemRiskLevel, systemScore, contested, contestationReason, humanSubmittedAt, createdAt
        );
    }
}
