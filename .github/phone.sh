#!/usr/bin/env bash
# Runs on a started virtual phone: the tests, then a look at the test app's own screen.
set -uo pipefail
# The library server turns some requests away when it is busy. Asking again a little later works.
for wait in 20 40 60; do ./gradlew -q :probe:assembleDebugAndroidTest :probe:assembleDebug :fixture:assembleDebug && break; sleep $wait; done
./gradlew :fixture:installDebug :probe:connectedDebugAndroidTest; tests=$?
adb logcat -d -s probe:I fixture:I | grep -E "counted=|downloaded=|failed=" || true
set -e
./gradlew -q :probe:installDebug
adb shell appops set tessera.probe GET_USAGE_STATS allow
mkdir -p shots
adb shell am start -W -n tessera.probe/.ProbeActivity --ez run true
sleep 15
for i in 1 2 3; do
  adb exec-out screencap -p > "shots/$i.png"
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null
  adb pull -q /sdcard/ui.xml "shots/$i.xml" > /dev/null
  echo "Screen $i"; [ "$i" = 1 ] && python3 .github/screen.py "shots/$i.xml"
  adb shell input swipe 300 1200 300 300 300; sleep 2
done
exit $tests
