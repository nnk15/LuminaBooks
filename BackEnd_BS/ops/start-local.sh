#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

"$BASH" ops/init-env.sh .runtime
docker compose --env-file .runtime/.env -f compose.yaml -f compose.build.yaml up -d --build --wait --wait-timeout 240
container=$(docker compose --env-file .runtime/.env port web 8080)
"$BASH" ops/smoke.sh "http://$container"
grafana=$(docker compose --env-file .runtime/.env port grafana 3000)
printf 'LuminaBooks: http://%s\nGrafana: http://%s\n' "$container" "$grafana"
