# Lessons learned

Record every failure, root cause, and the rule adopted so it is not repeated. Newest first.

## 2026-12-19 — Milestone 0

- **Empty-repo check:** `get_file_contents` on the TaxOS repo returned `409 Git Repository is empty`. Lesson: an empty repository is a distinct state from a missing branch — confirm emptiness explicitly before first upload, and expect the provider may create an initial commit/README during initialization.
- **Version currency:** Training-data versions (Spring Boot 3.x, Vite 5/6, PostgreSQL 16/17) were stale against December 2026 reality (Boot 4.2, Vite 8, PostgreSQL 19). Lesson: always verify stack versions against official docs/registries at decision time and record the verification date in the ADR.
- **Newest ≠ safest:** PostgreSQL 19.0 and TypeScript 7.x are newest, but a confidentiality-critical greenfield system favours mature patches and template-verified compatibility. Lesson: pin for support runway + ecosystem compatibility, evaluate newest majors deliberately.
- **Public repo discipline:** The repository is public while the directive forbids committing personal/confidential material. Lesson: write public docs with role titles and synthetic examples only; surface visibility as an explicit owner decision (TD-01) instead of assuming.
- **Handover ≠ verification:** BlackCoat capabilities above are handover-reported. Lesson: label reported status as reported; re-verify against the actual repo/contracts before integration decisions.
- **OAuth ≠ repository write access:** The first snapshot push initialized the empty repo (initial commit with empty README) but tree creation failed with `403 Resource not accessible by integration`. Root cause: the GitHub App installation does not yet include this repository, even though OAuth is connected and reads work. Lesson: verify App installation/repository selection before assuming write access; after a failed initialization push, re-inspect repo state instead of retrying as if still empty.
- **Write paths differ:** Branch creation and single-file Contents API commits succeeded while multi-file Git tree creation returned 403 on both `main` and a feature branch, ruling out branch protection. Lesson: diagnose per API path/identity; use the working, authorized path with meaningful commits and full reporting rather than repeatedly retrying the failing one.
- **Independent review catches real gaps:** M0 review required enforced (not enrolment-ready) Admin MFA in M1, Guardian race/claim semantics, DB role separation, honest validator/CI claims, early restore testing, same-origin topology, and sourced version verification. Lesson: treat review findings as acceptance criteria, and never claim CI/security/recovery success without an actual verified run.
- **Compatibility is empirical:** TypeScript 7.1.2 broke the typescript-eslint peer range at scaffold time; pinned TypeScript 6.0.3 and recorded it in ADR-0002 instead of using `--legacy-peer-deps`. Docs validator also had to exclude `node_modules/target/dist` once code landed.

- OWASP scan found vulnerable DOMPurify bundled in swagger-ui 5.36.0 (latest available); removed optional Swagger UI, kept OpenAPI spec via springdoc api starter. NVD key via env secret only; scan fails securely without it. (2026-12-19)
