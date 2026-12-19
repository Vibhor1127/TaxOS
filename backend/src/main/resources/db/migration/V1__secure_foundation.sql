CREATE TABLE app_user (
  id UUID PRIMARY KEY, username VARCHAR(80) NOT NULL UNIQUE,
  password_hash VARCHAR(120) NOT NULL, role VARCHAR(20) NOT NULL CHECK (role IN ('ADMIN','STAFF')),
  enabled BOOLEAN NOT NULL DEFAULT TRUE, failed_logins INT NOT NULL DEFAULT 0,
  locked_until TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE user_session (
  id UUID PRIMARY KEY, user_id UUID NOT NULL REFERENCES app_user(id),
  token_hash VARCHAR(128) NOT NULL UNIQUE, csrf_token VARCHAR(128) NOT NULL,
  state VARCHAR(30) NOT NULL CHECK (state IN ('ACTIVE','MFA_PENDING','MFA_ENROLLMENT_REQUIRED')),
  expires_at TIMESTAMPTZ NOT NULL, revoked_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE mfa_credential (
  user_id UUID PRIMARY KEY REFERENCES app_user(id), secret_encrypted TEXT NOT NULL,
  pending_secret_encrypted TEXT, enabled BOOLEAN NOT NULL DEFAULT FALSE,
  enrolled_at TIMESTAMPTZ, updated_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE mfa_recovery_code (
  id UUID PRIMARY KEY, user_id UUID NOT NULL REFERENCES app_user(id),
  code_hash VARCHAR(128) NOT NULL, used_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE sample_resource (
  id UUID PRIMARY KEY, name VARCHAR(160) NOT NULL, state VARCHAR(40) NOT NULL DEFAULT 'DRAFT',
  synthetic BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE resource_grant (
  id UUID PRIMARY KEY, user_id UUID NOT NULL REFERENCES app_user(id),
  resource_type VARCHAR(60) NOT NULL, resource_id UUID NOT NULL,
  permission VARCHAR(40) NOT NULL, UNIQUE(user_id,resource_type,resource_id,permission));
CREATE TABLE audit_event (
  id UUID PRIMARY KEY, correlation_id VARCHAR(80) NOT NULL, actor_id UUID,
  event_type VARCHAR(80) NOT NULL, outcome VARCHAR(30) NOT NULL,
  detail VARCHAR(500) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE guardian_setting (
  id INT PRIMARY KEY CHECK (id=1), emergency_paused BOOLEAN NOT NULL DEFAULT FALSE,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now());
INSERT INTO guardian_setting(id) VALUES (1);
CREATE TABLE guardian_decision (
  id UUID PRIMARY KEY, correlation_id VARCHAR(80) NOT NULL, action_type VARCHAR(80) NOT NULL,
  decision VARCHAR(20) NOT NULL CHECK (decision IN ('ALLOW','DENY')),
  reason VARCHAR(500) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
