-- Database-backed monotonic audit sequence for deterministic chain ordering.
CREATE SEQUENCE IF NOT EXISTS audit_event_seq;
ALTER TABLE audit_event ADD COLUMN seq BIGINT;
UPDATE audit_event SET seq = nextval('audit_event_seq') WHERE seq IS NULL;
ALTER TABLE audit_event ALTER COLUMN seq SET DEFAULT nextval('audit_event_seq');
CREATE UNIQUE INDEX IF NOT EXISTS audit_event_seq_uidx ON audit_event(seq);
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='taxos_runtime') THEN
    EXECUTE 'GRANT USAGE, SELECT ON SEQUENCE audit_event_seq TO taxos_runtime';
  END IF;
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='taxos_maintenance') THEN
    EXECUTE 'GRANT SELECT ON SEQUENCE audit_event_seq TO taxos_maintenance';
  END IF;
END $$;
