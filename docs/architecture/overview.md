# Architecture overview

## Shape: secure modular monolith

TaxOS starts as **one deployable Spring Boot application** organized by business capability, plus a React/TypeScript SPA and PostgreSQL. A bounded Python processing layer is added only when a concrete capability (OCR, extraction, reconciliation support) justifies operating it. Rust is excluded until profiling proves a bottleneck. No Kubernetes, Kafka, Redis, or distributed database at the start (ADR-0001).

Rationale: 300–500 clients and 1–3 staff do not need distributed-system complexity; a solo developer needs one transactional authority, one deployment, and testable boundaries. Modules are designed for later extraction only where justified.

```text
Browser ──HTTPS same-origin──▶ Reverse proxy ──▶ SPA static assets
                                              └─/api/**─▶ Spring Boot modular monolith
                                              ├─ identity/access      ├─ compliance/deadlines
                                              ├─ clients/businesses   ├─ documents
                                              ├─ staff/tasks/workflow ├─ reviews/approvals
                                              ├─ GST operations       ├─ communications ─▶ Guardian ─▶ providers (mock first)
                                              ├─ Income Tax ops       ├─ jobs/outbox
                                              ├─ guardian/audit       └─ blackcoat adapter (mock)
                                                        │
                                              PostgreSQL (source of truth)
                                              Object storage (immutable originals, later milestone)
                                              Python jobs (bounded, proposal-only, later)
```

## Modules and boundaries

| Module | Owns | Must not |
|---|---|---|
| `identity` | Users, roles, sessions, MFA, permission checks | Own client/matter data |
| `clients` | Client registry, businesses, registrations, contacts, representatives, groups | Own workflow state |
| `office` | Staff directory, assignments, workload | Approve professional work |
| `workflow` | Service templates, work items, checklists, state dimensions, transitions | Send external communications directly |
| `compliance` | Obligations, deadline rules/calculations, reminder schedules | Invent statutory rules |
| `documents` | Document metadata, versions, hashes, requests, retention | Overwrite originals; auto-associate uncertain documents |
| `reviews` | Maker–checker submissions, exact-version approvals, correction cycles | Treat approval as filing/completion |
| `gst` / `incometax` | Operational workspaces, workpapers, reconciliation runs, acknowledgement tracking | Duplicate BlackCoat litigation engines; determine liability/entitlement autonomously |
| `communications` | Drafts, authorization requests, templates, delivery records | Execute without Guardian |
| `guardian` | Deterministic policy enforcement, kill switch, pauses, budgets, idempotency | Depend on an LLM for policy decisions |
| `jobs` | Durable queue, transactional outbox, retries, dead-letter | Blindly retry ambiguous external outcomes |
| `audit` | Append-only audit events, tamper evidence | Be writable/deletable by normal users |
| `integrations.blackcoat` | Mock adapter + draft contracts, ID mappings | Share BlackCoat tables or bypass its authority |
| `reporting` | Dashboards, exports, analytics | Expose cross-client data to unauthorized users |

Boundary rules (enforced by ArchUnit once code lands): modules communicate through explicit application services/interfaces, not by reaching into each other's persistence; only `guardian`-approved execution paths may call external providers; only the Java core commits authoritative state — Python/AI outputs enter as validated proposals.

## Key design decisions

- **Authentication:** individual accounts, Argon2id/bcrypt-class password hashing via Spring Security, opaque server-managed sessions (HttpOnly, Secure, SameSite cookies), CSRF protection, session revocation, login throttling, Admin MFA (TOTP) — aligns with BlackCoat's model and avoids token-in-browser risks for a first-party office app (ADR-0005).
- **Authorization:** RBAC (ADMIN/STAFF) **plus** client/matter-level grants, checked server-side on every operation; deny-by-default; negative-path tests mandatory.
- **Data:** PostgreSQL with FK integrity, optimistic locking (`@Version`), Flyway migrations, deliberate indexes, full-text search where appropriate, row-level security evaluated as defense-in-depth (not a substitute for application checks). Money as `numeric`/`BigDecimal` with explicit scale/rounding policy per calculation.
- **Approvals:** content-addressed by SHA-256 of the exact version; approval records purpose/scope/conditions/checklist snapshot; any material change creates a new version and invalidates prior approval.
- **Jobs/communications:** transactional outbox + PostgreSQL-backed queue; idempotency keys; Guardian re-check at execution time; provider outcomes reconciled when ambiguous.
- **AI:** provider abstraction (NVIDIA NIM planned), disabled by default, data classification gate before any external call, structured-output schema validation, timeouts/circuit breakers/budgets, model+prompt version recording, redaction/minimization. Confidential/restricted data refused for external inference until a separately approved architecture exists.
- **Frontend:** SPA served separately from the API; TanStack Query for server state, Zustand only where local state truly needs it, React Hook Form + Zod, accessible primitives (Radix/shadcn-style), Recharts/Tiptap/PDF.js only when a milestone needs them. Mock data visibly labelled.

## Weaknesses and open architectural questions (honest list)

1. **Single-developer operability** is the top risk: backups, restore drills, runbooks, and exportable registers matter more than feature breadth. RTO/RPO not yet defined with the owner.
2. **Confidential AI processing** is unresolved (same open problem as BlackCoat): external inference for real client material needs provider-terms, privacy, and professional-confidentiality review. Default remains *off*.
3. **Document storage** choice (local encrypted volume vs S3-compatible object storage), malware scanning (ClamAV), and parser isolation need a Milestone 4 decision with cost approval if paid.
4. **Identity unification with BlackCoat** (SSO) is deferred; initial integration preserves separate authorization boundaries and maps identities explicitly.
5. **WhatsApp number compatibility, Gmail account/scopes, voice provider and telecom regulation** all require verification before their milestones; no assumption is baked into the core.
6. **Statutory rule content** (deadlines, forms, reconciliation schemas) must be sourced and versioned per financial year; the engine is designed for that, but rule authoring/review capacity is a real constraint.
7. **Public repository:** this repo is currently public. It must therefore contain zero client/personal/confidential material; the owner should confirm public-vs-private before any real office data, screenshots, or operational detail is added (tracked in technical debt).

## Alternatives considered

- *Microservices from day one* — rejected: operational cost, distributed transactions, solo-developer burden, no scale need.
- *Python/FastAPI as primary backend (like BlackCoat)* — rejected for TaxOS core: directive assigns Java/Spring for secure transactional operations; Python remains the processing layer. Shared conventions (PostgreSQL, sessions, Guardian-style gating, outbox) keep the systems compatible without forcing one stack.
- *JWT in browser storage* — rejected: revocation and XSS exposure; server-managed sessions fit a first-party office application.
- *Redis/broker for jobs* — deferred: PostgreSQL queue + outbox is sufficient and transactional at this scale.

## Production topology and database roles (review-confirmed)

Same-origin production routing through a reverse proxy (SPA + `/api/**` on one origin) is the intended topology; cookie, session, CSRF, and CORS rules are specified in `../security/security-and-privacy.md`. PostgreSQL uses separate migration, runtime, and restricted maintenance roles; the runtime role does not own the schema and cannot modify/delete audit records. Guardian execution uses atomic claims with leases/fencing, execution-time re-authorization, idempotency keys, and `OUTCOME_UNKNOWN` reconciliation for ambiguous provider results; already-transmitted external actions cannot be reliably recalled.
