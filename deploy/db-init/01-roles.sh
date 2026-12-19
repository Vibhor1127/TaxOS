#!/bin/sh
set -eu
# Separate migration / runtime / maintenance roles. Passwords passed as psql
# variables (quoted literals), never interpolated into SQL text.
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v migration_pw="$TAXOS_MIGRATION_PASSWORD" \
  -v runtime_pw="$TAXOS_RUNTIME_PASSWORD" \
  -v maintenance_pw="$TAXOS_MAINTENANCE_PASSWORD" <<'SQL'
CREATE ROLE taxos_migration LOGIN PASSWORD :'migration_pw';
CREATE ROLE taxos_runtime LOGIN PASSWORD :'runtime_pw';
CREATE ROLE taxos_maintenance LOGIN PASSWORD :'maintenance_pw';
ALTER SCHEMA public OWNER TO taxos_migration;
GRANT CONNECT ON DATABASE taxos TO taxos_runtime, taxos_maintenance;
SQL
