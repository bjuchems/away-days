#!/bin/bash
set -euo pipefail
export PGHOST=postgres PGUSER=postgres PGDATABASE=postgres PGCONNECT_TIMEOUT=8
PGPASSWORD=$(cat /run/secrets/postgres_password)
export PGPASSWORD
provision() {
    local role=$1 credential=$2 password
    password=$(cat "/run/secrets/$credential")
    if [[ $(psql -XAtqc "SELECT 1 FROM pg_roles WHERE rolname = '$role'") != 1 ]]; then
        printf '%s\n%s\n' "$password" "$password" | createuser --pwprompt --no-superuser --no-createdb --no-createrole "$role"
    fi
    if [[ $(psql -XAtqc "SELECT 1 FROM pg_database WHERE datname = '$role'") != 1 ]]; then
        createdb --owner="$role" "$role"
    fi
    PGUSER="$role" PGDATABASE="$role" PGPASSWORD="$password" \
        psql -XAtqc "SELECT current_user = pg_get_userbyid(datdba) FROM pg_database WHERE datname = current_database()" | grep -qx t
}

provision keycloak keycloak_db_password
provision user_management user_db_password
