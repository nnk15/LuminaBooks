#!/usr/bin/env bash
set -euo pipefail

runtime=${1:-.runtime}
umask 077
mkdir -p "$runtime/keys"
runtime=$(cd "$runtime" && pwd -P)
if command -v cygpath > /dev/null 2>&1; then
  runtime=$(cygpath -am "$runtime")
fi

if [[ ! -f "$runtime/keys/private.pem" ]]; then
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$runtime/keys/private.pem.tmp" 2>/dev/null
  mv "$runtime/keys/private.pem.tmp" "$runtime/keys/private.pem"
fi
if [[ ! -f "$runtime/keys/public.pem" ]]; then
  openssl pkey -in "$runtime/keys/private.pem" -pubout -out "$runtime/keys/public.pem.tmp"
  mv "$runtime/keys/public.pem.tmp" "$runtime/keys/public.pem"
fi
# The parent directory is private on the host. The mounted files must be readable by the app UID.
chmod 0700 "$runtime" "$runtime/keys"
chmod 0444 "$runtime/keys/private.pem" "$runtime/keys/public.pem"

if [[ ! -f "$runtime/.env" ]]; then
  {
    printf 'COMMERCE_DB_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'COMMERCE_DB_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'CONTENT_DB_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'CONTENT_DB_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'GRAFANA_ADMIN_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'ADMIN_USERNAME=lumina-admin\n'
    printf 'ADMIN_PASSWORD=%s\n' "$(openssl rand -hex 20)"
    printf 'JWT_PUBLIC_KEY_FILE="%s/keys/public.pem"\n' "$runtime"
    printf 'JWT_PRIVATE_KEY_FILE="%s/keys/private.pem"\n' "$runtime"
  } > "$runtime/.env.tmp"
  mv "$runtime/.env.tmp" "$runtime/.env"
fi
printf 'Configuration available in %s/.env\n' "$runtime"
