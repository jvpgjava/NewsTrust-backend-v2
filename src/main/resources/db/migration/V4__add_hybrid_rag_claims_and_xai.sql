-- Migracao V4: busca hibrida full-text em portugues (tsvector + GIN), alegacoes
-- atomicas verificadas (SAFE/FactScore), destaques inline no texto (XAI), detector
-- de anacronismo temporal e margem de incerteza / calibracao proporcional.

ALTER TABLE news_analysis
    ADD COLUMN search_vector       TSVECTOR GENERATED ALWAYS AS (
        to_tsvector('portuguese', coalesce(title, '') || ' ' || coalesce(content, ''))
    ) STORED,
    ADD COLUMN anachronism_warning TEXT,
    ADD COLUMN uncertainty_margin  DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    ADD COLUMN rebalanced_score    DOUBLE PRECISION;

CREATE INDEX news_analysis_search_vector_gin_idx ON news_analysis USING gin (search_vector);

CREATE TABLE news_analysis_atomic_claim (
    news_analysis_id UUID         NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    position         INTEGER      NOT NULL,
    claim            TEXT         NOT NULL,
    verifiable       BOOLEAN      NOT NULL,
    verdict          VARCHAR(30)  NOT NULL,
    evidence_summary TEXT         NOT NULL,
    source_url       TEXT         NOT NULL,
    source_domain    VARCHAR(255) NOT NULL,
    PRIMARY KEY (news_analysis_id, position)
);

CREATE TABLE news_analysis_highlight (
    news_analysis_id UUID         NOT NULL REFERENCES news_analysis (id) ON DELETE CASCADE,
    position         INTEGER      NOT NULL,
    start_index      INTEGER      NOT NULL,
    end_index        INTEGER      NOT NULL,
    matched_text     TEXT         NOT NULL,
    category         VARCHAR(120) NOT NULL,
    explanation      TEXT         NOT NULL,
    PRIMARY KEY (news_analysis_id, position)
);
