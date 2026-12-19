# ADR-0004: BlackCoat V2 boundary

**Status:** Accepted, Milestone 0

**Context:** BlackCoat V2 is independently developed and substantially implemented for legal intelligence/litigation/drafting. Duplicating it inside TaxOS would waste solo-developer capacity and create competing authorities.

**Decision:** TaxOS never modifies/rebuilds BlackCoat, never shares its database, and never duplicates its legal engine. TaxOS builds office operations, a mock integration adapter, ID mappings, and draft versioned contracts. Live integration only at M10 with explicit owner approval and validation against BlackCoat's then-current OpenAPI. TaxOS remains independently useful with BlackCoat unavailable; neither system bypasses the other's privacy/approval policies.

**Consequences:** Some coordination overhead and eventual contract negotiation; clear ownership and parallel progress without blocking TaxOS on BlackCoat maturity.
