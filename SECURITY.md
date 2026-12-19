# Security policy

TaxOS will handle highly confidential taxation and legal records. Security is a foundational requirement, not a later enhancement.

## Reporting

Report suspected vulnerabilities privately to the project owner. Do not open a public issue containing exploit details, credentials, or client information, and do not test against any system containing real client data without explicit authorization.

## Baseline commitments

- Deny-by-default authorization, enforced server-side, with role and matter/client-level checks and negative-path tests.
- Individual accounts, Admin MFA, secure password hashing, server-managed sessions with revocation, login throttling.
- Deterministic TaxOS Guardian enforcement for every protected external action, with emergency kill switch and channel pauses.
- Encryption in transit and at rest, managed secrets with rotation, encrypted backups with tested restoration.
- Protected, tamper-evident audit records that normal users cannot modify or delete.
- No credentials or confidential records in Git; secret and dependency scanning in CI.
- External AI inference disabled by default; confidential/restricted data refused before external inference unless a separately approved architecture permits it.

See `docs/security/threat-model.md` and `docs/security/security-and-privacy.md`. TaxOS is **not** production security-certified; unresolved items are tracked in `docs/technical-debt.md` and must block production rollout where critical.
