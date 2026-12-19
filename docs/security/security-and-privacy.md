# Security and privacy baseline

## Identity and access
Individual accounts only (no shared logins). ADMIN and STAFF roles plus client/matter-level grants. Admin MFA (TOTP) required before production; staff MFA strongly encouraged. Passwords hashed with a supported adaptive algorithm via Spring Security; opaque server-managed sessions in HttpOnly/Secure/SameSite cookies; CSRF protection; session revocation; login throttling/lockout; controlled account recovery. Service identities are separate, scoped, revocable. Developer/technical access does not grant confidential client-record access.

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
