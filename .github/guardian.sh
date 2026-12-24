#!/usr/bin/env bash
# Runs on a started virtual phone: installs the finished app three times, as everyone gets it, as a parent and as the family.
set -uo pipefail
for b in release one two; do adb install -r guardian/build/outputs/apk/$b/guardian-$b.apk || exit 1; done
timeout 2500 python3 .github/guardian.py
