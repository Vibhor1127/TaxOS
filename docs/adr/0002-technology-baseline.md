# ADR-0002: Technology baseline and version policy

**Status:** Accepted, Milestone 0 (19 Dec 2026). Exact patch pins are locked and re-verified against official documentation/registries at scaffold time (M1); this ADR records the verified baseline direction, not a promise that patches won't move.

**Verified 19 Dec 2026:** Spring Boot 4.2.0 is the current stable line (Java 17 minimum, compatible to Java 27; Java 25 is the current LTS). npm registry: react/react-dom 19.3.1, vite 8.4.4, typescript 7.1.2, tailwindcss 4.3.5, @vitejs/plugin-react 6.3.1, vitest 5.1.2. PostgreSQL 19.0 released Nov 2026; 18.x is mature (18.7) and supported to Nov 2030; BlackCoat uses PostgreSQL 17.

**Decision:**
- **Java 25 LTS + Spring Boot 4.2.x + Maven** (wrapper). Maven over Gradle: declarative, predictable for a solo developer, first-class Spring support. Spring Security, Data JPA/Hibernate, Bean Validation, Flyway, springdoc OpenAPI, Actuator.
- **React 19.3.x + TypeScript + Vite 8.4.x + Tailwind CSS 4.3.x**, Node 24 LTS, npm with lockfile. TanStack Query, React Hook Form, Zod; Radix/shadcn-style accessible primitives. Additional libraries (Zustand, Recharts, Tiptap, PDF.js, Motion) only when a milestone needs them. TypeScript exact version pinned at scaffold after checking Vite/plugin compatibility (registry latest may outpace template support).
- **PostgreSQL 18** for TaxOS (mature patches, long support, close to BlackCoat's 17 for operational familiarity); evaluate 19 before production. Testcontainers with the same major version.
- **Python 3.12+** later for bounded processing (FastAPI/Pydantic/Decimal where justified); outputs are proposals validated by Java.
- **Docker + Docker Compose** for local PostgreSQL/services; GitHub Actions CI.

**Consequences:** Current, supported stack with long runway; Spring Boot 4.x/Jackson 3/Jakarta EE 11 changes must be respected (no copying Boot 3 tutorials blindly); dependency upgrades are deliberate, tested changes.

**Alternatives rejected:** Java 21 (shorter runway for greenfield), PostgreSQL 19.0 immediately (brand-new major for a confidentiality-critical system), Gradle (no advantage here), installing the full proposed frontend dependency list up front.

## Official sources recorded (19 Dec 2026) and M1 compatibility verification

- Spring Boot system requirements: https://docs.spring.io/spring-boot/4.0/system-requirements.html (verify the 4.2.x page at scaffold time)
- PostgreSQL versioning/support policy: https://www.postgresql.org/support/versioning/
- Flyway PostgreSQL support: https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database
- springdoc-openapi (Boot 4.x ↔ springdoc 3.x): https://github.com/springdoc/springdoc-openapi and https://springdoc.org/modules.html
- React versions: https://react.dev/versions
- TypeScript handbook/download: https://www.typescriptlang.org/docs/tutorial.html
- Vite guide: https://vite.dev/llms-full.txt (guide content; verify Node/plugin requirements in the current Vite guide at scaffold time)
- Package versions were also checked against the npm registry (`npm view`) on 19 Dec 2026.

During M1, before locking exact versions, verify compatibility as a matrix — Spring Boot ↔ Java 25, Boot-managed Flyway + `flyway-database-postgresql` ↔ PostgreSQL 18, springdoc-openapi 3.x ↔ Boot 4.2.x, React ↔ TypeScript ↔ Vite/plugin-react ↔ Node 24 — by building and running the scaffold and its tests. Record the locked matrix and any incompatibility in this ADR/project progress; do not silently downgrade security-relevant components to force compatibility.

## M1 locked versions (verified 19 Dec 2026)

Java 25.0.5.1 (Temurin LTS), Spring Boot 4.2.1, Maven 3.9.16 (wrapper), springdoc-openapi 3.3.0, Flyway (Boot-managed) + `flyway-database-postgresql`, PostgreSQL 18, React 19.3.1, Vite 8.4.4, @vitejs/plugin-react 6.3.1, Node 24, Vitest 5.1.2, ESLint 10.17.0. **Compatibility finding:** TypeScript 7.1.2 conflicts with typescript-eslint 8.76.0 peer range (`>=4.8.4 <6.1.0`), so TypeScript is pinned to **6.0.3** until typescript-eslint supports 7.x; recorded rather than forced with legacy-peer-deps.
