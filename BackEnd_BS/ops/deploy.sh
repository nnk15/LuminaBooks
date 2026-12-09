#!/usr/bin/env bash
set -euo pipefail

state=$(cd "${1:?Provide the environment directory}" && pwd -P)
candidate=$(cd "${2:?Provide the release directory}" && pwd -P)
project=${3:?Provide the Compose project name}
source "$candidate/ops/stack.sh"

# Backups and deployments for the same environment share one lock.
exec 9>"$state/deployment.lock"
flock -x 9
previous=$(readlink -f "$state/current" || true)
if [[ -n "$previous" && ! -d "$previous" ]]; then previous=; fi

stack "$candidate" pull commerce content web
if [[ -n "$previous" ]]; then
  backup "$previous"
fi

if activate "$candidate"; then
  ln -sfn "$candidate" "$state/.next-release"
  mv -Tf "$state/.next-release" "$state/current"
  printf 'Deployed %s\n' "$candidate"
else
  if [[ -n "$previous" ]]; then
    printf 'Deploy failed. Restoring %s\n' "$previous" >&2
    if ! activate "$previous"; then
      printf 'Automatic rollback failed. Inspect service logs and the saved snapshot.\n' >&2
    fi
  else
    stack "$candidate" stop web || true
  fi
  exit 1
fi
