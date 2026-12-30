-- Secondary content sources, article deduplication and brand attention (requirements sections 8.2, 9 and 12).

-- Defaults and nullability keep plain inserts into articles working.
ALTER TABLE articles ADD COLUMN fetched_at TIMESTAMPTZ NOT NULL DEFAULT now();
-- SHA-256 of the normalized title; finds the same story published under another URL.
ALTER TABLE articles ADD COLUMN title_hash VARCHAR(64);
CREATE INDEX idx_articles_title_hash ON articles (title_hash);
-- Not every feed dates its items, so pruning and daily counts use the fetch time as the fallback.
CREATE INDEX idx_articles_effective_at ON articles ((coalesce(published_at, fetched_at)));

-- Daily Wikipedia page views per brand. Kept apart from competitor_activity because views and article mentions are
-- different units, and keyed by brand (not competitor) so a brand tracked by many users is fetched once.
CREATE TABLE brand_attention (
    brand_key  VARCHAR(400) NOT NULL,
    date       DATE         NOT NULL,
    page_views BIGINT       NOT NULL,
    PRIMARY KEY (brand_key, date)
);

-- API sources are matched to their client by URL, so keep these in step with the clients in the content package.
INSERT INTO sources (name, type, url, credibility_weight) VALUES
    ('Business of Fashion', 'RSS', 'https://www.businessoffashion.com/arc/outboundfeeds/rss/?outputType=xml', 1.0),
    ('WWD', 'RSS', 'https://wwd.com/feed/', 1.0),
    ('Vogue', 'RSS', 'https://www.vogue.com/feed/rss', 0.9),
    ('Highsnobiety', 'RSS', 'https://www.highsnobiety.com/feeds/rss', 0.8),
    ('Wikimedia', 'API', 'https://wikimedia.org', 0.6),
    ('YouTube', 'API', 'https://www.youtube.com', 0.4),
    ('Reddit', 'API', 'https://www.reddit.com', 0.3)
ON CONFLICT (url) DO NOTHING;
