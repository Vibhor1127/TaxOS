-- MFA hardening: bound/expiring pending enrollment, replay + rate-limit state
ALTER TABLE mfa_credential ADD COLUMN pending_session_id UUID;
ALTER TABLE mfa_credential ADD COLUMN pending_expires_at TIMESTAMPTZ;
ALTER TABLE mfa_credential ADD COLUMN last_used_counter BIGINT NOT NULL DEFAULT -1;
ALTER TABLE mfa_credential ADD COLUMN failed_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE mfa_credential ADD COLUMN locked_until TIMESTAMPTZ;

-- Guardian provenance
ALTER TABLE guardian_decision ADD COLUMN actor_id UUID;
ALTER TABLE guardian_decision ADD COLUMN resource_ref VARCHAR(200);
ALTER TABLE guardian_decision ADD COLUMN policy_version VARCHAR(40) NOT NULL DEFAULT 'guardian-policy-v1';
ALTER TABLE guardian_decision ADD COLUMN simulation BOOLEAN NOT NULL DEFAULT TRUE;

-- Tamper-evident audit hash chain (append-only + chained; external anchoring tracked in TD-07)
ALTER TABLE audit_event ADD COLUMN prev_hash VARCHAR(128);
ALTER TABLE audit_event ADD COLUMN entry_hash VARCHAR(128);

-- Maintenance role: least-privilege read for backup (no write, no DDL, no ownership)
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='taxos_maintenance') THEN
    EXECUTE 'GRANT USAGE ON SCHEMA public TO taxos_maintenance';
    EXECUTE 'GRANT SELECT ON ALL TABLES IN SCHEMA public TO taxos_maintenance';
    EXECUTE 'GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO taxos_maintenance';
    EXECUTE 'ALTER DEFAULT PRIVILEGES FOR ROLE taxos_migration IN SCHEMA public GRANT SELECT ON TABLES TO taxos_maintenance';
  END IF;
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='taxos_runtime') THEN
    EXECUTE 'GRANT USAGE ON SCHEMA public TO taxos_runtime';
  END IF;
END $$;
