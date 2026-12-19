# Operations and business-continuity runbook (baseline)

TaxOS must never become a single point of failure for the office. Existing tools remain fallback until a controlled pilot proves reliability. This baseline is expanded each milestone; procedures are only claimed once tested.

## Fallbacks

| Failure | Fallback |
|---|---|
| BlackCoat unavailable | Taxonation.ai + manual legal research |
| TaxOS return module failure | iTax / existing taxation software + manual portal work |
| Portal integration failure | Manual official portal access (never bypass CAPTCHA/OTP/DSC) |
| Email automation failure | Manual Gmail |
| WhatsApp automation failure | Existing manual communication |
| Voice agent failure | Staff phone calls |
| Entire application failure | Exported client/deadline/worklist registers + existing office workflows |

## Early backup and restoration gates (from M1, not deferred to M11)

- M1 includes automated encrypted database backup and a tested restore into a clean environment with the result recorded in project progress.
- **No confidential client data may be processed before successful security and recovery gates** (Admin MFA enforcement, authorization/isolation tests, Guardian deny-path tests, backup + restore drill, secret scanning). Synthetic data only until those gates pass.
- Restore drills repeat on a schedule and after major schema/infrastructure changes; a backup that has never been restored is treated as unproven.

## To be completed before production (M11 gate)

- Automated encrypted database + document backups, separate backup storage/credentials, retention.
- Restore drills with recorded results; application rollback; migration recovery plans.
- Owner-defined RTO/RPO; health monitoring; integration failure alerts.
- Exportable client register, deadline register, worklists; portable office documents.
- Incident procedure: Guardian kill switch, channel pauses, session revocation, provider key rotation, audit preservation.
- Documentation sufficient for the office to operate without sole-developer availability.

## Emergency controls (design requirement from M1)

Global emergency kill switch and per-channel pauses for all external actions; scheduled-action cancellation; revocable authorizations; security alerts. Exercising these must be audited.
