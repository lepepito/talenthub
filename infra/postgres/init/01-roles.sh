#!/bin/sh
# L'application n'utilise jamais le propriétaire de la base : ce compte-ci ne peut pas
# contourner la sécurité au niveau des lignes.
set -e
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
     -v app_password="$APP_DB_PASSWORD" <<'SQL'
CREATE ROLE talenthub_app LOGIN PASSWORD :'app_password' NOSUPERUSER NOBYPASSRLS;
SQL
