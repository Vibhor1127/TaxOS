# Module ownership matrix and TaxOS–BlackCoat overlap audit

Basis: BlackCoat V2 master handover dated 18 December 2026 (reported status, not independently re-verified in this repo). BlackCoat is substantially implemented on a feature branch; its main branch intentionally lags; deployment/merge are not authorized there. TaxOS must not assume planned BlackCoat capabilities are production-ready, and must not modify its repository.

## Ownership matrix

| Capability | TaxOS | BlackCoat V2 | Notes / overlap resolution |
|---|---|---|---|
| Office client registry, businesses, GST registrations, contacts | **Owns** | Links via mapped IDs | BlackCoat matter creation consumes TaxOS client/business references later |
| Staff directory, general tasks, workload | **Owns** | Matter-internal checklists | TaxOS tasks may reference BlackCoat missing-evidence items |
| Compliance calendar, operational deadlines | **Owns** | Proposes litigation deadlines | Proposals require TaxOS-side verification before becoming obligations |
| GST/IT operational return workflows, readiness, acknowledgements | **Owns** | — | Manual portal handoff first |
| Operational/annual reconciliation (books↔returns, GSTR-9/9C workpapers) | **Owns, after overlap audit** | Litigation reconciliation engine exists | Reuse BlackCoat engine via governed interface where it fits; TaxOS adds operational specifics only. No duplicate financial logic without a recorded audit |
| Legal matters, litigation investigation, notice/order analysis | Coordinates (admin) | **Owns** | TaxOS stores references/status, not investigation internals |
| Legal research, statutory/judicial corpus, citation verification | — | **Owns** | TaxOS never builds a parallel legal corpus |
| Evidence relationships, client interviews (legal), grounds/remedies | — | **Owns** | TaxOS document requests may be driven by BlackCoat missing-evidence output |
| Professional legal drafting and legal approval records | Requests/tracks status | **Owns** | TaxOS maker–checker covers operational documents; legal draft approval stays in BlackCoat. A TaxOS Admin is **not** automatically a BlackCoat legal approver |
| Document administration (office-wide organization, requests, retention) | **Owns** | Document intelligence (OCR, extraction, evidence provenance) | Shared originals via authorized references; avoid two competing document stores — decide system-of-record per document class at integration design |
| Communications (Gmail/WhatsApp/voice), reminders, Guardian | **Owns** | — | BlackCoat requests client clarification through TaxOS, never sends directly |
| Audit | Owns TaxOS audit | Owns BlackCoat audit | Correlated IDs across systems; neither rewrites the other's history |
| AI inference gateway / privacy gateway | Own gateway for office AI | Own gateway for legal AI | Neither may route a blocked request through the other to circumvent policy |
| Dashboards | Office-wide | Matter workspaces | TaxOS links into BlackCoat workspaces later; no duplicated legal UI |
| Learning/evaluation | Operational metrics only | Legal learning programme | No training on confidential data without authorization in either system |

## Overlap audit (handover-reported BlackCoat state)

**Already implemented in BlackCoat (do not rebuild):** auth/RBAC/matter memberships/MFA/CSRF/throttling; methodology-driven matter workflow (20 investigation steps, 19 stages, exact-version approvals); document upload/scan/quarantine/versioning/OCR/provenance; GST & Income Tax client interviews; investigation engine (allegations/facts/evidence/issues/grounds/remedies); GST litigation reconciliation (exact Decimal); Income Tax bank/day-book investigation; financial import adapters (CSV/XLSX, AIS/TIS/26AS) with preview/hash-bound confirmation; governed legal source registry + hybrid retrieval foundations; independent answer verifier; preliminary reports; drafting-readiness/revision/approval/export foundations; learning/evaluation gates (no training started).

**Partially implemented / unverified:** complete-document semantic coverage; real-format import validation; full professional draft generation for confidential matters; corpus completeness (3 GST sources, 1,633 passages; zero professional reviews, zero judgments, no Income Tax corpus yet); retrieval quality (lexical coverage 84.62% on 13 dev questions — *not* legal accuracy); production security hardening (mandatory MFA enforcement, anchored audit, storage encryption, tested recovery outstanding); remote CI for latest retrieval checkpoint unconfirmed.

**Shared prerequisites (align, don't merge):** PostgreSQL, server-managed sessions, exact-decimal money, hash-bound approvals, durable PostgreSQL jobs, privacy classification (public/synthetic/confidential/restricted), audit correlation, synthetic-data discipline.

**Entirely TaxOS:** client/business/registration registry, staff/task/compliance operations, operational GST/IT workflows, Guardian-enforced communications and reminders, voice agent, office dashboards, business-continuity exports.

## Consequences for TaxOS sequencing

TaxOS Milestones 1–5 (foundation, client core, workflow/review, documents, communication foundation with mocks) have **no BlackCoat dependency**. GST reconciliation (M6) requires the overlap audit against BlackCoat's engine before implementation. Integration (M10) requires explicit owner approval, both systems mature, and validation against BlackCoat's then-current OpenAPI contracts — draft contracts in `blackcoat-integration.md` are proposals, not existing endpoints.
