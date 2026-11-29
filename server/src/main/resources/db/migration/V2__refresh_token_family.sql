ALTER TABLE refresh_token ADD COLUMN family_id UUID;

CREATE INDEX ix_refresh_token_family ON refresh_token (family_id);
