# M2.5 Audit, Defect Inventory and Design Proposal (2026-12-19)

## Owner rejection acknowledged
Login rendered as almost entirely unstyled HTML. Root cause: no stylesheet was ever
integrated (`frontend/src` had zero CSS); green CI was treated as acceptance evidence.
That was an engineering failure. M3 stopped, PR #3 not merged.

## Skill availability (honest)
- `C:\Users\KIIT0001\TaxOS-AI-Engineering` is NOT accessible from this environment.
- `TaxOS-Selected-Skills.txt` was referenced but not attached to this chat; its contents
  have NOT been read. No claim of skill execution is made.
- Applied instead: equivalent capabilities (design-system tokens, systematic debugging,
  verification-before-completion) implemented directly. Owner may attach selected skill
  files for verbatim adoption; untrusted scripts will not be executed.

## Confirmed defects (dc948b5) and remediation
1. No design system / stylesheet -> `frontend/src/styles.css` token-based design system.
2. Weak interaction tests -> component interaction tests + Playwright suite in repo (e2e/).
3. No browser E2E job -> Playwright job now in docs/ci/ci.yml template; owner sync required before it runs in Actions.
4. Pagination missing in UI -> Prev/Next wired to backend page/size.
5. Client type hardcoded -> selector (INDIVIDUAL/BUSINESS/TRUST/OTHER).
6. Registration type hardcoded GSTIN -> selector (GSTIN/PAN/TAN/IEC/OTHER).
7. Task list omitted assignee/dueDate -> API + UI now include both.
8. Archived businesses in client detail -> filtered server-side.
9. Staff enabled status omitted -> included in API + UI.
10. READ-only mutation buttons -> disabled (previous round) + archive-client guarded.
11. Stale-response gaps -> sequence guards (previous round) retained.
12. Technical error codes shown -> friendly message mapping in UI.

## Traceability (requirement -> UI -> API -> DB -> test)
- Auth/MFA: App.tsx -> /api/auth/* -> app_user/user_session/mfa_* -> SecureFoundationIT + App.test
- Clients: OfficeWorkspace -> /api/clients -> client/resource_grant -> IT m2* + workspace test
- Businesses/contacts/registrations: workspace -> /api/clients/{id}/... -> business/contact/registration -> IT
- Tasks: workspace -> /api/tasks -> office_task -> IT
- Grants/staff: workspace (ADMIN) -> /api/admin/* -> resource_grant/app_user -> IT admin protection
- Guardian/audit/outbox/idempotency: backend-only -> guardian_*/audit_event/outbox_event/idempotency_key -> IT

## Design proposal (for owner approval)
Original enterprise legal/tax identity: deep navy (#0f2a4a) + slate neutrals, restrained
teal accent (#0e7c7b), 16px body, system serif display for headings paired with clean sans
body, 8px spacing scale, cards with 1px borders (no glassmorphism/gradients), status pills,
sidebar shell on desktop collapsing to top bar on mobile, light theme first with dark tokens
defined. Screens: centered login card; dashboard stat row + task/client panels; client
directory table with search/pagination; client profile sections; task board list.
Mockups are implemented as the live styled UI for owner review rather than static images,
so approval is based on the real rendered application.

## Browser verification limitation (honest)
This environment has no Docker; full Compose + Playwright verification runs in CI
(template updated) and must be confirmed on the owner's Docker Desktop. No visual
verification is claimed until screenshots from a real browser are reviewed.
