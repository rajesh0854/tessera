#!/usr/bin/env bash
# Runs on a started virtual phone: the tests, then a look at the test app's own screen.
set -uo pipefail
echo "Known file, as the phone sees it:"
adb shell "command -v curl; curl -sS -o /dev/null -w '%{http_code} %{size_download} bytes\n' http://10.0.2.2:8099/50mb.bin" || true
cat /tmp/www.log || true
./gradlew :fixture:installDebug :probe:connectedDebugAndroidTest; tests=$?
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
