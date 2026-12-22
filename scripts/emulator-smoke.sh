#!/usr/bin/env bash
# Emulator smoke test for Fox FM, run inside reactivecircus/android-emulator-runner.
# Usage: bash scripts/emulator-smoke.sh <api-level>
set -uo pipefail

API="${1:-0}"
OUT="artifacts/api-${API}"
mkdir -p "$OUT"
PKG="cc.vulpfm.app"
ACT="${PKG}/.MainActivity"

adb wait-for-device
adb shell getprop ro.build.version.sdk > "$OUT/sdk.txt" 2>&1 || true
echo "device sdk: $(tr -d '\r' < "$OUT/sdk.txt")"

APK="$(ls dist/*.apk 2>/dev/null | head -n1)"
if [ -z "$APK" ]; then
  echo "FAIL no apk in dist/" | tee "$OUT/result.txt"
  exit 1
fi
echo "apk: $APK"

adb logcat -c >/dev/null 2>&1 || true

adb install -r "$APK" > "$OUT/install.txt" 2>&1
cat "$OUT/install.txt"
if ! grep -q "Success" "$OUT/install.txt"; then
  echo "RESULT=FAIL api=$API install" | tee "$OUT/result.txt"
  exit 1
fi

adb shell am start -W -n "$ACT" > "$OUT/launch.txt" 2>&1
cat "$OUT/launch.txt"
sleep 20

PID="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r\n' || true)"
echo "pid after launch: ${PID:-none}"
adb logcat -d -v threadtime > "$OUT/logcat.txt" 2>&1 || true
adb exec-out screencap -p > "$OUT/screenshot.png" 2>/dev/null || true
adb shell uiautomator dump /sdcard/window_dump.xml > "$OUT/uiautomator.txt" 2>&1 || true
adb pull /sdcard/window_dump.xml "$OUT/ui.xml" > /dev/null 2>&1 || true
adb shell dumpsys window windows 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" > "$OUT/focus.txt" || true

grep -nE "FATAL EXCEPTION|AndroidRuntime" "$OUT/logcat.txt" > "$OUT/crash-lines.txt" 2>/dev/null || true

FAIL=0
if grep -q "FATAL EXCEPTION" "$OUT/crash-lines.txt"; then
  echo "== FATAL EXCEPTION in logcat =="
  head -n 60 "$OUT/crash-lines.txt"
  FAIL=1
fi
if [ -z "$PID" ]; then
  echo "process $PKG is not running after launch"
  FAIL=1
fi

# simple navigation check: open Settings tab when found in the UI hierarchy
if [ "$FAIL" = "0" ] && [ -s "$OUT/ui.xml" ]; then
  TARGET="$(python3 scripts/find_tab.py "$OUT/ui.xml" "الإعدادات" "Settings" || true)"
  if [ -n "$TARGET" ]; then
    X="${TARGET%% *}"
    Y="${TARGET##* }"
    echo "tapping settings tab at $X,$Y"
    adb shell input tap "$X" "$Y" >/dev/null 2>&1 || true
    sleep 3
    adb exec-out screencap -p > "$OUT/screenshot-settings.png" 2>/dev/null || true
    adb shell uiautomator dump /sdcard/window_dump2.xml >/dev/null 2>&1 || true
    adb pull /sdcard/window_dump2.xml "$OUT/ui-settings.xml" >/dev/null 2>&1 || true
    adb logcat -d -v threadtime > "$OUT/logcat-after-nav.txt" 2>&1 || true
    PID2="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r\n' || true)"
    if [ -z "$PID2" ]; then
      echo "process died after tapping settings"
      FAIL=1
    fi
    if grep -q "FATAL EXCEPTION" "$OUT/logcat-after-nav.txt"; then
      echo "FATAL EXCEPTION after navigation"
      grep -nE "FATAL EXCEPTION|AndroidRuntime" "$OUT/logcat-after-nav.txt" | head -n 60
      FAIL=1
    fi
  else
    echo "settings tab not found in UI dump (skipping tap)"
  fi
fi

if [ "$FAIL" = "0" ]; then
  echo "RESULT=PASS api=$API pid=$PID" | tee "$OUT/result.txt"
else
  echo "RESULT=FAIL api=$API pid=${PID:-none}" | tee "$OUT/result.txt"
fi

adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
exit "$FAIL"
