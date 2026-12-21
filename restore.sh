#!/usr/bin/env bash
# Restaure une sauvegarde : REMPLACE toutes les données actuelles.
# Usage : ./restore.sh backups/restaurant-2026-12-05-0200.sql.gz
set -euo pipefail
cd "$(dirname "$0")"
f="${1:?Usage : ./restore.sh backups/fichier.sql.gz}"
[ -f "$f" ] || { echo "Fichier introuvable : $f"; exit 1; }
gunzip -t "$f" || { echo "Archive corrompue : $f"; exit 1; }
read -r -p "Ceci REMPLACE toutes les données actuelles. Tapez OUI pour continuer : " a
[ "$a" = "OUI" ] || { echo "Annulé."; exit 1; }
docker compose stop backend
docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d postgres -c "DROP DATABASE IF EXISTS \"$POSTGRES_DB\"" -c "CREATE DATABASE \"$POSTGRES_DB\" OWNER \"$POSTGRES_USER\""'
gunzip -c "$f" | docker compose exec -T db sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
docker compose start backend
echo "✓ Restauration terminée."
