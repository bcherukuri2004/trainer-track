#!/usr/bin/env bash
# Restores a backup made by backup.sh. THIS REPLACES ALL CURRENT DATA.
#
#   ./restore.sh backups/trainertrack-20261010-023000.sql.gz
#
# Stop the backend first so nobody writes during the restore:
#   docker compose stop backend && ./restore.sh <file> && docker compose start backend
set -euo pipefail
cd "$(dirname "$0")"

file="${1:?usage: ./restore.sh <backup.sql.gz>}"
DB_NAME="${DB_NAME:-trainertrack}"
[[ -f "$file" ]] || { echo "No such file: $file" >&2; exit 1; }
gzip -t "$file" || { echo "Backup file is corrupt: $file" >&2; exit 1; }
gzip -dc "$file" | tail -n 1 | grep -q "Dump completed" || { echo "Backup is incomplete: $file" >&2; exit 1; }

if [[ -z "${MYSQL_CMD:-}" ]]; then
  # shellcheck disable=SC1091
  [[ -f .env ]] && set -a && . ./.env && set +a
  MYSQL_CMD="docker compose exec -T db mysql -uroot -p${DB_ROOT_PASSWORD:?DB_ROOT_PASSWORD missing in .env}"
fi

if [[ "${CONFIRM:-}" != "yes" ]]; then
  read -r -p "This replaces ALL data in '$DB_NAME' with $file. Type RESTORE to continue: " answer
  [[ "$answer" == "RESTORE" ]] || { echo "Cancelled."; exit 1; }
fi

# shellcheck disable=SC2086
{ echo "SET FOREIGN_KEY_CHECKS=0;"; gzip -dc "$file"; echo "SET FOREIGN_KEY_CHECKS=1;"; } | $MYSQL_CMD "$DB_NAME"
echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) restored $DB_NAME from $file"
