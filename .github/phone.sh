#!/usr/bin/env bash
# Runs on a started virtual phone: the tests, then a few pictures of the test app.
set -euo pipefail
./gradlew :fixture:installDebug :probe:connectedDebugAndroidTest
./gradlew :probe:installDebug
adb shell appops set tessera.probe GET_USAGE_STATS allow
mkdir -p shots
adb shell am start -W -n tessera.probe/.ProbeActivity --ez run true
sleep 15
for i in 1 2 3 4; do
  adb exec-out screencap -p > "shots/$i.png"
  adb shell input swipe 300 1200 300 300 300
  sleep 2
done
