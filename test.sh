#!/usr/bin/env bash
# Checks that need no Android: addresses, event streams, picks, show dates, and the page scripts in Chrome.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d "${TMPDIR:-/tmp}/lawn-seat-XXXXXX")"
trap 'rm -rf "$out"' EXIT
src="$here/src/io/github/pete_builds/lawnseat"
javac -Xlint:all -Werror -d "$out" "$src/Address.java" "$src/Events.java" "$src/PicksPage.java" "$src/ShowDay.java" "$here/test/RulesTest.java"
java -cp "$out" io.github.pete_builds.lawnseat.RulesTest
for f in "$here"/assets/*.js; do node --check "$f"; done
echo "scripts ok"
chrome="${CHROME:-$(command -v google-chrome || echo "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")}"
page="$("$chrome" --headless --disable-gpu --user-data-dir="$out/chrome" --virtual-time-budget=3000 --dump-dom "file://$here/test/page.html" 2> /dev/null)"
grep -o '"out">[^<]*' <<< "$page" | cut -c7-
grep -q '>page ok<' <<< "$page"
