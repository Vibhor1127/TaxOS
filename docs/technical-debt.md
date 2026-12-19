# Technical debt and outstanding decisions

| ID | Item | Risk | Resolution gate |
|---|---|---|---|
| TD-01 | Repository is **public**; owner decision (19 Dec 2026 review): it may remain public during synthetic-data-only development. Real client data, credentials, confidential documents, and sensitive office records must never be committed, even if it later becomes private. | Accidental exposure if real office material is ever added | Synthetic-data-only discipline, secret scanning, role-title-only docs; revisit visibility before any pilot |
| TD-02 | Confidential AI processing architecture unresolved (external inference for real client material) | Privacy/professional-confidentiality breach if enabled prematurely | Provider-terms + privacy review; default OFF until approved |
| TD-03 | RTO/RPO and backup storage not yet defined; backup/restore testing moved **early** by review | Office disruption, data loss | Encrypted backup + tested restore in M1; no confidential data before security/recovery gates; RTO/RPO owner-defined before pilot |
| TD-04 | Document storage backend + malware scanning + parser isolation undecided; possible paid cost | Insecure/expensive document handling | M4 decision with cost approval |
| TD-05 | Gmail account/scopes, WhatsApp number compatibility, voice provider/telecom rules unverified | Rework or non-compliant communications | Verify before M5/M8/M9 respectively |
| TD-06 | Statutory rule content (deadlines/forms/schemas) needs sourced, versioned authoring + professional verification capacity | Wrong deadlines/calculations | Rule verification workflow in M3; no rule ships unverified |
| TD-07 | Audit hash-chain anchoring, storage encryption verification, mandatory MFA enforcement | Tamper/privilege risk in production | M11 hardening; blocks production rollout if critical |
| TD-08 | BlackCoat contract assumptions are draft; its corpus/reviews/judgments incomplete per handover | Integration rework; overstated legal capability | M10 validation vs actual OpenAPI; never claim readiness early |
| TD-09 | No Java/Maven/Docker in the initial development environment; M1 relies on CI + toolchain setup | Slower local iteration, unverified local builds | Set up JDK 25/Maven wrapper/Docker or rely on CI with honest reporting |
| TD-10 | Hindi/English UI scope and staff training needs not yet assessed with office users | Adoption friction | Pilot feedback loop in M11; i18n-ready structure from M1 |
| TD-11 | `.github/workflows/docs-ci.yml` cannot be created by the current GitHub integration (403, workflows permission); exact YAML provided for manual addition | CI not yet running; no CI success may be claimed | Owner adds workflow file manually (or grants workflows permission), then verify an actual passing GitHub Actions run |

- **PRE-PRODUCTION GATE (mandatory):** registration identifiers are currently stored as plain SHA-256 hash + last4. Before any real client data: keyed hashing (HMAC with managed secret) for lookup plus encrypted storage for authorized recovery in tax workflows. Hashing alone cannot recover identifiers. (2026-12-19)
