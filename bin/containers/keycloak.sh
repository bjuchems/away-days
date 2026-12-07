#!/bin/bash
set -eu
export KCRAW_DB_PASSWORD="$(cat /run/secrets/keycloak_db_password)"
export KCRAW_BOOTSTRAP_ADMIN_CLIENT_SECRET="$(cat /run/secrets/bootstrap_client_secret)"
exec /opt/keycloak/bin/kc.sh start
