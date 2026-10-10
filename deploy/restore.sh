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

# Password comes from the db container's MYSQL_ROOT_PASSWORD via MYSQL_PWD, never the command line.
run_mysql() {
  if [[ -n "${MYSQL_CMD:-}" ]]; then
    # shellcheck disable=SC2086
    $MYSQL_CMD "$@"
  else
    docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot "$@"' sh "$@"
  fi
}

if [[ "${CONFIRM:-}" != "yes" ]]; then
  read -r -p "This replaces ALL data in '$DB_NAME' with $file. Type RESTORE to continue: " answer
  [[ "$answer" == "RESTORE" ]] || { echo "Cancelled."; exit 1; }
fi

{ echo "SET FOREIGN_KEY_CHECKS=0;"; gzip -dc "$file"; echo "SET FOREIGN_KEY_CHECKS=1;"; } | run_mysql "$DB_NAME"
echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) restored $DB_NAME from $file"
