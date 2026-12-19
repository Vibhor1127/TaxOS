#!/bin/bash
# Encrypted, integrity-protected, atomic backup. Least-privilege maintenance role (SELECT only).
# Usage: TAXOS_BACKUP_PASSPHRASE=... ./scripts/backup-db.sh [output-dir]
set -euo pipefail
umask 077
OUT_DIR="${1:-backups}"; mkdir -p "$OUT_DIR"; chmod 700 "$OUT_DIR"
: "${TAXOS_BACKUP_PASSPHRASE:?Set TAXOS_BACKUP_PASSPHRASE (never commit it)}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
FINAL="$OUT_DIR/taxos-$STAMP.dump.enc"
TMP="$(mktemp "$OUT_DIR/.taxos-$STAMP.XXXXXX.tmp")"
trap 'rm -f "$TMP"' EXIT
docker compose exec -T db pg_dump -U taxos_maintenance -d taxos --format=custom --no-owner \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass env:TAXOS_BACKUP_PASSPHRASE \
  > "$TMP"
# Authenticated integrity: HMAC-SHA256 over ciphertext, keyed by passphrase.
openssl dgst -sha256 -hmac "$TAXOS_BACKUP_PASSPHRASE" -r "$TMP" | awk '{print $1}' > "$TMP.hmac"
chmod 600 "$TMP" "$TMP.hmac"
mv "$TMP.hmac" "$FINAL.hmac"
mv "$TMP" "$FINAL"
trap - EXIT
echo "Encrypted backup written atomically: $FINAL (+ .hmac)"
