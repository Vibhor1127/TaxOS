#!/bin/bash
# Restore ONLY into an explicitly isolated recovery database. Never the active app DB.
# Usage: TAXOS_BACKUP_PASSPHRASE=... ./scripts/restore-db.sh <backup.dump.enc> <recovery-db-name>
set -euo pipefail
umask 077
: "${TAXOS_BACKUP_PASSPHRASE:?Set TAXOS_BACKUP_PASSPHRASE}"
FILE="${1:?backup file required}"
RECOVERY_DB="${2:?explicit isolated recovery database name required (e.g. taxos_recovery)}"
if [ "$RECOVERY_DB" = "taxos" ]; then
  echo "Refusing destructive restore into active application database 'taxos'." >&2; exit 1
fi
case "$RECOVERY_DB" in *[!a-z0-9_]*) echo "Invalid recovery DB name" >&2; exit 1;; esac
# Verify authenticated integrity before touching any database.
EXPECTED="$(cat "$FILE.hmac")"
ACTUAL="$(openssl dgst -sha256 -hmac "$TAXOS_BACKUP_PASSPHRASE" -r "$FILE" | awk '{print $1}')"
if [ "$EXPECTED" != "$ACTUAL" ]; then echo "Backup integrity check FAILED" >&2; exit 1; fi
EXISTS="$(docker compose exec -T db psql -U postgres -d postgres -tAc \
  "SELECT 1 FROM pg_database WHERE datname='$RECOVERY_DB'")"
if [ "$EXISTS" = "1" ]; then
  echo "Recovery database '$RECOVERY_DB' already exists; refusing to drop or overwrite it." >&2
  echo "Choose a fresh isolated name." >&2; exit 1
fi
docker compose exec -T db psql -U postgres -d postgres -v ON_ERROR_STOP=1 \
  -c "CREATE DATABASE $RECOVERY_DB OWNER taxos_migration"
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass env:TAXOS_BACKUP_PASSPHRASE -in "$FILE" \
  | docker compose exec -T db pg_restore -U taxos_migration -d "$RECOVERY_DB" --no-owner --exit-on-error
# Verification: schema/migrations, records, grants, auth data presence (counts only).
docker compose exec -T db psql -U taxos_maintenance -d "$RECOVERY_DB" -v ON_ERROR_STOP=1 -tAc \
  "SELECT 'migrations_ok='||count(*) FROM flyway_schema_history WHERE success"
docker compose exec -T db psql -U taxos_maintenance -d "$RECOVERY_DB" -v ON_ERROR_STOP=1 -tAc \
  "SELECT 'users='||count(*)||' audit='||(SELECT count(*) FROM audit_event) FROM app_user"
docker compose exec -T db psql -U taxos_runtime -d "$RECOVERY_DB" -v ON_ERROR_STOP=1 -tAc \
  "SELECT 'runtime_audit_select_ok='||count(*) FROM audit_event"
echo "Restore into isolated '$RECOVERY_DB' verified. Active database untouched."
