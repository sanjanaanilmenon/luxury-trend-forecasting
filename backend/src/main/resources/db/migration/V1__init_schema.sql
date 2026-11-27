-- Initial schema (docs/requirements.md section 12).
-- Requires the pgvector extension (available on Neon and Supabase).
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE users (
    id             BIGSERIAL PRIMARY KEY,
    email          VARCHAR(320) NOT NULL UNIQUE,
    password_hash  VARCHAR(255) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    default_region VARCHAR(10)  NOT NULL DEFAULT 'US',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE sources (
    id                 BIGSERIAL PRIMARY KEY,
    name               VARCHAR(200)     NOT NULL,
    type               VARCHAR(20)      NOT NULL,
    url                VARCHAR(2048)    NOT NULL UNIQUE,
    credibility_weight DOUBLE PRECISION NOT NULL DEFAULT 1.0
);

CREATE TABLE articles (
    id           BIGSERIAL PRIMARY KEY,
    source_id    BIGINT        NOT NULL REFERENCES sources (id) ON DELETE CASCADE,
    url          VARCHAR(2048) NOT NULL UNIQUE,
    title        VARCHAR(1000) NOT NULL,
    content      TEXT,
    published_at TIMESTAMPTZ,
    embedding    vector(1536)
);
CREATE INDEX idx_articles_published_at ON articles (published_at);

CREATE TABLE trends (
    id            BIGSERIAL PRIMARY KEY,
    label         VARCHAR(200) NOT NULL UNIQUE,
    category      VARCHAR(20)  NOT NULL,
    first_seen_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE'
);

-- Weekly Google Trends interest. A region's series is replaced on each import, never appended.
CREATE TABLE trend_interest (
    id         BIGSERIAL PRIMARY KEY,
    trend_id   BIGINT           NOT NULL REFERENCES trends (id) ON DELETE CASCADE,
    week_start DATE             NOT NULL,
    region     VARCHAR(10)      NOT NULL,
    interest   DOUBLE PRECISION NOT NULL,
    CONSTRAINT uq_trend_interest UNIQUE (trend_id, region, week_start)
);
CREATE INDEX idx_trend_interest_region ON trend_interest (region);

-- Raw provider responses, cached for 7 days.
CREATE TABLE provider_responses (
    id          BIGSERIAL PRIMARY KEY,
    provider    VARCHAR(40) NOT NULL,
    request_key TEXT        NOT NULL,
    region      VARCHAR(10) NOT NULL,
    payload     JSONB       NOT NULL,
    fetched_at  TIMESTAMPTZ NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_provider_responses_lookup ON provider_responses (provider, request_key, expires_at);

CREATE TABLE trend_articles (
    trend_id   BIGINT           NOT NULL REFERENCES trends (id) ON DELETE CASCADE,
    article_id BIGINT           NOT NULL REFERENCES articles (id) ON DELETE CASCADE,
    relevance  DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (trend_id, article_id)
);

-- Scores are per region because they are computed from a region's interest series.
CREATE TABLE trend_scores (
    id         BIGSERIAL PRIMARY KEY,
    trend_id   BIGINT           NOT NULL REFERENCES trends (id) ON DELETE CASCADE,
    region     VARCHAR(10)      NOT NULL,
    scored_at  TIMESTAMPTZ      NOT NULL,
    score      DOUBLE PRECISION NOT NULL,
    components JSONB            NOT NULL
);
CREATE INDEX idx_trend_scores_latest ON trend_scores (region, trend_id, scored_at DESC);

CREATE TABLE competitors (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    brand_name VARCHAR(200) NOT NULL,
    aliases    TEXT[]       NOT NULL DEFAULT '{}',
    CONSTRAINT uq_competitor_brand UNIQUE (user_id, brand_name)
);

CREATE TABLE competitor_activity (
    id            BIGSERIAL PRIMARY KEY,
    competitor_id BIGINT  NOT NULL REFERENCES competitors (id) ON DELETE CASCADE,
    date          DATE    NOT NULL,
    mention_count INTEGER NOT NULL,
    z_score       DOUBLE PRECISION,
    CONSTRAINT uq_competitor_activity UNIQUE (competitor_id, date)
);

CREATE TABLE reports (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    status       VARCHAR(20) NOT NULL,
    region       VARCHAR(10) NOT NULL,
    content      TEXT,
    citations    JSONB,
    error        TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ
);
CREATE INDEX idx_reports_user ON reports (user_id, created_at DESC);
