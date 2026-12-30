# Project progress

Last updated: 19 December 2026. This file records verified reality only.

## Current state

- **Milestone 0: COMPLETE and approved.** PR #1 merged into `main` (merge commit `8bfffab`) after Docs CI passed (validate-docs + secret-scan, GitHub-confirmed).
- **Milestone 1 (secure foundation): completed, independently approved and merged to `main` (merge commit 5063408, 19 Dec 2026); Docs CI on merged main passed, CI run 50480718781 in progress at M2 start.** Spring Boot 4.2.1/Java 25 backend (sessions, CSRF, throttling, enforced Admin MFA + recovery, RBAC + resource grants, append-only audit, Guardian skeleton, Actuator/OpenAPI), Flyway migrations with separate PostgreSQL roles, React/TypeScript/Vite frontend (same-origin), Docker Compose, encrypted backup/restore scripts, synthetic seed only. Not production-ready; no real client data or external communication.
- Repository `Vibhor1127/TaxOS` was verified empty (no commits/refs) before this baseline; it is currently **public** — see technical debt TD-01.
- Initial push attempts (19 Dec 2026) initialized the repo with an empty README commit, but snapshot commits were rejected (`403 Resource not accessible by integration`) and remained rejected after the owner saved TaxOS in the GitHub App installation, so the baseline was routed via dedicated branch `feat/m0-architecture-baseline`, uploaded file-by-file through the Contents API (branch creation and single-file writes succeed under owner authorization; multi-file tree creation does not), and submitted as one pull request for owner review. Do not merge or start Milestone 1 until the baseline is reviewed. Lesson recorded in `lessons-learned.md`: OAuth connection and read access do not prove repository write access.

## Milestone checklist

- [x] M0 architecture/security/ownership/roadmap documentation (PR #1)
- [x] M0 CI workflow added and actual GitHub Actions run passing
- [x] M0 owner final approval / PR merge
- [x] M1 secure application foundation (merged)
- [ ] M2 client & office core (submitted for final review on `feat/m2-client-office-core` (PR #3): clients/businesses/contacts/registrations/tasks/dashboards, grant isolation, duplicate-candidate flow, idempotency keys, transactional outbox; Redis deferred until a justified caching/queue need — PostgreSQL outbox first)
- [ ] M2 client & office core
- [ ] M3 workflows & professional review
- [ ] M4 document administration
- [ ] M5 communication foundation (mock → Gmail pilot)
- [ ] M6 GST operational workflows + reconciliation
- [ ] M7 Income Tax operational workflows
- [ ] M8 WhatsApp & intelligent reminders
- [ ] M9 controlled voice agent
- [ ] M10 BlackCoat integration (explicit owner approval required)
- [ ] M11 production hardening & office pilot

## Verification log

| Date | Check | Result |
|---|---|---|
| 2026-12-19 | GitHub repo state via connector (`search_repositories`, `get_file_contents`) | Repo exists, public, default branch `main`, empty (409 Git Repository is empty) |
| 2026-12-19 | Stack versions vs official docs/registries | Spring Boot 4.2.0 current, Java 25 LTS; npm: React 19.3.1, Vite 8.4.4, TypeScript 7.1.2, Tailwind 4.3.5; PostgreSQL 18.7 mature / 19.0 new — recorded in ADR-0002 |
| 2026-12-19 | Docs validation (`scripts/validate_docs.py`) | See commit report for actual run result |

## Independent review (19 Dec 2026)

Architecture fundamentally approved. Ten findings addressed in documentation on this branch: manual CI workflow YAML provided (CI not yet run — no CI success claimed), enforced Admin MFA in M1 criteria, Guardian race/claim/idempotency/ambiguity semantics, PostgreSQL role separation, validator description corrected + repo-wide secret scanning in CI design, early backup/restore gates, same-origin topology, progress status corrected, official version sources recorded, public-repo synthetic-only rule confirmed. Awaiting independent re-review and owner final approval.

## Next task

Complete M2, submit PR for independent review; do not merge or deploy without approval.
