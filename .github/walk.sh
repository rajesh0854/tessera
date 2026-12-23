#!/usr/bin/env bash
# Runs on a started virtual phone: installs the finished app and a test app, then walks through it.
set -uo pipefail
adb install -r fixture/build/outputs/apk/debug/fixture-debug.apk && adb install -r app/build/outputs/apk/release/app-release.apk || exit 1
adb shell settings put global window_animation_scale 1
timeout 1500 python3 .github/walk.py
