# ADR-0003: TaxOS Guardian deterministic enforcement

**Status:** Accepted, Milestone 0

**Context:** Email/WhatsApp/voice/sharing/filing actions can harm clients and professional standing if sent without authority, to the wrong recipient, or after consent/authorization lapses. An LLM must never be the policy authority.

**Decision:** Every protected external action passes a deterministic Guardian policy check immediately before execution, verifying initiator, permissions, matter access, purpose, recipient, authorization scope/expiry/revocation, approved version, provider eligibility, consent, scheduling/quiet hours, attempt limits, duplicate/idempotency status, emergency pause, and domain constraints. Deny-by-default; decisions logged with policy version; global kill switch and channel pauses; no alternative execution path. AI may propose actions; only Guardian-approved deterministic code executes.

**Consequences:** Slight latency and design discipline in every communication feature; strong auditability and a single place to test deny paths.
