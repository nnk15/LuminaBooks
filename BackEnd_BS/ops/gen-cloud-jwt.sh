#!/usr/bin/env bash
set -euo pipefail

TMP_DIR=$(mktemp -d)
trap 'rm -rf "$TMP_DIR"' EXIT

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$TMP_DIR/private.pem" 2>/dev/null
openssl pkey -in "$TMP_DIR/private.pem" -pubout -out "$TMP_DIR/public.pem"

PUB_B64=$(base64 < "$TMP_DIR/public.pem" | tr -d '\r\n')
PRIV_B64=$(base64 < "$TMP_DIR/private.pem" | tr -d '\r\n')

printf 'JWT_PUBLIC_KEY_B64=%s\n\n' "$PUB_B64"
printf 'JWT_PRIVATE_KEY_B64=%s\n' "$PRIV_B64"
