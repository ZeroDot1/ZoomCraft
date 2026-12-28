#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
detector="$PWD/tools/release-version.sh"
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
cd "$dir"
git init -q
echo 1.0.0.9 > VERSION
git add VERSION
git -c user.email=test@example.invalid -c user.name=Fixture commit --quiet -m fixture
test -z "$("$detector" HEAD)"
echo 1.0.0.10 > VERSION
test "$("$detector" HEAD)" = 'publish=true'
for bad in 1.0.0.8 1.2.3 1.2.3.100; do
    echo "$bad" > VERSION
    if "$detector" HEAD >/dev/null 2>&1; then exit 1; fi
done
echo "Release version checks passed"
