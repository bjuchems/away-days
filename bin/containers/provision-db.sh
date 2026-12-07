#!/bin/bash
set -euo pipefail
export PGHOST=postgres PGUSER=postgres PGDATABASE=postgres PGCONNECT_TIMEOUT=8
PGPASSWORD=$(cat /run/secrets/postgres_password)
export PGPASSWORD
role_exists=$(psql -XAtqc "SELECT 1 FROM pg_roles WHERE rolname = 'keycloak'")
if [[ $role_exists != 1 ]]; then
    # createuser's password prompt generates the SCRAM verifier client-side.
    password=$(cat /run/secrets/keycloak_db_password)
    printf '%s\n%s\n' "$password" "$password" | createuser --pwprompt --no-superuser --no-createdb --no-createrole keycloak
fi
db_exists=$(psql -XAtqc "SELECT 1 FROM pg_database WHERE datname = 'keycloak'")
if [[ $db_exists != 1 ]]; then
    createdb --owner=keycloak keycloak
fi
PGUSER=keycloak PGDATABASE=keycloak PGPASSWORD=$(cat /run/secrets/keycloak_db_password) \
    psql -XAtqc "SELECT current_user = pg_get_userbyid(datdba) FROM pg_database WHERE datname = current_database()" | grep -qx t
