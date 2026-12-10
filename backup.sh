#!/usr/bin/env bash
# Sauvegarde la base dans backups/ (fichier .sql.gz) et supprime les sauvegardes de plus de 14 jours.
# Planification (tous les jours à 2 h) : crontab -e puis ajouter
#   0 2 * * * /chemin/vers/restaurant/deploy/backup.sh >> /var/log/odelice-backup.log 2>&1
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p backups
f="backups/restaurant-$(date +%F-%H%M).sql.gz"
trap 'rm -f "$f.tmp"' EXIT
docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' | gzip > "$f.tmp"
mv "$f.tmp" "$f"
find backups -name 'restaurant-*.sql.gz' -mtime +14 -delete
echo "Sauvegarde créée : $f ($(du -h "$f" | cut -f1))"
