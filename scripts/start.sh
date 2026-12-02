#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
env_file="$root/.env"
init_only=false
while [[ $# -gt 0 ]]; do
  case "$1" in
    --init-only) init_only=true; shift ;;
    --env-file) [[ $# -ge 2 ]] || { printf '%s\n' 'Missing --env-file path' >&2; exit 1; }; env_file="$2"; shift 2 ;;
    --help|-h) printf '%s\n' 'Usage: bash scripts/start.sh [--init-only] [--env-file PATH]'; exit 0 ;;
    *) printf 'Unknown argument: %s\n' "$1" >&2; exit 1 ;;
  esac
done

if [[ ! -e "$env_file" ]]; then
  command -v openssl >/dev/null || { printf '%s\n' 'OpenSSL is required to generate initial secrets.' >&2; exit 1; }
  db_password="$(openssl rand -hex 32)"
  root_password="$(openssl rand -hex 32)"
  jwt_secret="$(openssl rand -hex 32)"
  (
    umask 077
    set -o noclobber
    printf '%s\n' '# Local configuration. Never commit this file.' \
      'MYSQL_USER=openwater_app' "MYSQL_PASSWORD=$db_password" \
      "MYSQL_ROOT_PASSWORD=$root_password" "WATER_JWT_SECRET=$jwt_secret" \
      'WEB_PORT=8088' 'WEB_BIND_ADDRESS=127.0.0.1' > "$env_file"
  )
  unset db_password root_password jwt_secret
  printf 'Created configuration: %s\n' "$env_file"
else
  printf 'Using existing configuration: %s\n' "$env_file"
fi

if $init_only; then exit 0; fi
command -v docker >/dev/null || { printf '%s\n' 'Docker with Compose v2 or newer is required.' >&2; exit 1; }
docker compose version >/dev/null
docker info >/dev/null 2>&1 || { printf '%s\n' 'Start Docker before running this script.' >&2; exit 1; }
docker compose --project-directory "$root" --env-file "$env_file" -f "$root/docker-compose.yml" \
  up --build -d --wait --wait-timeout 240
printf '%s\n' 'OpenWater is ready. Default URL: http://127.0.0.1:8088 (WEB_PORT in your configuration).'
