-- Migracao V3: adiciona cobertura de evidencias, trilha de reprodutibilidade (trace)
-- em news_analysis e tabela pilot_assessment para o modo educacional / estudo piloto
-- com Kappa de Cohen e contestacao (artigo, Secoes 4.2, 4.3 e 4.4).

ALTER TABLE news_analysis
    ADD COLUMN evidence_coverage  VARCHAR(20)      NOT NULL DEFAULT 'LIMITED',
    ADD COLUMN scoring_profile    VARCHAR(40)      NOT NULL DEFAULT 'default',
    ADD COLUMN model_name         VARCHAR(80)      NOT NULL DEFAULT 'unknown',
    ADD COLUMN model_temperature  DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    ADD COLUMN prompt_version     VARCHAR(30)      NOT NULL DEFAULT 'v2.1',
    ADD COLUMN total_latency_ms   BIGINT           NOT NULL DEFAULT 0;

CREATE TABLE pilot_assessment (
    id                  UUID             PRIMARY KEY,
    news_analysis_id    UUID             NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    session_code        VARCHAR(80)      NOT NULL DEFAULT 'geral',
    human_judgment      VARCHAR(20)      NOT NULL,
    human_justification TEXT             NOT NULL DEFAULT '',
    system_risk_level   VARCHAR(20)      NOT NULL,
    system_score        DOUBLE PRECISION NOT NULL,
    contested           BOOLEAN          NOT NULL DEFAULT FALSE,
    contestation_reason TEXT             NOT NULL DEFAULT '',
    human_submitted_at  TIMESTAMPTZ      NOT NULL,
    created_at          TIMESTAMPTZ      NOT NULL DEFAULT now()
);

CREATE INDEX pilot_assessment_session_idx ON pilot_assessment (session_code, created_at DESC);
CREATE INDEX pilot_assessment_analysis_idx ON pilot_assessment (news_analysis_id);
