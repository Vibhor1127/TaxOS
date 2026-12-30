# AGENTS.md — TaxOS engineering rules

These rules bind every human and AI contributor. If a task conflicts with them, stop and surface the conflict instead of improvising.

## Scope and authority

1. Develop **exclusively** in this TaxOS repository. Never modify, rebuild, or duplicate BlackCoat V2; prepare mock integration contracts only until the owner explicitly authorizes integration.
2. Work milestone by milestone (see `docs/roadmap.md`). Do not attempt the whole platform in one change.
3. After the initial baseline, use dedicated feature branches and pull requests. **Never merge to `main`, deploy, or incur paid-service/inference costs without explicit owner approval.**
4. Inspect repository and remote state before every session. Prevent overlapping writers from making conflicting changes; one writer owns a branch/migration set at a time.
5. Commits/pushes of development changes are authorized; report **after every commit**: milestone/task, SHA + GitHub link, branch, features, architecture/security improvements, tests executed and actual results, errors, root causes/resolutions, lessons learned, outstanding risks, next task.

## Data and confidentiality

6. Never commit credentials, API keys, client documents, personal information, or confidential office records — even if the repository becomes private. It may remain public only during synthetic-data-only development. Use synthetic data only in development and tests, and no confidential client data before security + backup/restore gates pass.
7. Never process real client data in uncontrolled development, train on confidential data without authorization, or send confidential material to an external model/provider by default.
8. Mask sensitive identifiers (PAN, GSTIN, contact details) outside contexts that need them; collect the minimum necessary.
9. Preserve original documents immutably; version everything; bind approvals to exact version + SHA-256.

## Engineering

10. Java/Spring Boot is the authority for identity, permissions, workflow state, approvals, financial records, and communication authorization. Python outputs are proposals the Java core validates. Rust only with profiling evidence.
11. Secure modular monolith first; no premature microservices/Kubernetes/Kafka/Redis. Enforce module boundaries with architecture tests as code lands.
12. Server-side authorization on every protected operation, including negative-path tests. Frontend visibility is never a security boundary.
13. Every protected external action passes TaxOS Guardian immediately before execution; no bypass path. AI proposes, deterministic code executes.
14. Exact money math (`BigDecimal`/`Decimal`), explicit rounding, provenance for derived amounts, never coerce invalid/missing to zero.
15. Statutory rules and deadlines: deterministic, sourced, versioned, verified. Never let an LLM invent or silently change them. Distinguish practitioner notes from verified law.
16. Never bypass CAPTCHA, OTP, DSC, portal authentication, or platform restrictions. Manual filing/communication fallbacks must remain available.
17. Never weaken security controls or disable/delete tests to make CI pass. Report unresolved defects honestly.
18. Pin maintained, compatible dependency versions verified against official docs/registries at scaffold time; lock dependencies; scan for vulnerabilities and secrets.
19. Keep docs synchronized: `docs/project-progress.md`, ADRs, `docs/technical-debt.md`, `docs/lessons-learned.md`, traceability matrix. An interface or data model existing does not mean a feature is complete; mock data must be labelled as mock.

## Professional responsibility

20. The advocate is the final professional authority. Staff cannot approve their own work. Standing authorizations are bounded and revocable, never unrestricted.
21. Distinguish prepared / reviewed / approved / submitted / acknowledged / completed. Never mark work completed without evidence.
22. No silent messages or calls. Communications require consent/eligibility, approved templates/scripts, quiet hours, attempt limits, opt-out, and human escalation. The calling agent must disclose it is automated and never impersonate the advocate or collect OTPs/passwords.

## Permanent engineering rules (M2.5, 2026-12-19)
- Green CI is not acceptance. Every feature needs frontend-backend contract verification,
  real-browser verification and visual acceptance before completion is claimed.
- Professional UI ships with the feature, never postponed to a final milestone.
- Skill-based development: select relevant skills, verify availability, never claim
  unread skills were used, never execute untrusted scripts.
- Security regression tests and independent review precede owner merge approval.
- Honest evidence: exact commit, commands, actual results, screenshots, limitations.
