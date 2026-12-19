# Requirements specification (Milestone 0 baseline)

Source: owner master directive and BlackCoat V2 handover, 18–19 December 2026. This document records intent; implementation status lives in `project-progress.md` and `traceability-matrix.md`. Statutory references below are workflow context, not verified legal rules — each rule must be verified against the applicable version before it drives behaviour.

## Context and constraints

- Small Indian taxation/legal office: ~300–500 clients, 1–3 staff, one advocate as final professional authority, one developer.
- Work: GST litigation, monthly/quarterly/annual GST returns and reconciliation, GST registration, Income Tax return preparation/assessments/appeals, High Court and tribunal matters, legal drafting, audit-related work, business registrations, client communication/documentation.
- Existing tools (GST/Income Tax portals, iTax, Taxonation.ai, Gmail, WhatsApp Business, Word, Excel) remain available as fallback until TaxOS demonstrates reliability. TaxOS improves workflow gradually; it must not disrupt ongoing professional work or become a single point of failure.
- BlackCoat V2 (separate repo, active development) owns legal intelligence; TaxOS owns office operations. See `architecture/module-ownership.md`.

## Functional requirements by capability

### Client and office core
Centralized registry for individual/business clients, client groups, multiple businesses per client, multiple GST registrations per business, PAN/GSTIN relationships, authorized representatives, contacts, communication/language/calling-window preferences, engagement history, client-specific obligations, document requirements, matter references, active/inactive status, duplicate detection and controlled merging. A GSTIN is not an unrelated client. Mask sensitive identifiers; minimize personal data.

### Identity and access
Two initial human roles — **ADMIN** (advocate: assign, review, approve/reject/request corrections, authorize external communications/calls/filing handoffs, manage staff permissions, review audit, emergency controls) and **STAFF** (assigned clients/matters, upload, prepare, request communications, submit for review, track deadlines; cannot approve own work or independently authorize restricted external actions). Matter-level authorization in addition to RBAC; server-side enforcement; developer access does not imply access to confidential records; least-privilege service identities.

### Workflow engine
Versioned, service-specific templates (no single universal workflow): creation, assignment/reassignment, priorities, checklists, dependencies, due dates, recurrence, comments, workload, escalation, review requests, correction cycles, completion, archival. Separate state dimensions for preparation, professional review, filing/external submission, matter status, communication, and deadline status. Backend rejects invalid transitions.

### Maker–checker approval
Staff submits an exact document version; Admin approves/rejects/requests corrections; revised versions resubmitted; external filing needs separate authorization; acknowledgement evidence recorded. Each approval records approver, document version, SHA-256, timestamp, purpose, scope, conditions, checklist snapshot, decision history. Material changes invalidate approval; concurrency controls detect alteration during approval. Bounded batch approval and revocable standing authorizations only.

### Compliance and deadlines
Financial/assessment years, monthly/quarterly periods, client obligations, statutory/internal/filing/notice/appeal/hearing deadlines, extensions, superseded deadlines, pending verification. Every statutory calculation preserves source, assumptions, rule version; deterministic verified rules only. Configurable reminders/escalation; Indian office date display with unambiguous stored timestamps.

### GST operations and reconciliation
Workflows for registration/amendment/cancellation/revocation, GSTR-1, GSTR-3B, GSTR-2B analysis, IFF, CMP-08, GSTR-4, GSTR-9, GSTR-9C, refunds, LUT, audit, e-invoice/e-way bill assistance — each with eligibility, checklist, document requirements, review, completion evidence. Start with collection, preparation tracking, reconciliation, review, manual portal handoff; do not prematurely replace filing software.
Deterministic, explainable reconciliation: GSTR-1↔3B, purchase register↔2B, books↔returns, GSTR-9↔periodic returns, annual ITC/Table 8A, e-way bills↔supplies, ledgers, credit/debit notes, 9C workpapers. Month-wise and invoice-level matching, duplicates, missing items, tolerances, disputed amounts, tax-head-wise totals, exception classes, source references, staff explanations, reviewer corrections, Excel export. Exact decimal math, explicit rounding, provenance, financial-year-specific verified schemas. **Overlap audit vs BlackCoat litigation reconciliation is mandatory before duplicating financial logic** — reuse via governed interface where feasible; TaxOS adds operational/annual-return specifics.

### Income Tax operations
Return preparation, document collection, AIS/TIS review, 26AS reconciliation, Form 16, income/deduction and capital-gains workpapers, TDS records, assessment-year records, readiness, professional review, filing acknowledgement, compliance exceptions. Notices/assessments/appeals coordinated via matter references; legal investigation/drafting delegated to BlackCoat.

### Legal matter coordination (administration only)
GST/Income Tax litigation, appeals, tribunal, High Court, writs, notices, agreements, registrations, audit matters: clients, assignments, deadlines, hearings, document references, review requests, status, filing evidence, communications. No duplication of BlackCoat case analysis/evidence/drafting.

