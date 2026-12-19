# Requirements traceability matrix

Status key: **Documented** (M0 design) · **In progress** · **Implemented** (code + tests) · **Verified** (acceptance evidence). Nothing below is implemented yet.

| ID | Requirement area | Milestone | Design reference | Status |
|---|---|---|---|---|
| TAX-01 | Client/business/registration registry, duplicate control | M2 | requirements.md, data-model.md | Documented |
| TAX-02 | RBAC + matter-level authorization, MFA, sessions | M1 | security-and-privacy.md, ADR-0005 | Documented |
| TAX-03 | Workflow templates, state dimensions, tasks | M2–M3 | architecture/overview.md | Documented |
| TAX-04 | Maker–checker exact-version approvals | M3 | data-model.md | Documented |
| TAX-05 | Compliance/deadline engine, sourced rules | M3 | requirements.md | Documented |
| TAX-06 | GST operational workflows | M6 | roadmap.md | Documented |
| TAX-07 | GST reconciliation (post overlap audit) | M6 | module-ownership.md | Documented |
| TAX-08 | Income Tax operational workflows | M7 | requirements.md | Documented |
| TAX-09 | Legal matter coordination (admin only) | M2–M3, M10 | module-ownership.md | Documented |
| TAX-10 | Document administration, integrity, scanning | M4 | threat-model.md | Documented |
| TAX-11 | Office knowledge management | M3–M4 | requirements.md | Documented |
| TAX-12 | Gmail integration, governed inbound | M5 | requirements.md | Documented |
| TAX-13 | WhatsApp Business integration | M8 | requirements.md | Documented |
| TAX-14 | AI calling agent (controlled pilot) | M9 | requirements.md | Documented |
| TAX-15 | Smart reminders/escalation, verified completion | M5, M8 | requirements.md | Documented |
| TAX-16 | TaxOS Guardian deterministic enforcement | M1 skeleton, M5 enforced | ADR-0003 | Documented |
| TAX-17 | Audit system, tamper evidence | M1 | data-model.md | Documented |
| TAX-18 | Durable jobs/outbox, idempotency, recovery | M5 | architecture/overview.md | Documented |
| TAX-19 | TaxOS AI/ML, provider abstraction, privacy gate | M5+ evaluated | security-and-privacy.md | Documented |
| TAX-20 | BlackCoat mock adapter + draft contracts | M1 mock, M10 live | blackcoat-integration.md | Documented |
| TAX-21 | Professional UI/UX, dashboards, i18n | M1 shell, M2+ | requirements.md | Documented |
| TAX-22 | Business continuity, backups, exports, fallbacks | Design M1, proven M11 | operations/runbook.md | Documented |
| TAX-23 | DevSecOps, CI, scanning, observability | M1 | testing-strategy.md | Documented |
| TAX-24 | Testing quality gates | All | testing-strategy.md | Documented |
