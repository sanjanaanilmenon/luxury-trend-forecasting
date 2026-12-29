-- Monthly request counter per trends provider, so the free quota is never exceeded (requirements section 9.1).
CREATE TABLE provider_usage (
    provider      VARCHAR(40) NOT NULL,
    month         DATE        NOT NULL,
    request_count INTEGER     NOT NULL,
    PRIMARY KEY (provider, month)
);
