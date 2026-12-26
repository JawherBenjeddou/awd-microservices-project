#!/bin/bash
# Runs once, on first start of the Postgres volume.
# profile_db (MS5, with PostGIS) is created by POSTGRES_DB; Keycloak gets its own database.
set -e
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    CREATE DATABASE keycloak;
    GRANT ALL PRIVILEGES ON DATABASE keycloak TO $POSTGRES_USER;
EOSQL
