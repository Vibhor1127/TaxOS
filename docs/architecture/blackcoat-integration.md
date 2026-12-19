# BlackCoat V2 integration contract — DRAFT (mock-first)

Status: **proposed**. None of these endpoints/events exist yet. Actual integration (Milestone 10) requires explicit owner approval, both systems sufficiently mature, and validation against BlackCoat's then-current OpenAPI contracts. Until then TaxOS ships a mock adapter with contract tests, and remains fully useful with BlackCoat unavailable.

## Principles

- Independently deployable systems; versioned HTTPS APIs; no shared database tables; no direct DB access.
- Scoped, revocable, auditable service authentication; tenant/matter isolation; initiating human user preserved on every request.
- A TaxOS ADMIN does not automatically gain BlackCoat professional-approval authority; BlackCoat authority is checked in BlackCoat.
- Minimal payloads; raw confidential documents never travel inside event payloads; document transfer by authorized, expiring references with hash verification.
- Privacy gate parity: neither system routes a policy-blocked request through the other.
- Failure isolation: BlackCoat outage degrades legal-intelligence features only; office operations continue; requests queue with idempotency and visible status, never silent loss or blind retry of ambiguous outcomes.

## Identifier mapping

Stable TaxOS UUIDs mapped to BlackCoat IDs for: organization, user, client, business entity, tax registration, matter, document, document version, work item, approval. Mapping table owned by TaxOS (`external_id_mapping`); unmapped or conflicting IDs are hard errors, not guesses.

## Proposed capabilities (versioned, e.g. `/integration/v1/...`)

| Capability | Direction | Purpose |
|---|---|---|
| Create/link legal matter from client+business | TaxOS → BlackCoat | Notice received in office workflow becomes a legal matter |
| Authorized document reference transfer | TaxOS → BlackCoat | Notice/order/evidence enters document intelligence with hash |
| Matter status / investigation progress | BlackCoat → TaxOS | Office dashboard and task coordination |
| Missing-evidence requirements | BlackCoat → TaxOS | Generates TaxOS document requests/tasks and authorized reminders |
| Notice analysis / investigation request | TaxOS → BlackCoat | Explicit, authorized, scoped |
| Legal research request | TaxOS → BlackCoat | Bounded, professional-context only |
| Draft status / approved export reference | BlackCoat → TaxOS | Exact approved version reference; approval stays in BlackCoat |
| Hearing / deadline proposals | BlackCoat → TaxOS | Proposals only; TaxOS verifies before creating obligations |
| Review workspace navigation | TaxOS UI → BlackCoat UI | Deep link with mapped matter ID, no duplicated legal UI |

## Proposed events (transactional outbox, at-least-once + dedup)

`legal_matter.created`, `document.received`, `document.processing_completed`, `document.quarantined`, `investigation.completed`, `missing_evidence.identified`, `client_clarification.required`, `advocate_review.requested`, `approval.invalidated`, `draft.approved`, `appeal_stage.updated`, `deadline.proposed`, `deadline.verified`, `matter.closed`.

Every event: `event_id`, `schema_version`, `occurred_at`, `correlation_id`, `causation_id`, `actor` (human + service), entity references (IDs only), minimal state summary. Consumers must be idempotent; ordering is not assumed across aggregates; schema changes are additive within a version.

## Mock adapter (Milestones 1–9)

`integrations.blackcoat` exposes the same internal interface with an in-memory/mock implementation returning clearly-labelled simulated statuses, deterministic fixtures for contract tests, and a feature flag (`taxos.blackcoat.mode=mock|disabled|live`, default `disabled`/`mock` in dev, never `live` without owner approval and configured credentials). UI must label mock-sourced data as simulated.

## End-to-end target (future)

Notice arrives → staff associates it with client in TaxOS → authorized matter creation in BlackCoat → BlackCoat investigates (identity, jurisdiction, chronology, amounts, procedural defects) → case brief + missing evidence → TaxOS tasks + Guardian-authorized client reminders → documents received and linked → BlackCoat reconciliation/investigation → point-wise advocate review → draft on explicit request → exact-version approval in BlackCoat → TaxOS reflects progress/obligations → filing under authorized human control → orders/hearings flow back into office workflow.
