#!/usr/bin/env bash
# Checks that need no Android: addresses, event streams, show dates, and that the page scripts parse.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d "${TMPDIR:-/tmp}/lawn-seat-XXXXXX")"
trap 'rm -rf "$out"' EXIT
src="$here/src/io/github/pete_builds/lawnseat"
javac -Xlint:all -Werror -d "$out" "$src/Address.java" "$src/Events.java" "$src/ShowDay.java" "$here/test/RulesTest.java"
java -cp "$out" io.github.pete_builds.lawnseat.RulesTest
for f in "$here"/assets/*.js; do node --check "$f"; done
echo "scripts ok"
