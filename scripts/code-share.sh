#!/usr/bin/env bash
# Counts Kotlin lines (non-blank, comments included) per module and source set, and the share
# that lives in common source sets (SPEC 11). Prints a Markdown table for the README.
# Usage: scripts/code-share.sh [--with-tests]
set -euo pipefail
cd "$(dirname "$0")/.."

with_tests=false
[[ "${1:-}" == "--with-tests" ]] && with_tests=true

count() { find "$1" -name '*.kt' -print0 2>/dev/null | xargs -0 cat 2>/dev/null | grep -cv '^[[:space:]]*$' || true; }

rows=()
common=0
total=0
server=0
for dir in core/src/* app/shared/src/* app/androidApp/src/* app/desktopApp/src/* server/src/*; do
  [[ -d "$dir" ]] || continue
  set_name=$(basename "$dir")
  module=$(dirname "$(dirname "$dir")")
  if [[ "$set_name" == *Test* || "$set_name" == "test" ]] && ! $with_tests; then continue; fi
  lines=$(count "$dir")
  [[ "$lines" -gt 0 ]] || continue
  total=$((total + lines))
  [[ "$module" == server ]] && server=$((server + lines))
  [[ "$set_name" == common* ]] && common=$((common + lines))
  rows+=("| \`$module\` | $set_name | $lines |")
done

echo "| Module | Source set | Kotlin lines |"
echo "|---|---|---:|"
printf '%s\n' "${rows[@]}"
apps=$((total - server))
# The server is a JVM-only module, so the share is reported with and without it.
echo "| **Apps** (\`core\`, \`app\`) | **common** | **$common of $apps ($((100 * common / apps))%)** |"
echo "| **Everything** (with \`server\`) | **common** | **$common of $total ($((100 * common / total))%)** |"
