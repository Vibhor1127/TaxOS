# Threat model (Milestone 0)

Assets: client identities and tax identifiers (PAN/GSTIN), financial records, legal documents and evidence, credentials/sessions, approvals and authorizations, communication channels (office email/WhatsApp/voice identity), audit history, backups, provider API keys, office reputation and professional standing.

Actors: external attacker; malicious/compromised staff account; careless insider; compromised client contact channel; malicious document/email sender; compromised provider/integration; privileged developer/DB administrator; AI model/provider as untrusted processor.

Trust boundaries: browser ↔ API; API ↔ PostgreSQL/object storage; API ↔ Python jobs; API ↔ external providers (Gmail/WhatsApp/voice/NIM/portals — manual only); TaxOS ↔ BlackCoat (future); production ↔ backups; developer workstation ↔ GitHub/CI.

## Principal threats and required controls

| Threat | Example | Controls (milestone) |
|---|---|---|
| Cross-client leakage | Staff or bug exposes another client's records/documents | Matter/client grants, server-side checks on every query, isolation tests, masked identifiers, audit of document access (M1–M2) |
| Privileged misuse | Admin/developer browses confidential records without need | Least privilege, developer access separated from client data, access audit, break-glass procedure, periodic review (M1, M11) |
| Forged/replayed approval | Approval reused for altered document | Exact-version SHA-256 binding, invalidation on material change, concurrency control, decision history (M3) |
| Unauthorized communication | Reminder/call sent without authorization, wrong recipient, after opt-out | Guardian deny-by-default rechecked at execution, consent/eligibility, recipient verification, quiet hours, attempt limits, idempotency, kill switch (M5, M8–M9) |
| Account takeover | Credential stuffing, session theft | MFA for Admin, throttling/lockout, secure hashing, HttpOnly/Secure/SameSite sessions, revocation, recovery controls (M1) |
| Malicious files | Malware, parser exploit, zip bomb, spoofed type | Type/size validation, ClamAV scan + quarantine, parser isolation, immutable originals, no execution of uploads (M4) |
| Injection / web attacks | SQLi, XSS, CSRF, SSRF, broken access control | Parameterized JPA, output encoding/CSP, CSRF tokens, restrictive CORS, SSRF allowlists, security headers, rate limits, negative authz tests (M1+) |
| Prompt injection / untrusted content | Email/document instructs AI to send data or alter records | Inbound content untrusted, tool permissions minimal, structured-output validation, Guardian independent of LLM, no model DB/communication access (M5+) |
| Confidential data to AI provider | Client document sent to external inference | Classification gate, external inference off by default, redaction/minimization, provider terms review, budgets, audit (before any enablement) |
| Integration failure / ambiguity | Provider times out after sending; duplicate message/call | Idempotency keys, outbox, outcome reconciliation, duplicate suppression, bounded retries, dead-letter + human review (M5) |
| Backup compromise / ransomware | Encrypted backups stolen or destroyed | Encryption, separate storage/credentials, restore drills, retention, exportable registers, manual fallback (M11, design from M1) |
| Audit tampering | Privileged user rewrites history | Append-only app role, hash chaining, restricted administration, future external anchoring evaluation (M1, hardening M11) |
| Statutory/deadline manipulation | Wrong rule version silently changes due dates | Sourced/versioned rules, verification workflow, supersession history, no LLM-authored rules (M3) |
| Financial misstatement | Rounding/coercion hides differences | Exact decimal, explicit rounding, provenance, exception review, golden-file calculation tests (M6–M7) |
| Supply-chain compromise | Vulnerable/malicious dependency or CI secret leak | Locked deps, Dependabot/scanning, secret scanning, minimal CI permissions, pinned actions (M1) |
| Repository exposure | Confidential material committed to a public repo | Synthetic data only, `.gitignore` guards, secret scanning, owner decision on repo visibility (M0, tracked debt) |

## Security invariants (must hold in every milestone)

1. No protected operation without authenticated identity + server-side authorization.
2. No external action without a Guardian ALLOW immediately before execution.
3. No approval without exact version + hash; no completion claim without evidence.
4. No confidential/restricted data to external AI by default.
5. No audit mutation by normal application users.
6. No real client data in development, tests, logs, or Git.

Residual risks are tracked in `../technical-debt.md`; critical unresolved defects block production rollout.
