#!/usr/bin/env sh
set -eu

if [ -n "${JWT_PUBLIC_KEY_B64:-}" ]; then
  printf '%s' "$JWT_PUBLIC_KEY_B64" | tr -d '[:space:]' | base64 -d > /tmp/jwt-public.pem
  chmod 0400 /tmp/jwt-public.pem
  export JWT_PUBLIC_KEY_LOCATION=/tmp/jwt-public.pem
fi

if [ -n "${JWT_PRIVATE_KEY_B64:-}" ]; then
  printf '%s' "$JWT_PRIVATE_KEY_B64" | tr -d '[:space:]' | base64 -d > /tmp/jwt-private.pem
  chmod 0400 /tmp/jwt-private.pem
  export JWT_PRIVATE_KEY_LOCATION=/tmp/jwt-private.pem
fi

exec java ${JAVA_OPTS:-} -jar /app/quarkus-run.jar "$@"
