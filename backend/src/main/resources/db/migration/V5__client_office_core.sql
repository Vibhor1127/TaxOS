CREATE TABLE client (
  id UUID PRIMARY KEY, display_name VARCHAR(200) NOT NULL,
  normalized_name VARCHAR(200) NOT NULL, client_type VARCHAR(30) NOT NULL DEFAULT 'INDIVIDUAL',
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', synthetic BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE INDEX idx_client_normalized ON client(normalized_name);
CREATE TABLE business (
  id UUID PRIMARY KEY, client_id UUID NOT NULL REFERENCES client(id),
  legal_name VARCHAR(200) NOT NULL, trade_name VARCHAR(200), status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  synthetic BOOLEAN NOT NULL DEFAULT TRUE, version BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE contact (
  id UUID PRIMARY KEY, client_id UUID NOT NULL REFERENCES client(id),
  name VARCHAR(200) NOT NULL, email VARCHAR(200), phone VARCHAR(30),
  is_primary BOOLEAN NOT NULL DEFAULT FALSE, synthetic BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE registration (
  id UUID PRIMARY KEY, business_id UUID NOT NULL REFERENCES business(id),
  reg_type VARCHAR(20) NOT NULL, identifier_hash VARCHAR(64) NOT NULL,
  identifier_last4 VARCHAR(4), status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  synthetic BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(reg_type, identifier_hash));
CREATE TABLE office_task (
  id UUID PRIMARY KEY, client_id UUID REFERENCES client(id), title VARCHAR(300) NOT NULL,
  assignee_id UUID, status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  priority VARCHAR(10) NOT NULL DEFAULT 'NORMAL', due_date DATE,
  version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE outbox_event (
  id UUID PRIMARY KEY, aggregate_type VARCHAR(50) NOT NULL, aggregate_id UUID NOT NULL,
  event_type VARCHAR(80) NOT NULL, payload TEXT NOT NULL, status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), published_at TIMESTAMPTZ);
CREATE TABLE idempotency_key (
  actor_id UUID NOT NULL, idem_key VARCHAR(128) NOT NULL, request_hash VARCHAR(64) NOT NULL,
  response_ref UUID, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(actor_id, idem_key));
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='taxos_runtime') THEN
    GRANT SELECT,INSERT,UPDATE,DELETE ON client,business,contact,registration,office_task,outbox_event,idempotency_key TO taxos_runtime;
  END IF;
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='taxos_maintenance') THEN
    GRANT SELECT ON client,business,contact,registration,office_task,outbox_event,idempotency_key TO taxos_maintenance;
  END IF;
END $$;
