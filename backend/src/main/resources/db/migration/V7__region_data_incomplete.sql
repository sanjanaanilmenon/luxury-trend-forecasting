-- True when some requests of the last pull failed, so the region is retried soon instead of after a week.
ALTER TABLE region_data ADD COLUMN incomplete BOOLEAN NOT NULL DEFAULT FALSE;
