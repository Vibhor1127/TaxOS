# Relational data model (initial design, Milestone 0)

PostgreSQL is the transactional source of truth. This is the target shape for Milestones 1–3; each table lands via Flyway migration with constraints and tests in its milestone — existence here does not mean implemented. Conventions: UUID primary keys, `created_at`/`updated_at` (timestamptz, UTC stored, Asia/Kolkata displayed), optimistic locking `version` on mutable aggregates, soft status fields instead of hard deletes for office records, foreign keys everywhere, unique constraints for natural keys, check constraints for state enums and non-negative amounts where domain-true, money as `numeric(19,2)` unless a calculation defines finer scale, sensitive identifiers stored only where necessary with masked presentation and access audit.

## Identity and access (M1)

- `app_user` (id, email unique, password_hash, display_name, status, mfa_secret_ref, failed_login_count, locked_until)
- `role` / `user_role` — ADMIN, STAFF initially; permissions checked in code, roles are coarse grants only
- `user_session` (id, user_id, token_hash, created/expires/revoked, ip/user-agent summary)
- `access_grant` (user_id, resource_type CLIENT|MATTER|BUSINESS, resource_id, grant_level, granted_by, expires_at) — matter/client-level authorization
- `audit_event` (id, occurred_at, actor_user_id, actor_type, action, resource_type, resource_id, correlation_id, metadata_jsonb minimized, prev_hash, event_hash) — append-only

## Client and office core (M2)

- `client` (id, client_type INDIVIDUAL|BUSINESS, legal_name, display_name, status, preferred_language, communication_preferences_jsonb, calling_window, notes_restricted)
- `client_group` + `client_group_member`
- `business_entity` (id, client_id, legal_name, constitution_type, pan_ref masked/encrypted, status)
- `tax_registration` (id, business_entity_id, registration_type GST|IT|OTHER, gstin/pan reference, state_code, status, valid_from/to) — unique active GSTIN
- `contact_person` (id, client_id/business_id, name, relationship, phone, email, is_authorized_representative, consent flags per channel)
- `staff_profile` (user_id, designation, active)
- Duplicate detection: candidate matching on normalized name + PAN/GSTIN + phone/email into `duplicate_candidate` for controlled, audited merge — never auto-merge.

## Workflow, compliance, review (M3)

- `service_template` (id, service_code, version, definition_jsonb, active) + `template_checklist_item`
- `work_item` (id, template_id+version, client_id, business_id, registration_id, matter_ref, title, priority, assignee_id, due_at, preparation_state, review_state, filing_state, matter_state, communication_state, deadline_state, version)
- `work_checklist_item` (work_item_id, label, required, state, evidence_document_version_id)
- `work_dependency`, `work_comment`, `work_assignment_history`
- `obligation` (client/registration, service_code, period_type, financial_year, assessment_year, period_start/end, statutory_due_at, internal_due_at, rule_id+version, source_ref, status, superseded_by_id)
- `deadline_rule` (id, service_code, version, jurisdiction, effective_from/to, rule_definition, source_citation, verified_by, verified_at) — deterministic, sourced; LLM never authors rules
- `document` (id, owner client/business/matter refs, category, fy/ay, status, legal_hold, retention_until) + `document_version` (id, document_id, version_no, storage_ref, sha256, size, mime, uploaded_by, scan_status, supersedes_id) — originals immutable
- `document_request` (work_item/client, description, required_by, state, satisfied_by_version_id)
- `review_submission` (work_item_id, document_version_id, sha256, submitted_by, checklist_snapshot_jsonb, state)
- `approval` (submission_id, approver_id, decision, purpose, scope, conditions, decided_at, invalidated_at/reason) — material change ⇒ new version ⇒ approval invalid

## Communications, Guardian, jobs (M5+)

- `authorization` (purpose, scope_jsonb, granted_by, expires_at, revoked_at, standing boolean with bounds)
- `communication_draft` → `communication_action` (channel, recipient contact, template/script ref, authorization_id, guardian_decision, idempotency_key unique, state, provider_ref, attempts, scheduled_at, quiet-hours/consent snapshot)
- `guardian_decision_log` (action_id, policy_version, checks_jsonb, decision, decided_at)
- `job` (type, payload_jsonb minimized, state, run_at, attempts, lease_owner, lease_expires_at, fencing_token, idempotency_key, last_error) + `outbox_event` (aggregate, event_type, schema_version, payload, correlation_id, published_at)
- `emergency_control` (scope GLOBAL|CHANNEL, channel, paused, changed_by, reason)

## GST / Income Tax operations (M6–M7, after overlap audit)

- `return_workspace` (registration/client, return_type, period, state dimensions, acknowledgement_ref, filed_evidence_document_version_id)
- `reconciliation_run` (workspace, comparison_type, source_refs with hashes, tolerance_config, rounding_policy, state, created_by) + `reconciliation_exception` (class, tax_head, amount, source references, staff_explanation, reviewer_correction, state)
- `it_workpaper` (client, assessment_year, category, amounts with provenance, review state)

## BlackCoat mapping (mock now, M10 integration)

- `external_id_mapping` (system BLACKCOAT, entity_type, taxos_id, external_id, created_at) for organization/user/client/business/registration/matter/document/version/work-item/approval IDs. No shared tables, no direct database access.

## Integrity rules to test at the database level

Unique active GSTIN; approval references an existing submission whose hash matches the version; work-item state transitions validated in service layer **and** constrained by check constraints where feasible; audit table insert-only for application role; job idempotency keys unique; communication action cannot reach `SENT` without a Guardian `ALLOW` decision row; obligation statutory dates always carry rule version + source.

## Database roles and grants (required from M1)

- `taxos_migration`: schema owner, DDL, Flyway only at deploy/migration time.
- `taxos_runtime`: application DML only; not schema owner; audit tables `INSERT`/`SELECT` only (no `UPDATE`/`DELETE`); no DDL/superuser.
- `taxos_maintenance`: restricted, audited backup/restore/break-glass role; not used routinely.
- `communication_action` additionally carries `claim_owner`, `claim_lease_expires_at`, `fencing_token`, `outcome_state` (`PENDING|CLAIMED|EXECUTING|SENT|OUTCOME_UNKNOWN|CANCEL_REQUESTED|CANCEL_CONFIRMED|FAILED`) to implement Guardian claim/idempotency semantics.
