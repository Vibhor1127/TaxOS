# TaxOS AI

TaxOS AI is a secure, production-oriented office operating system for a small Indian taxation and legal practice (roughly 300–500 clients, 1–3 staff). It will coordinate clients, businesses, registrations, staff work, compliance deadlines, documents, professional maker–checker review, GST and Income Tax operational workflows, and authorized communications.

TaxOS supports professional judgment; it does not replace the advocate. Existing tools and manual workflows remain the fallback until TaxOS proves reliable in a controlled pilot.

> **Status: Milestone 1 — secure application foundation in progress on `feat/m1-secure-foundation` (Milestone 0 merged and approved 19 December 2026).**
> Synthetic data only. No production deployment, real client data, or external communication capability exists yet. Nothing in this repository should be described as production-ready.

## System boundary

TaxOS owns office operations. **BlackCoat V2**, developed separately, owns specialized legal research, litigation investigation, evidence analysis, and professional legal drafting. TaxOS must remain independently useful if BlackCoat is unavailable, must not duplicate its legal-intelligence engine, and will integrate only through versioned, authorized contracts with mock adapters first. See [module ownership](docs/architecture/module-ownership.md) and [BlackCoat integration](docs/architecture/blackcoat-integration.md).

## Planned stack

| Layer | Direction |
|---|---|
| Authoritative backend | Java 25 LTS, Spring Boot 4.2.x, Spring Security, Spring Data JPA/Hibernate, Bean Validation, Flyway, OpenAPI, Actuator, Maven |
| Frontend | React 19.3.x, TypeScript, Vite 8.4.x, Tailwind CSS 4.3.x, accessible component primitives, TanStack Query, React Hook Form + Zod |
| Database | PostgreSQL 18 (see ADR-0002), Testcontainers for integration tests |
| Processing | Bounded Python jobs later for OCR/extraction/reconciliation support; outputs are proposals the Java core validates |
| AI inference | Provider abstraction, disabled by default, structured-output validation, budgets/timeouts/circuit breakers, data minimization |
| Rust | Only for a profiled bottleneck that simpler measures cannot fix |

Exact pins are set and verified when each component is scaffolded; see [ADR-0002](docs/adr/0002-technology-baseline.md). Do not install every proposed dependency up front.

## Non-negotiables

- Deny-by-default, server-side authorization; role **and** matter/client-level checks.
- Every protected external action passes deterministic **TaxOS Guardian** policy checks immediately before execution. AI may propose; only authorized deterministic code executes.
- Approvals bind to an exact document version and SHA-256 hash; material changes invalidate approval.
- Exact monetary arithmetic (`BigDecimal`/`Decimal`), explicit rounding, source provenance, never silently convert missing/invalid values to zero.
- Statutory deadlines come from deterministic, sourced, versioned rules — never invented by an LLM.
- Prepared ≠ reviewed ≠ approved ≠ submitted ≠ acknowledged ≠ completed. Completion requires evidence.
- No credentials, client documents, or confidential records in Git. No real client data in uncontrolled development. No CAPTCHA/OTP/DSC bypass. No unauthorized messages or calls.
- No merge to `main`, deployment, or paid-service cost without explicit owner approval.

## Documentation

- [Project progress](docs/project-progress.md) — current milestone, verified results, next task
- [Requirements](docs/requirements.md)
- [Architecture overview](docs/architecture/overview.md)
- [Module ownership matrix](docs/architecture/module-ownership.md)
- [Relational data model](docs/architecture/data-model.md)
- [BlackCoat integration contract (draft)](docs/architecture/blackcoat-integration.md)
- [Threat model](docs/security/threat-model.md)
- [Security and privacy](docs/security/security-and-privacy.md)
- [Roadmap and Milestone 1 acceptance criteria](docs/roadmap.md)
- [Testing strategy](docs/testing-strategy.md)
- [Traceability matrix](docs/traceability-matrix.md)
- [Architecture decision records](docs/adr/README.md)
- [Technical debt](docs/technical-debt.md) · [Lessons learned](docs/lessons-learned.md)
- [Operations and recovery runbook](docs/operations/runbook.md)
- [Agent/contributor rules](AGENTS.md) · [Security policy](SECURITY.md)

## Development workflow

Inspect the repository state before each session. After this initial baseline, work on dedicated feature branches with pull requests, run relevant tests before committing, and report every commit with: milestone/task, SHA and link, branch, features, architecture/security improvements, tests and actual results, errors, root causes and resolutions, lessons learned, outstanding risks, and the next task. Keep `docs/project-progress.md`, ADRs, technical debt, and lessons learned synchronized with reality.

## Run locally (synthetic data only)

Prerequisites: Docker with Compose, Java 25, Node 24.

```bash
# Full stack (PostgreSQL 18 + backend + same-origin frontend on http://localhost:8080)
docker compose up --build

# Backend tests (Testcontainers PostgreSQL 18)
cd backend && ./mvnw verify

# Frontend checks
cd frontend && npm ci && npm run typecheck && npm run lint && npm test && npm run build
```

Synthetic seed users (development only, labelled synthetic): `admin.synthetic` / `Synthetic-Admin-Only-1!` (must enrol MFA on first login) and `staff.synthetic` / `Synthetic-Staff-Only-1!`. These are not real credentials and must never be used outside local synthetic development.

Backup/restore (encrypted): `scripts/backup-db.sh` and `scripts/restore-db.sh` — see [runbook](docs/operations/runbook.md). CI workflow YAML for manual addition is at [docs/ci/ci.yml](docs/ci/ci.yml) (workflow files cannot be created by the current GitHub integration).
