#!/bin/sh
# Tägliche Sicherung beider Datenbanken (per cron, siehe docs/HOSTING.md).
# Legt komprimierte Dumps in ~/bebetter-backups ab und löscht Dumps, die älter als 14 Tage sind.
set -eu
cd "$(dirname "$0")"
ZIEL="${BACKUP_DIR:-$HOME/bebetter-backups}"
mkdir -p "$ZIEL"
STAND=$(date +%Y-%m-%d_%H%M)
docker compose -f docker-compose.prod.yml exec -T db pg_dump -U bebetter bebetter | gzip > "$ZIEL/bebetter_$STAND.sql.gz"
docker compose -f docker-compose.prod.yml exec -T nutrition-db pg_dump -U bebetter bebetter_nutrition | gzip > "$ZIEL/nutrition_$STAND.sql.gz"
find "$ZIEL" -name '*.sql.gz' -mtime +14 -delete
