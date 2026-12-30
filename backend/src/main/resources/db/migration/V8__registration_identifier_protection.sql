-- Registration identifiers: replace plain SHA-256 (reversible by brute force with last4)
-- with an HMAC lookup value (key outside the DB) plus AES-GCM ciphertext (separate key).
-- Legacy rows cannot be converted (SHA-256 is one-way). Only synthetic rows may exist at this
-- point; refuse to run if any non-synthetic registration is present.
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM registration WHERE synthetic IS NOT TRUE) THEN
    RAISE EXCEPTION 'V8 aborted: non-synthetic registration rows present; migrate them manually';
  END IF;
END $$;
DELETE FROM registration;
ALTER TABLE registration DROP CONSTRAINT IF EXISTS registration_reg_type_identifier_hash_key;
ALTER TABLE registration DROP COLUMN identifier_hash;
ALTER TABLE registration ADD COLUMN identifier_lookup VARCHAR(64) NOT NULL;
ALTER TABLE registration ADD COLUMN identifier_ciphertext TEXT NOT NULL;
ALTER TABLE registration ADD COLUMN key_version SMALLINT NOT NULL DEFAULT 1;
ALTER TABLE registration ADD CONSTRAINT ck_registration_status CHECK (status IN ('ACTIVE','ARCHIVED'));
-- One ACTIVE registration per identifier office-wide; archived ones no longer block re-adding.
CREATE UNIQUE INDEX ux_registration_active_lookup ON registration(reg_type, identifier_lookup) WHERE status = 'ACTIVE';
CREATE INDEX idx_registration_business ON registration(business_id);
