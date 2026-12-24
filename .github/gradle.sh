#!/usr/bin/env bash
# Runs Gradle, and tries again only when the library server said that it is too busy (429). Any other failure stands.
set -uo pipefail
out=$(mktemp)
for wait in 20 45 90 0; do
  ./gradlew "$@" 2>&1 | tee "$out"; code=${PIPESTATUS[0]}
  if [ "$code" = 0 ] || ! grep -q "status code 429" "$out"; then exit "$code"; fi
  echo "The library server is busy. Trying again in $wait seconds."; sleep "$wait"
done
exit "$code"
