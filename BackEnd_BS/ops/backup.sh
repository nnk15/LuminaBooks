#!/usr/bin/env bash
set -euo pipefail
state=$(cd "${1:?Provide the environment directory}" && pwd -P)
project=${2:?Provide the Compose project name}
exec 9>"$state/deployment.lock"
flock -x 9
release=$(readlink -f "$state/current")
source "$release/ops/stack.sh"
backup "$release"
