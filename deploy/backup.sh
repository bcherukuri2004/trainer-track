#!/usr/bin/env bash
# Nightly backup of the TrainerTrack database. Keeps the last $KEEP_DAYS days.
#
#   ./backup.sh                 # run from deploy/, writes deploy/backups/trainertrack-YYYYmmdd-HHMMSS.sql.gz
#
# Cron example (2:30 am every night):
#   30 2 * * * cd /opt/trainertrack/deploy && ./backup.sh >> backups/backup.log 2>&1
#
# MYSQLDUMP_CMD can be overridden (used by the restore test); by default it runs inside the db container.
set -euo pipefail
cd "$(dirname "$0")"

KEEP_DAYS="${KEEP_DAYS:-14}"
BACKUP_DIR="${BACKUP_DIR:-./backups}"
DB_NAME="${DB_NAME:-trainertrack}"
if [[ -z "${MYSQLDUMP_CMD:-}" ]]; then
  # shellcheck disable=SC1091
  [[ -f .env ]] && set -a && . ./.env && set +a
  MYSQLDUMP_CMD="docker compose exec -T db mysqldump -uroot -p${DB_ROOT_PASSWORD:?DB_ROOT_PASSWORD missing in .env}"
fi

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
stamp="$(date +%Y%m%d-%H%M%S)"
tmp="$BACKUP_DIR/.trainertrack-$stamp.sql.gz.partial"
out="$BACKUP_DIR/trainertrack-$stamp.sql.gz"
# Never leave a half-written file behind, whatever fails.
trap 'rm -f "$tmp"; echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) BACKUP FAILED" >&2' ERR

# --single-transaction: consistent snapshot without locking the app.
# shellcheck disable=SC2086
$MYSQLDUMP_CMD --single-transaction --quick --routines --triggers --no-tablespaces \
  --set-gtid-purged=OFF --default-character-set=utf8mb4 "$DB_NAME" | gzip -9 > "$tmp"

# Refuse to keep an obviously broken dump (a failed dump can still produce a small file).
if ! gzip -t "$tmp" || ! gzip -dc "$tmp" | tail -n 1 | grep -q "Dump completed"; then
  rm -f "$tmp"
  echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) BACKUP FAILED: dump incomplete" >&2
  exit 1
fi
mv "$tmp" "$out"
trap - ERR
chmod 600 "$out"
echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) backup ok: $out ($(du -h "$out" | cut -f1))"

find "$BACKUP_DIR" -name 'trainertrack-*.sql.gz' -type f -mtime +"$KEEP_DAYS" -print -delete | sed 's/^/removed old backup: /'
