#!/bin/sh
# Exécuté UNE SEULE FOIS, à la création du volume PostgreSQL :
# crée l'utilisateur et la base dédiés à Zitadel (séparés de ceux de Tuttiplan).
set -eu

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
	-v mdp="$ZITADEL_DB_PASSWORD" <<'SQL'
CREATE ROLE zitadel LOGIN PASSWORD :'mdp';
CREATE DATABASE zitadel OWNER zitadel;
SQL
