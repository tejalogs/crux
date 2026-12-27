#!/usr/bin/env bash
# Installs the signed release APK on a running emulator and checks the app survives launch.
# Why: an R8-only crash once reached releases/latest because nothing ever started the real APK.
# The launch stops at onboarding and never opens a site, so no request goes to the five sites.
# Usage: smoke_launch.sh <apk>
set -euo pipefail

APK="${1:?apk path}"
PACKAGE="org.crux.social"
ACTIVITY="org.crux.MainActivity"
SETTLE_SECONDS=15

fail() { echo "ERROR: $*" >&2; exit 1; }

adb install -r "$APK"
adb logcat -b crash -c
adb shell am start -W -n "$PACKAGE/$ACTIVITY"
sleep "$SETTLE_SECONDS"

if [[ -z "$(adb shell pidof "$PACKAGE" | tr -d '\r')" ]]; then
  adb logcat -b crash -d || true
  fail "$PACKAGE is not running after launch"
fi

CRASH_LOG=$(adb logcat -b crash -d || true)
# Only a crash in Crux counts: AndroidRuntime writes "Process: <package>" right after FATAL EXCEPTION.
if echo "$CRASH_LOG" | grep -q "Process: $PACKAGE"; then
  echo "$CRASH_LOG" >&2
  fail "fatal exception during launch"
fi
if adb logcat -d | grep -q "ANR in org.crux"; then
  fail "ANR during launch"
fi
echo "OK: $PACKAGE launched and stayed alive for ${SETTLE_SECONDS}s"
