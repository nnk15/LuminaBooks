#!/usr/bin/env bash
set -euo pipefail
base=${1:?Provide the URL of the deployed stack}

for path in / /healthz '/api/books?size=1' '/api/banners?size=1' /api/categories /api/ai/status; do
  curl --silent --show-error --fail --retry 4 --retry-connrefused --max-time 15 "$base$path" > /dev/null
done

for path in /api/contacts /api/orders/my /api/stats/summary; do
  code=$(curl --silent --show-error --max-time 15 --write-out '\n%{http_code}\n' "$base$path" | tail -n 1)
  if [[ "$code" != 401 ]]; then
    printf '%s returned %s; expected 401\n' "$path" "$code" >&2
    exit 1
  fi
done
printf 'Smoke checks passed for %s\n' "$base"
