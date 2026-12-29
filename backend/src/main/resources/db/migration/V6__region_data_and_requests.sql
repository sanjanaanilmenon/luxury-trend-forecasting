-- Where each region's interest series came from. Series from different providers, anchor terms or window lengths are
-- scaled differently, so a region holds only one kind at a time (requirements section 9.1).
CREATE TABLE region_data (
    region       VARCHAR(10)  PRIMARY KEY,
    provider     VARCHAR(40)  NOT NULL,
    anchor_term  VARCHAR(200),
    window_start DATE         NOT NULL,
    window_end   DATE         NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL
);

-- Existing series have no recorded origin; 'unknown' matches no provider, so the next complete pull replaces them.
INSERT INTO region_data (region, provider, window_start, window_end, updated_at)
SELECT i.region, 'unknown', min(i.week_start), max(i.week_start),
       coalesce((SELECT max(s.scored_at) FROM trend_scores s WHERE s.region = i.region), now())
FROM trend_interest i
GROUP BY i.region;

-- The new region a user asked for on a day (UTC). The key allows one per user per day.
CREATE TABLE region_requests (
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    requested_on DATE        NOT NULL,
    region       VARCHAR(10) NOT NULL,
    PRIMARY KEY (user_id, requested_on)
);
