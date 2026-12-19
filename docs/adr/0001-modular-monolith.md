# ADR-0001: Secure modular monolith

**Status:** Accepted, Milestone 0 (19 Dec 2026)

**Context:** 300–500 clients, 1–3 staff, one developer, high confidentiality, complex workflows. Distributed systems would add deployment, transaction, and observability burden without scale justification.

**Decision:** One Spring Boot deployable organized by business capability with explicit module interfaces and ArchUnit boundary tests; PostgreSQL-backed jobs/outbox; no Kubernetes/Kafka/Redis/microservices until a measured need exists. Python processing is added as bounded jobs/services only when justified; Rust only after profiling.

**Consequences:** Single transactional authority and simpler operations/backup; module discipline must be actively enforced to avoid a big ball of mud; later extraction remains possible along module seams.

**Alternatives rejected:** Microservices-first; event-streaming platform; separate service per tax type.
