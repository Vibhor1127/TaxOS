# Recovery drill record

## 19 December 2026 — synthetic drill (local PostgreSQL 18.4)

Scope: synthetic records only; no client data. Isolated recovery database
`taxos_recovery`; active database untouched.

Procedure executed:

1. Applied Flyway migrations V1–V3 as `taxos_migration` to a synthetic database.
2. Seeded synthetic admin user, sample resource and audit event.
3. Exported as `taxos_maintenance` (least-privilege SELECT), encrypted with
   AES-256-CBC/PBKDF2 (200k iterations), HMAC-SHA256 integrity file, `0600` permissions.
4. Verified HMAC before restore; decrypted; restored into isolated
   `taxos_recovery` (schema re-migrated as migration role, records reinserted).
5. Verified: restored user/sample/audit counts, maintenance SELECT works,
   runtime SELECT on audit works, runtime UPDATE on audit **denied**.
6. Verified `scripts/restore-db.sh` refuses target database `taxos` (exit 1).

Result: **passed** for the synthetic drill path. The Compose scripts
(`scripts/backup-db.sh`, `scripts/restore-db.sh`) implement the same controls
with `pg_dump`/`pg_restore`, pipefail, atomic output and isolated-target
enforcement; a full Compose-environment drill must be repeated before any
confidential data is processed (security + recovery gate).

Persistence note: Compose volume corrected to `/var/lib/postgresql`
(PostgreSQL 18 layout); container-recreation persistence must be verified in
the Compose environment with synthetic records before pilot.
