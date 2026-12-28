#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
set -euo pipefail
before=${1:?missing previous main revision}
current=$(cat VERSION)
[[ $current =~ ^[0-9]{1,2}(\.[0-9]{1,2}){3}$ ]] || { echo "Invalid VERSION" >&2; exit 1; }
if [[ $before != 0000000000000000000000000000000000000000 ]]; then
    previous=$(git show "$before:VERSION")
    if [[ $current == "$previous" ]]; then exit 0; fi
    python3 - "$previous" "$current" <<'PY'
import sys
if tuple(map(int, sys.argv[1].split('.'))) >= tuple(map(int, sys.argv[2].split('.'))):
    raise SystemExit('VERSION must increase for Android updates')
PY
fi
echo 'publish=true'
