#!/usr/bin/env bash

# Read the environment with Compose so its quoting stays intact.
stack() {
  local release=$1
  shift
  docker compose -p "$project" --project-directory "$release" \
    --env-file "$state/.env" --env-file "$release/images.env" -f "$release/compose.yaml" "$@"
}

backup() {
  local release=$1 snapshot
  umask 077
  mkdir -p "$state/backups"
  snapshot=$(mktemp -d "$state/backups/.partial-$(date -u +%Y%m%dT%H%M%SZ)-XXXXXX")
  for domain in commerce content; do
    stack "$release" exec -T "$domain-db" sh -ec \
      'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --no-tablespaces "$MYSQL_DATABASE"' \
      | gzip > "$snapshot/$domain.sql.gz"
    # Docker CLI can emit a tar archive directly from a container's uploads directory.
    stack "$release" cp "$domain:/data/uploads/." - | gzip > "$snapshot/$domain-uploads.tar.gz"
    gzip -t "$snapshot/$domain.sql.gz" "$snapshot/$domain-uploads.tar.gz"
  done
  mv "$snapshot" "$state/backups/${snapshot##*/.partial-}"
  local retention_days=${BACKUP_RETENTION_DAYS:-14}
  if [[ "$retention_days" =~ ^[0-9]+$ && "$retention_days" -gt 0 ]]; then
    find "$state/backups" -mindepth 1 -maxdepth 1 -type d ! -name '.partial-*' -mtime "+$retention_days" -exec rm -rf {} +
  fi
}

activate() {
  local release=$1 name
  stack "$release" up -d --no-build --wait --wait-timeout 240 || return 1
  name=$(stack "$release" port web 8080) || return 1
  bash "$release/ops/smoke.sh" "http://$name"
}
