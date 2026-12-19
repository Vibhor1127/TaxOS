# Technical debt and outstanding decisions

| ID | Item | Risk | Resolution gate |
|---|---|---|---|
| TD-01 | Repository is **public**; directive also says never commit personal/confidential material. Baseline docs therefore use role titles, not personal details. | Accidental exposure if real office material is ever added | Owner confirms public vs private before M1 adds anything beyond synthetic data |
| TD-02 | Confidential AI processing architecture unresolved (external inference for real client material) | Privacy/professional-confidentiality breach if enabled prematurely | Provider-terms + privacy review; default OFF until approved |
| TD-03 | RTO/RPO, backup storage, restore procedure not yet defined/tested | Office disruption, data loss | Owner-defined objectives; restore drill before pilot (M11), design from M1 |
| TD-04 | Document storage backend + malware scanning + parser isolation undecided; possible paid cost | Insecure/expensive document handling | M4 decision with cost approval |
| TD-05 | Gmail account/scopes, WhatsApp number compatibility, voice provider/telecom rules unverified | Rework or non-compliant communications | Verify before M5/M8/M9 respectively |
| TD-06 | Statutory rule content (deadlines/forms/schemas) needs sourced, versioned authoring + professional verification capacity | Wrong deadlines/calculations | Rule verification workflow in M3; no rule ships unverified |
| TD-07 | Audit hash-chain anchoring, storage encryption verification, mandatory MFA enforcement | Tamper/privilege risk in production | M11 hardening; blocks production rollout if critical |
| TD-08 | BlackCoat contract assumptions are draft; its corpus/reviews/judgments incomplete per handover | Integration rework; overstated legal capability | M10 validation vs actual OpenAPI; never claim readiness early |
| TD-09 | No Java/Maven/Docker in the initial development environment; M1 relies on CI + toolchain setup | Slower local iteration, unverified local builds | Set up JDK 25/Maven wrapper/Docker or rely on CI with honest reporting |
| TD-10 | Hindi/English UI scope and staff training needs not yet assessed with office users | Adoption friction | Pilot feedback loop in M11; i18n-ready structure from M1 |
