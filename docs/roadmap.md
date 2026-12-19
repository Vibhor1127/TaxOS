# Roadmap

Incremental, dependency-aware. Each milestone: feature branch + PR (after initial baseline), tests before commit, report after every commit, docs/progress updated. No milestone is "done" because UI or schema exists — acceptance criteria and verified tests decide.

| Milestone | Scope | Depends on | Exit evidence |
|---|---|---|---|
| **M0 — Discovery & architecture** | Requirements, overlap audit, ownership matrix, architecture, threat model, data model, stack baseline, roadmap, M1 acceptance criteria, repo governance | Owner directive + BlackCoat handover | This documentation set committed; repo verified empty before baseline |
| **M1 — Secure foundation** | Spring Boot + React/TS apps, PostgreSQL + Flyway, Spring Security (sessions, ADMIN/STAFF, MFA-ready), Guardian policy framework skeleton, audit infrastructure, CI, synthetic seed data, ArchUnit boundaries | M0 | Acceptance criteria below, all verified in CI |
| **M2 — Client & office core** | Clients, businesses, registrations, contacts, staff, access grants, tasks, Admin/Staff dashboards | M1 | CRUD + isolation/authz matrix tests; duplicate-candidate flow |
| **M3 — Workflows & professional review** | Service templates, checklists, state dimensions, deadlines/obligations, document versions (metadata), maker–checker, correction cycles, exact-version approvals | M2 | Transition + approval-integrity + concurrency tests |
| **M4 — Document administration** | Secure storage, upload validation, malware scan/quarantine, hashing, permissions, requests, parsing foundation | M3 | Document security tests; originals immutable; uncertain classification gated |
| **M5 — Communication foundation** | Guardian-enforced authorizations, durable jobs/outbox, mock providers, authorized Gmail pilot, verified completion notifications | M3–M4 | Guardian policy + idempotency + recipient tests; no send without ALLOW |
| **M6 — GST operations** | Monthly compliance, annual-return workspaces, reconciliation (post overlap-audit), exceptions, review, acknowledgement tracking | M5 | Golden-file financial tests; provenance on every derived amount |
| **M7 — Income Tax operations** | Document collection, AY records, AIS/TIS/26AS workpapers, readiness, review | M5 | Reconciliation/readiness tests |
| **M8 — WhatsApp & intelligent reminders** | Official templates, consent, scheduling/quiet hours, delivery tracking, escalation, obsolete-reminder cancellation | M5 | Consent/opt-out/duplicate tests; number compatibility verified first |
| **M9 — Controlled voice agent** | Provider + regulatory review, restricted scripts, consent, calling windows, outcomes, emergency controls | M8 stability | Pilot gates; disclosure; no OTP/advice/impersonation; human escalation |
| **M10 — BlackCoat integration** | Replace mock adapter with authorized live contracts | Both mature + **explicit owner approval** | Contract + end-to-end isolation/privacy/retry tests |
| **M11 — Production hardening** | Security review, recovery/restore testing, performance profiling, staff training, office pilot, UAT, gradual rollout | M1–M8 as applicable | No unresolved critical defects; restore drill passed; RTO/RPO met |
| Future | Client portal, appointments, fees/invoices, advanced analytics, multi-office | Pilot evidence | Separate owner-approved scope |

## Milestone 1 acceptance criteria (measurable)

1. Backend builds and tests pass in CI on Java 25 / Spring Boot 4.2.x with Maven wrapper; frontend type-checks, lints, tests, and builds on Node 24 LTS.
2. PostgreSQL 18 via Docker Compose for local dev; Flyway migrations apply cleanly from empty DB; Testcontainers integration test proves migration + JPA round-trip (no H2-only confidence).
3. Authentication: login/logout, session cookie flags (HttpOnly/Secure/SameSite), CSRF enforced on mutations, login throttling, session revocation, password hashing verified; Admin MFA **implemented and enforced** (not merely enrolment-ready): secure TOTP enrolment with re-authentication, enforced challenge for ADMIN accounts, single-use recovery codes stored hashed, audited recovery/reset flow, and session revocation on password/MFA change, recovery use, and admin action. Any development-only MFA bypass must be profile-isolated (`dev` only), synthetic-data only, fail startup in production profile, and be covered by a test proving production cannot enable it.
4. Authorization: ADMIN/STAFF role checks **and** a resource-grant check demonstrated on a protected endpoint, with negative tests (staff denied admin action; ungranted resource denied; unauthenticated denied).
5. Audit: login, denied access, and a sample state change produce append-only audit rows with correlation IDs; application role cannot update/delete audit rows (tested).
6. Guardian skeleton: deterministic policy evaluation API with deny-by-default, emergency pause flag, decision logging, and unit tests proving deny paths; no external provider wired yet.
7. Health/readiness endpoints (Actuator, restricted exposure), structured logging without secrets, OpenAPI document generated.
8. CI: backend tests, frontend checks, repository-wide secret scanning (e.g. gitleaks over full history, not only Markdown regex), dependency scan; failing security/test gates block merge. No test disabled to pass. CI success is claimed only from an actual GitHub Actions run.
11. Database roles: separate migration, runtime, and restricted maintenance roles (see security baseline); runtime role does not own the schema and cannot update/delete audit records — proven by integration tests attempting those operations.
12. Early backup/restoration: automated encrypted backup of the M1 database and a **tested restore** into a clean environment with recorded result, before any confidential client data is processed. Security + recovery gates must pass before real data; synthetic data only until then.
13. Version compatibility verified before locking exact versions across Spring Boot, Java, Flyway (incl. `flyway-database-postgresql`), PostgreSQL, springdoc-openapi, React, TypeScript, and Vite, against official sources recorded in ADR-0002; incompatibilities recorded as debt, not worked around silently.
14. Same-origin production topology (reverse proxy) with cookie/session/CSRF/CORS behaviour tested, including cross-origin denial.
9. Synthetic seed users/data only, clearly labelled; README run instructions verified from a clean checkout.
10. Progress doc, ADRs, debt, and lessons updated; commit report delivered.

## Sequencing notes

- M1–M5 are BlackCoat-independent. M6 reconciliation starts only after the recorded overlap audit vs BlackCoat's litigation engine.
- Communications go mock → Gmail pilot → WhatsApp → voice, each gated on the previous channel's stability and Guardian evidence.
- Paid infrastructure, inference, storage, or provider costs require owner approval before adoption at every milestone.
