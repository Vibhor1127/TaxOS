#!/bin/sh
# Restore an encrypted backup into a CLEAN database and verify. Usage:
# TAXOS_BACKUP_PASSPHRASE=... ./scripts/restore-db.sh backups/taxos-....dump.enc
set -eu
: "${TAXOS_BACKUP_PASSPHRASE:?Set TAXOS_BACKUP_PASSPHRASE}"
FILE="${1:?backup file required}"
openssl enc -d -aes-256-cbc -pbkdf2 -pass env:TAXOS_BACKUP_PASSPHRASE -in "$FILE" \
  | docker compose exec -T db pg_restore -U taxos_maintenance -d taxos --clean --if-exists --no-owner
docker compose exec -T db psql -U taxos_maintenance -d taxos -tAc \
  "SELECT count(*) FROM flyway_schema_history WHERE success"
echo "Restore verified (successful Flyway migrations counted above)."