### Documents and knowledge
PDF/scans/Word/Excel/CSV/images/authorized attachments/portal downloads. Immutable originals, versioning, SHA-256, metadata, secure object storage, access control, malware scanning, type validation, upload limits, parser isolation, FY/AY classification, document requests, duplicate detection, legal holds, retention/archive, authorized export. Uncertain auto-classification needs confirmation; never associate a document to a client by filename/number familiarity alone; never overwrite evidence.
Office knowledge: checklists, procedures, approved skeletons, standard correspondence, Word/Excel templates, training material, professional feedback — separated from confidential matter data.

### Communications
Gmail (official account, supported OAuth, minimal scopes): outbound document requests, deadline/hearing reminders, clarifications, completion notifications, authorized sharing, approved fee reminders; later governed inbound (attachment/notice detection, association proposals, summarization, urgency, proposed tasks). Drafting, authorization, sending kept separate; recipient validation, idempotency, delivery tracking, revocation, retry limits; inbound content is untrusted, never executable instructions.
WhatsApp Business (official mechanisms only): reminders, acknowledgements, completion/hearing/registration notifications, verified status, approved sharing. Consent/eligibility, approved templates, language preference, delivery tracking, duplicate suppression, quiet hours, retry limits, opt-out, human escalation, authorization rechecked before sending. Confirm existing number compatibility first; never unauthorized personal automation.
AI calling (future, controlled pilot after email/WhatsApp stability): missing-information collection and deadline reminders in Hindi/English/Hinglish, approved scripts/windows, consent, explicit authorization, attempt limits, outcome/commitment tracking, follow-up, opt-out, human escalation. Must disclose automation, never impersonate the advocate, give independent legal advice, collect passwords/OTPs, threaten, make unauthorized commitments, or disclose confidential information to unverified recipients. Recording only with notice/authorization/applicable requirements. Regulatory/privacy/provider review before deployment; no real calls in development/testing.
Smart reminders: detect missing documents vs deadlines, propose authorized reminders, cancel obsolete ones when satisfied, escalate, propose authorized calls, notify staff/Admin. Verified completion notifications only after evidence; distinguish prepared/reviewed/approved/submitted/acknowledged/completed.

### Guardian, audit, jobs
Deterministic Guardian verifies initiator, permissions, matter access, purpose, recipient, authorization scope/expiry/revocation, approved version, provider eligibility, consent, scheduling, attempt limits, duplicates, emergency pause, domain constraints. Deny-by-default; global kill switch; channel pauses; cancellation; rate limits; budgets; idempotency; controlled retries; security alerts; protected audit. No bypass path.
Audit: logins/access, client changes, document upload/access, financial changes, workflow transitions, assignments, submissions, approvals, authorization changes, communication attempts, filing acknowledgements, AI processing, security exceptions — actor/time/resource/action/correlation, minimal sensitive data, normal users cannot modify/delete, tamper detection.
Durable jobs: PostgreSQL-backed queue + transactional outbox first; persistent state, idempotency keys, retry/backoff, dead-letter, cancellation, timeouts, worker health, duplicate suppression, crash recovery, correlation IDs. Ambiguous provider outcomes reconciled, not blindly retried. Guardian rechecked immediately before execution. No Redis/broker until justified.

### AI/ML (TaxOS scope)
Only where genuinely useful: document classification, extraction, anomaly/duplicate detection, approximate invoice matching, email classification, task/checklist suggestions, summaries, workload analytics, follow-up prioritization, speech. Separate experiment/production; deterministic methods preferred; no training on real confidential data without authorization; autonomous learning never changes production rules/permissions; task-specific evaluation on reviewed datasets. Legal reasoning/RAG stays with BlackCoat. NVIDIA NIM is the planned inference provider behind an abstraction; external inference disabled by default (see security docs).

### UI/UX
Premium, original, professional; light/dark, accessible contrast, responsive, consistent components, clear navigation, restrained animation, quick search, keyboard access, informative loading/error states, Hindi/English where useful, clear security/authorization feedback. Admin dashboard (clients, pending work, deadlines, returns, notices, appeals, hearings, missing documents, workload, approval/communication queues, exceptions, integration health, continuity status), staff dashboard (assigned tasks, priorities, document requirements, deadlines, review feedback, corrections, permitted clients, submissions), plus client/business profiles, compliance calendar, matter workspace, document manager, draft review, GST reconciliation, Income Tax operations, communication center, voice scheduling, Guardian admin, audit history, settings. Mock/simulated data clearly distinguished; non-functional features never presented as implemented.

## Non-functional requirements

Security/privacy, reliability, auditability, business continuity (encrypted backups, separate storage, restore testing, rollback, migration recovery, health monitoring, exportable registers/worklists, documented manual fallbacks, owner-defined RTO/RPO), DevSecOps (Git/GitHub Actions/Docker/Compose, reproducible dependencies, structured logging, health/readiness, dependency/secret/static/container scanning), testing quality gates (see `testing-strategy.md`), and solo-developer manageability. No production rollout with unresolved critical security defects.

## Explicit non-goals (initial)

Rebuilding BlackCoat; replacing filing software/portals prematurely; microservices/Kubernetes/Kafka; Rust without profiling; client portal, appointments, fee/invoice management, advanced analytics, multi-office (future expansion only); any bypass of official authentication or platform restrictions; copying proprietary interfaces/code/datasets of existing commercial tools.
