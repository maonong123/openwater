#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
env_file="$root/.env"
project_name="openwater"
output=""
restore=""
confirm=false
usage() {
  printf '%s\n' 'Usage: bash scripts/backup.sh [--env-file PATH] [--project-name NAME] --output FILE'
  printf '%s\n' '       bash scripts/backup.sh [--env-file PATH] [--project-name NAME] --restore FILE --confirm-restore'
  printf '%s\n' 'Backup writes a MySQL dump. Restore is refused unless --confirm-restore is explicit.'
}
fail() { printf 'Backup operation failed: %s\n' "$1" >&2; exit 1; }
while [[ $# -gt 0 ]]; do
  case "$1" in
    --env-file) [[ $# -ge 2 ]] || fail 'missing --env-file path'; env_file="$2"; shift 2 ;;
    --project-name) [[ $# -ge 2 ]] || fail 'missing --project-name value'; project_name="$2"; shift 2 ;;
    --output) [[ $# -ge 2 ]] || fail 'missing --output path'; output="$2"; shift 2 ;;
    --restore) [[ $# -ge 2 ]] || fail 'missing --restore path'; restore="$2"; shift 2 ;;
    --confirm-restore) confirm=true; shift ;;
    --help|-h) usage; exit 0 ;;
    *) fail "unknown argument: $1" ;;
  esac
done
[[ -n "$output" || -n "$restore" ]] || fail 'specify --output FILE or --restore FILE'
[[ -z "$output" || -z "$restore" ]] || fail 'backup and restore cannot be used together'
if [[ -n "$restore" ]]; then
  [[ "$confirm" == true ]] || fail 'restore requires --confirm-restore'
  [[ -f "$restore" ]] || fail "backup file not found: $restore"
  [[ -s "$restore" ]] || fail 'backup file is empty'
else
  [[ "$confirm" == false ]] || fail '--confirm-restore is only valid with --restore'
  [[ ! -e "$output" && ! -L "$output" ]] || fail 'backup output already exists'
fi
[[ -f "$env_file" ]] || fail "configuration file not found: $env_file"
command -v docker >/dev/null || fail 'Docker is required'
docker compose version >/dev/null || fail 'Docker Compose v2 or newer is required'
compose=(docker compose --project-directory "$root" --env-file "$env_file" --project-name "$project_name" -f "$root/docker-compose.yml")
if [[ -n "$restore" ]]; then
  "${compose[@]}" exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot openwater' < "$restore"
  printf 'Restored database from %s\n' "$restore"
  exit 0
fi
mkdir -p "$(dirname "$output")"
temporary="$(umask 077; mktemp "$(dirname "$output")/.openwater-backup.XXXXXXXX.tmp")"
trap 'rm -f -- "$temporary"' EXIT
"${compose[@]}" exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump --single-transaction --routines --triggers -uroot openwater' > "$temporary"
[[ -s "$temporary" ]] || fail 'backup output is empty'
# 同目录硬链接一次发布，目标存在时拒绝，避免检查与写入之间覆盖旧备份。
link "$temporary" "$output" || fail 'cannot publish backup without overwriting an existing path'
printf 'Created database backup: %s\n' "$output"
