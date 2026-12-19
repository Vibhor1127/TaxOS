# Architecture Decision Records

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-modular-monolith.md) | Secure modular monolith; no premature microservices/infrastructure | Accepted (M0) |
| [0002](0002-technology-baseline.md) | Java 25 + Spring Boot 4.2.x + Maven; React 19.3/Vite 8.4/TypeScript; PostgreSQL 18; Node 24 LTS | Accepted (M0), pins verified at scaffold |
| [0003](0003-guardian-enforcement.md) | Deterministic Guardian enforcement for all protected external actions | Accepted (M0) |
| [0004](0004-blackcoat-boundary.md) | BlackCoat boundary: mock contracts, no duplication, no shared DB | Accepted (M0) |
| [0005](0005-session-authentication.md) | Opaque server-managed sessions, CSRF, Admin MFA | Accepted (M0) |

New decisions get the next number, context, decision, consequences, and alternatives. Superseded ADRs are marked, never deleted.
