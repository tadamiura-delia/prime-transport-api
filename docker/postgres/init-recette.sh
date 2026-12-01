#!/bin/bash
# Exécuté au premier démarrage uniquement (volume vide), comme init.sql en dev.
# Les mots de passe viennent des variables d'environnement (fichier .env.recette), jamais du dépôt.
# psql les insère avec :'variable', qui les entoure de quotes et les échappe.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" \
	-v app_password="$APP_DB_PASSWORD" \
	-v kc_password="$KC_DB_PASSWORD" <<'EOSQL'
CREATE USER app WITH PASSWORD :'app_password';
CREATE DATABASE app OWNER app;

CREATE USER keycloak WITH PASSWORD :'kc_password';
CREATE DATABASE keycloak OWNER keycloak;
EOSQL
