# Testing and quality strategy

Tests are written alongside features. Coverage is a signal, not proof of security or financial correctness. Negative authorization paths are tested as rigorously as success paths. Synthetic or properly authorized anonymized data only.

## Required categories (by milestone relevance)

Unit · integration (Testcontainers PostgreSQL) · contract (BlackCoat mock, provider mocks) · migration · PostgreSQL constraint · authentication · authorization matrix · cross-client/matter isolation · workflow transition · approval integrity · financial calculation (golden files, exact decimal, rounding edges) · concurrency (optimistic locking, job claiming/fencing) · document security (type spoofing, malware quarantine, oversize) · Guardian policy (every deny reason) · idempotency · job recovery/crash · communication recipient/consent/quiet-hours · UI component · end-to-end (Playwright) · accessibility · backup restoration · AI evaluation (task metrics on reviewed datasets, abstention behaviour).

## Tooling direction

JUnit + Mockito + Spring Security Test + Testcontainers + ArchUnit + JaCoCo (justified thresholds, not coverage theatre); SpotBugs/Semgrep/OWASP Dependency-Check/Trivy as CI matures; Vitest + Testing Library + Playwright for frontend; Ruff + pytest if/when Python jobs land. Introduce scanners incrementally so gates stay green and meaningful — never disable a failing gate to merge.

## Quality gates

- No merge with failing tests, secret-scan hits, or unresolved critical security defects.
- Financial logic changes require golden-file/exception tests and provenance assertions.
- Authorization changes require matrix updates (role × resource × action, allow **and** deny).
- Guardian changes require policy tests for each check, including recheck-at-execution and kill-switch behaviour.
- Migration changes require empty-DB apply + upgrade-path test.
- Every commit report states tests executed and **actual** results, including failures and lessons.

## Review-mandated test additions

Admin MFA enrolment/enforcement/recovery/session-revocation (including production-profile bypass impossibility) · Guardian revocation-race, concurrent-worker claim/fencing, idempotency, emergency-pause, ambiguous-outcome and cancellation-state tests · PostgreSQL role tests (runtime cannot own schema, run DDL, or update/delete audit) · backup restoration drill from M1 · same-origin cookie/CSRF/CORS-denial tests · repository-wide secret scanning in CI (full history) in addition to local Markdown regex checks.
