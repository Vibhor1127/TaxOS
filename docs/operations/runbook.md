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

## To be defined and tested before production (M11 gate)

- Automated encrypted database + document backups, separate backup storage/credentials, retention.
- Restore drills with recorded results; application rollback; migration recovery plans.
- Owner-defined RTO/RPO; health monitoring; integration failure alerts.
- Exportable client register, deadline register, worklists; portable office documents.
- Incident procedure: Guardian kill switch, channel pauses, session revocation, provider key rotation, audit preservation.
- Documentation sufficient for the office to operate without sole-developer availability.

## Emergency controls (design requirement from M1)

Global emergency kill switch and per-channel pauses for all external actions; scheduled-action cancellation; revocable authorizations; security alerts. Exercising these must be audited.
