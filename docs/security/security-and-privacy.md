# Security and privacy baseline

## Identity and access
Individual accounts only (no shared logins). ADMIN and STAFF roles plus client/matter-level grants. Admin MFA (TOTP) is **implemented and enforced in Milestone 1**: secure enrolment (re-authentication, secret shown once, confirmation code required), enforced challenge for ADMIN, hashed single-use recovery codes, audited recovery/reset with session revocation, and revocation on password/MFA change. Staff MFA strongly encouraged and supported by the same mechanism. Any development-only bypass is isolated to the `dev` profile with synthetic data, must fail startup under the production profile, and is test-proven impossible to enable in production. Passwords hashed with a supported adaptive algorithm via Spring Security; opaque server-managed sessions in HttpOnly/Secure/SameSite cookies; CSRF protection; session revocation; login throttling/lockout; controlled account recovery. Service identities are separate, scoped, revocable. Developer/technical access does not grant confidential client-record access.

## Application security
Server-side authorization on every operation; input validation (Bean Validation + frontend Zod as UX only); SQL injection prevention via parameterized access; XSS prevention via framework encoding and CSP; restrictive CORS; SSRF allowlists for any outbound fetch; secure headers; API rate limits; webhook signature validation + replay protection; secure error handling (no stack traces/secrets to clients); file-upload validation, scanning, quarantine, parser isolation.

## Data protection
TLS in transit; encryption at rest for database, object storage, and backups; managed secrets outside Git with rotation; environment separation (dev/test/prod); data minimization; masked PAN/GSTIN/contact display by default; confidential log handling (no document contents, identifiers, or secrets in logs); retention/archive/legal-hold policies; authorized export only. Review applicable Indian privacy, professional-confidentiality, and telecom requirements before processing production data — this document is an engineering baseline, not legal advice.

## AI-specific controls
Data classification (public / synthetic / confidential / restricted, plus separately authorized anonymized). External inference disabled by default; confidential/restricted refused before external calls; identifier sanitization alone is not anonymization. Provider allowlist, structured-output validation, restricted context, no unrestricted model database/communication/tool access, prompt-injection defenses, cost budgets, timeouts/circuit breakers, model/prompt version recording, emergency disablement. AI proposes; Guardian-governed deterministic code executes.

## Audit and accountability
Protected audit for authentication/access, client and financial changes, document upload/access, workflow transitions, assignments, submissions, approvals, authorization changes, communication attempts, filing acknowledgements, AI processing, and security exceptions. Events carry actor/time/resource/action/correlation with minimized sensitive content, hash chaining, and insert-only application permissions.

## Guardian enforcement summary
Every protected external action (email, WhatsApp, call, sharing, filing handoff) is checked for initiator, permissions, matter access, purpose, recipient identity, authorization scope/expiry/revocation, approved version, provider eligibility, consent, scheduling/quiet hours, attempt limits, duplicate status, emergency pause, and domain constraints — deny-by-default, rechecked immediately before execution, with kill switch, channel pauses, rate limits, budgets, idempotency, controlled retries, and security alerts. There is no alternative execution path.

## Guardian execution semantics (races, claims, ambiguity)

- **Authorization revocation races:** an authorization may be revoked after drafting/scheduling but before execution. Guardian therefore re-evaluates the *current* authorization, consent, pause, and approval state inside the execution claim transaction immediately before calling the provider; a check performed at schedule time is never sufficient.
- **Execution claims:** workers claim an action with a single atomic transition (`PENDING -> CLAIMED`) using row locking/`SKIP LOCKED`, a lease with expiry, and a fencing token. Only the claim holder with the current fencing token may transition to `EXECUTING`/`SENT`; stale workers are rejected. Expired leases return the action to a recoverable state only if provider transmission is known not to have occurred.
- **Idempotency:** every action carries a unique idempotency key derived from purpose + recipient + approved version + authorization scope; provider idempotency keys are used where supported. Duplicate submissions, retries, and concurrent workers must converge on one external effect or a recorded ambiguous outcome — never two sends.
- **Emergency pauses:** global/channel pause is checked at claim time and again immediately before transmission. Pausing prevents new claims and blocks claimed-but-not-transmitted actions; it cannot recall anything already transmitted (see below).
- **Ambiguous provider outcomes:** timeouts/connection loss after transmission produce `OUTCOME_UNKNOWN`, not automatic retry. Reconciliation uses provider delivery/status APIs, webhooks, and human review; blind retry is prohibited for non-idempotent channels (WhatsApp, voice).
- **Cancellation limits:** cancelling a scheduled/claimed-but-unsent action is reliable. Once a message/call request has been transmitted to an external provider, cancellation is best-effort at most — email cannot be unsent, WhatsApp/voice cancellation depends on provider state, and a ringing/answered call cannot be recalled. TaxOS must state this honestly in UI/audit and record `CANCEL_REQUESTED` vs `CANCEL_CONFIRMED` distinctly.

## PostgreSQL role separation

Three distinct database roles, with separate credentials managed outside Git:

| Role | Purpose | Privileges |
|---|---|---|
| `taxos_migration` | Flyway migrations (deploy-time only) | Owns schema objects; DDL; not used by the running application |
| `taxos_runtime` | Application runtime | DML only on application tables; **does not own the schema**; `INSERT`/`SELECT` on audit tables with **no `UPDATE`/`DELETE`**; no DDL, no superuser, no role management |
| `taxos_maintenance` | Restricted maintenance/backup/restore | Time-bound, audited elevation for backup, restore, and break-glass maintenance; not used by application or migrations routinely |

Grants are created by migration/bootstrap scripts and verified by integration tests (runtime attempting audit update/delete or DDL must fail). Default privileges must not silently grant runtime ownership of future tables.

## Frontend/backend security topology

Production is **same-origin**: a reverse proxy serves the built SPA and routes `/api/**` to Spring Boot on one origin (one scheme/host/port), so session cookies are first-party. The backend is not exposed directly to browsers.

- **Cookies/session:** opaque server-managed session ID in `HttpOnly; Secure; SameSite=Lax` (evaluate `Strict` where workflows allow), path-scoped, rotated on login/MFA/password change, revoked server-side on logout/recovery/admin action. No tokens in `localStorage`.
- **CSRF:** synchronizer-token protection on all mutating requests (Spring Security CSRF with a readable token cookie/header pattern appropriate to same-origin SPA), enforced and tested; safe methods remain side-effect free.
- **CORS:** no permissive CORS in production same-origin deployment; cross-origin API access is denied by default. Any future cross-origin client requires an explicit allowlist ADR, credentialed-CORS review, and CSRF re-evaluation. Development proxying (Vite) mirrors same-origin behaviour locally.
- **Headers/proxy:** TLS termination at the proxy, HSTS, CSP, `X-Content-Type-Options`, frame restrictions, trusted forwarded-header handling only from the proxy.

## Repository visibility and data rule

The repository may remain **public during synthetic-data-only development**. Real client data, credentials, confidential documents, and sensitive office records must **never** be committed — including after any future move to a private repository. Private visibility is not a substitute for data discipline, secret scanning, or access control.
