-- Migracao V2: persiste insights explicaveis, sinais de inoculacao, evidencias
-- externas de verificacao cruzada, passos de leitura lateral e flags de guardrails.

ALTER TABLE news_analysis
    ADD COLUMN content_type              VARCHAR(30) NOT NULL DEFAULT 'UNCLEAR',
    ADD COLUMN prompt_injection_detected BOOLEAN     NOT NULL DEFAULT FALSE;

CREATE TABLE news_analysis_manipulation_signal (
    news_analysis_id UUID    NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    position         INTEGER NOT NULL,
    signal           TEXT    NOT NULL,
    PRIMARY KEY (news_analysis_id, position)
);

CREATE TABLE news_analysis_quality_signal (
    news_analysis_id UUID    NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    position         INTEGER NOT NULL,
    signal           TEXT    NOT NULL,
    PRIMARY KEY (news_analysis_id, position)
);

CREATE TABLE news_analysis_lateral_step (
    news_analysis_id UUID    NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    position         INTEGER NOT NULL,
    step             TEXT    NOT NULL,
    PRIMARY KEY (news_analysis_id, position)
);

CREATE TABLE news_analysis_guardrail_flag (
    news_analysis_id UUID        NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    position         INTEGER     NOT NULL,
    flag             VARCHAR(80) NOT NULL,
    PRIMARY KEY (news_analysis_id, position)
);

CREATE TABLE news_analysis_external_evidence (
    news_analysis_id     UUID         NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    position             INTEGER      NOT NULL,
    title                TEXT         NOT NULL,
    url                  TEXT         NOT NULL,
    domain               VARCHAR(255) NOT NULL,
    snippet              TEXT         NOT NULL,
    fact_checking_agency BOOLEAN      NOT NULL,
    stance               VARCHAR(30)  NOT NULL,
    PRIMARY KEY (news_analysis_id, position)
);
