ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS origin VARCHAR(20);
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS is_local BOOLEAN DEFAULT FALSE;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS em_observacao BOOLEAN DEFAULT FALSE;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS visibility VARCHAR(20) DEFAULT 'PUBLISHED';
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS merged_into_id BIGINT;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS category VARCHAR(120);
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS is_chain BOOLEAN DEFAULT FALSE;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS destination_id BIGINT;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS permanently_closed BOOLEAN DEFAULT FALSE;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS google_synced_at TIMESTAMP;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS google_expires_at TIMESTAMP;
ALTER TABLE registration.place ADD COLUMN IF NOT EXISTS expires_at TIMESTAMP;

UPDATE registration.place
SET origin = 'GOOGLE',
    is_local = FALSE,
    em_observacao = FALSE,
    visibility = 'PUBLISHED',
    is_chain = FALSE,
    permanently_closed = FALSE,
    google_synced_at = CAST(created_date AS TIMESTAMP),
    google_expires_at = CAST(created_date AS TIMESTAMP) + INTERVAL '30' DAY
WHERE origin IS NULL;

ALTER TABLE registration.place ALTER COLUMN origin SET NOT NULL;
ALTER TABLE registration.place ALTER COLUMN is_local SET NOT NULL;
ALTER TABLE registration.place ALTER COLUMN em_observacao SET NOT NULL;
ALTER TABLE registration.place ALTER COLUMN visibility SET NOT NULL;
ALTER TABLE registration.place ALTER COLUMN is_chain SET NOT NULL;
ALTER TABLE registration.place ALTER COLUMN permanently_closed SET NOT NULL;

ALTER TABLE registration.place
    ADD CONSTRAINT fk_place_merged_into FOREIGN KEY (merged_into_id) REFERENCES registration.place (id);
