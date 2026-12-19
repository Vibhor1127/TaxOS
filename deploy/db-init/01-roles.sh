#!/bin/sh
set -eu
# Separate migration / runtime / maintenance roles. Runtime never owns the schema.
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<SQL
CREATE ROLE taxos_migration LOGIN PASSWORD '$TAXOS_MIGRATION_PASSWORD';
CREATE ROLE taxos_runtime LOGIN PASSWORD '$TAXOS_RUNTIME_PASSWORD';
CREATE ROLE taxos_maintenance LOGIN PASSWORD '$TAXOS_MAINTENANCE_PASSWORD';
ALTER SCHEMA public OWNER TO taxos_migration;
GRANT CONNECT ON DATABASE taxos TO taxos_runtime, taxos_maintenance;
SQL
