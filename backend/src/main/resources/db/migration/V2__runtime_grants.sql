-- Runtime role: DML only, never schema owner, audit append-only.
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='taxos_runtime') THEN
    EXECUTE 'GRANT SELECT,INSERT,UPDATE,DELETE ON app_user,user_session,mfa_credential,mfa_recovery_code,sample_resource,resource_grant,guardian_setting TO taxos_runtime';
    EXECUTE 'GRANT SELECT,INSERT ON audit_event,guardian_decision TO taxos_runtime';
    EXECUTE 'REVOKE UPDATE,DELETE ON audit_event,guardian_decision FROM taxos_runtime';
  END IF;
END $$;
