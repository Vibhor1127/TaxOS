#!/bin/sh
# Encrypted logical backup. Usage: TAXOS_BACKUP_PASSPHRASE=... ./scripts/backup-db.sh [output-dir]
set -eu
OUT_DIR="${1:-backups}"; mkdir -p "$OUT_DIR"
: "${TAXOS_BACKUP_PASSPHRASE:?Set TAXOS_BACKUP_PASSPHRASE (never commit it)}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
docker compose exec -T db pg_dump -U taxos_maintenance -d taxos --format=custom \
  | openssl enc -aes-256-cbc -pbkdf2 -salt -pass env:TAXOS_BACKUP_PASSPHRASE \
  > "$OUT_DIR/taxos-$STAMP.dump.enc"
echo "Encrypted backup written: $OUT_DIR/taxos-$STAMP.dump.enc"
