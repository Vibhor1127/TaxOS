# ADR-0005: Session-based authentication

**Status:** Accepted, Milestone 0

**Context:** First-party office web application, small user count, high confidentiality, need for immediate revocation (staff changes, lost device, incident response). BlackCoat already uses opaque server-managed sessions.

**Decision:** Individual accounts; adaptive password hashing; opaque server-managed sessions via HttpOnly/Secure/SameSite cookies; CSRF tokens on mutations; session revocation; login throttling/lockout; TOTP MFA for Admin (enforced before production), available to staff. No JWTs in browser storage. Future BlackCoat SSO is a separate reviewed migration.

**Consequences:** Server-side session store (PostgreSQL) and CSRF handling required; simpler revocation and lower XSS token-theft risk.
