#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew :app:compileDebugJavaWithJavac
classes=app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes
dir=$(mktemp -d)
pid=
trap 'if [[ -n "$pid" ]]; then kill "$pid" 2>/dev/null || true; fi; rm -rf "$dir"' EXIT
javac -cp "$classes" -d "$dir" tests/Loopback.java
java -cp "$dir:$classes" org.zerodot1.zoomcraft.Loopback > "$dir/url" &
pid=$!
for i in {1..100}; do [[ -s "$dir/url" ]] && break; sleep .1; done
node tests/browser.mjs "$(cat "$dir/url")"
