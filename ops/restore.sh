#!/usr/bin/env bash
set -euo pipefail

umask 077

ROOT="${BLUESTREAMS_ROOT:-/mnt/bluestreams/BackUp/repos/bluestreams}"
POSTGRES_CONTAINER="${BLUESTREAMS_POSTGRES_CONTAINER:-bluestreams-postgres}"

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <database.dump> [config.tar.gz]" >&2
  exit 1
fi

db_dump="$1"
config_archive="${2:-}"

if [[ ! -f "$db_dump" ]]; then
  echo "ERROR: backup file not found: $db_dump" >&2
  exit 1
fi

if [[ ! -f "$ROOT/.env" ]]; then
  echo "ERROR: $ROOT/.env not found" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1091
source "$ROOT/.env"
set +a

: "${POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required}"

echo "Validating database backup..."
docker exec -i -e PGPASSWORD="$POSTGRES_PASSWORD" "$POSTGRES_CONTAINER" \
  pg_restore --list < "$db_dump" >/dev/null

if [[ -n "$config_archive" ]]; then
  if [[ ! -f "$config_archive" ]]; then
    echo "ERROR: config archive not found: $config_archive" >&2
    exit 1
  fi

  tar -tzf "$config_archive" >/dev/null
fi

echo "Stopping backend before restore..."
(
  cd "$ROOT"
  docker compose stop backend
)

echo "Restoring database..."
docker exec -i -e PGPASSWORD="$POSTGRES_PASSWORD" "$POSTGRES_CONTAINER" \
  psql -U myflix -d myflix -v ON_ERROR_STOP=1 -c \
  "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = 'myflix' AND pid <> pg_backend_pid();" \
  >/dev/null

docker exec -i -e PGPASSWORD="$POSTGRES_PASSWORD" "$POSTGRES_CONTAINER" \
  pg_restore --clean --if-exists --no-owner --no-privileges \
  --exit-on-error -U myflix -d myflix < "$db_dump"

if [[ -n "$config_archive" ]]; then
  echo "Restoring configuration..."
  timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
  backup_root="$ROOT.pre-restore-$timestamp"
  mkdir -p "$backup_root"
  cp "$ROOT/.env" "$backup_root/.env"
  cp "$ROOT/docker-compose.yml" "$backup_root/docker-compose.yml"
  cp -a "$ROOT/monitoring" "$backup_root/monitoring"
  cp -a "$ROOT/secrets" "$backup_root/secrets"
  tar -C "$ROOT" -xzf "$config_archive"
  chmod 600 "$ROOT/.env"
  chmod 700 "$ROOT/secrets"
  echo "Previous configuration saved to $backup_root"
fi

echo "Starting backend..."
(
  cd "$ROOT"
  docker compose up -d backend
)

for attempt in $(seq 1 30); do
  if curl -fsS -o /dev/null -m 5 http://127.0.0.1:8082/music/home; then
    echo "Restore complete; backend is responding."
    exit 0
  fi
  sleep 2
done

echo "ERROR: backend did not become healthy after restore" >&2
exit 1
