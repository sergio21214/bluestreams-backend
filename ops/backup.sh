#!/usr/bin/env bash
set -euo pipefail

umask 077

ROOT="${BLUESTREAMS_ROOT:-/mnt/bluestreams/BackUp/repos/bluestreams}"
OUT="${BLUESTREAMS_BACKUP_DIR:-/mnt/bluestreams/BackUp/backups/bluestreams}"
RETENTION_DAYS="${BLUESTREAMS_BACKUP_RETENTION_DAYS:-14}"
OFFSITE_DIR="${BLUESTREAMS_BACKUP_OFFSITE_DIR:-}"
POSTGRES_CONTAINER="${BLUESTREAMS_POSTGRES_CONTAINER:-bluestreams-postgres}"

if [[ ! -f "$ROOT/.env" ]]; then
  echo "ERROR: $ROOT/.env not found" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1091
source "$ROOT/.env"
set +a

: "${POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required}"

mkdir -p "$OUT/db" "$OUT/config"
chmod 700 "$OUT"

timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
db_file="$OUT/db/myflix-$timestamp.dump"
config_file="$OUT/config/bluestreams-$timestamp.tar.gz"

docker exec -e PGPASSWORD="$POSTGRES_PASSWORD" "$POSTGRES_CONTAINER" \
  pg_isready -U myflix -d myflix >/dev/null

docker exec -e PGPASSWORD="$POSTGRES_PASSWORD" "$POSTGRES_CONTAINER" \
  pg_dump -U myflix -d myflix --format=custom --no-owner --no-privileges \
  > "$db_file"
chmod 600 "$db_file"

tar -C "$ROOT" -czf "$config_file" \
  .env docker-compose.yml monitoring secrets
chmod 600 "$config_file"

sha256sum "$db_file" "$config_file" > "$OUT/latest.sha256"
chmod 600 "$OUT/latest.sha256"

if [[ -n "$OFFSITE_DIR" ]]; then
  mkdir -p "$OFFSITE_DIR/db" "$OFFSITE_DIR/config"
  chmod 700 "$OFFSITE_DIR"
  cp "$db_file" "$OFFSITE_DIR/db/"
  cp "$config_file" "$OFFSITE_DIR/config/"
  cp "$OUT/latest.sha256" "$OFFSITE_DIR/"
fi

find "$OUT/db" -type f -name '*.dump' -mtime +"$RETENTION_DAYS" -delete
find "$OUT/config" -type f -name '*.tar.gz' -mtime +"$RETENTION_DAYS" -delete
find "$OUT/db" -type f -name '*.dump' -printf '%f\n' | sort | tail -1 > "$OUT/latest-db.txt"
find "$OUT/config" -type f -name '*.tar.gz' -printf '%f\n' | sort | tail -1 > "$OUT/latest-config.txt"

echo "Backup complete:"
echo "  database: $db_file"
echo "  config:   $config_file"
echo "  checksum: $OUT/latest.sha256"
