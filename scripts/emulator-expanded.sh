#!/usr/bin/env bash
# Expanded emulator smoke test for Fox FM: install, launch, dismiss permission, tap clickable widgets/tabs, crash check.
# Usage: bash scripts/emulator-expanded.sh <api-level>
set -uo pipefail

API="${1:-0}"
OUT="artifacts/expanded-$API"
mkdir -p "$OUT"
PKG="cc.vulpfm.app"
ACT="${PKG}/.MainActivity"

adb wait-for-device
adb shell getprop ro.build.version.sdk > "$OUT/sdk.txt" 2>&1 || true
echo "device sdk: $(tr -d '\r' < "$OUT/sdk.txt")"

APK="$(ls dist/*.apk 2>/dev/null | head -n1)"
if [ -z "$APK" ]; then
  echo "RESULT=FAIL api=$API no-apk" | tee "$OUT/result.txt"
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
sleep 10

FAIL=0

check_state() {
  local tag="$1"
  adb logcat -d -v threadtime > "$OUT/logcat-$tag.txt" 2>&1 || true
  if grep -q "FATAL EXCEPTION" "$OUT/logcat-$tag.txt"; then
    grep -nE "FATAL EXCEPTION|AndroidRuntime|Process: $PKG" "$OUT/logcat-$tag.txt" | head -n 80 > "$OUT/crash-$tag.txt" 2>&1 || true
    echo "== FATAL EXCEPTION at $tag =="
    head -n 60 "$OUT/crash-$tag.txt"
    FAIL=1
  fi
  local pid
  pid="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r\n')"
  if [ -z "$pid" ]; then
    echo "process $PKG not running at $tag"
    FAIL=1
  fi
}

dump_ui() {
  adb shell uiautomator dump /sdcard/exp_ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/exp_ui.xml "$OUT/ui-$1.xml" >/dev/null 2>&1 || true
}

# Dismiss notification/permission dialogs by tapping Allow
for i in 1 2 3; do
  dump_ui "perm$i"
  if [ -s "$OUT/ui-perm$i.xml" ]; then
    X="$(python3 scripts/find_tab.py "$OUT/ui-perm$i.xml" "Allow" "ALLOW" "While using the app" "السماح" | head -n1 || true)"
    if [ -n "$X" ]; then
      echo "tapping Allow at $X"
      adb shell input tap $X >/dev/null 2>&1 || true
      sleep 2
    else
      break
    fi
  else
    break
  fi
done
sleep 3
check_state "after-launch"
adb exec-out screencap -p > "$OUT/screenshot-main.png" 2>/dev/null || true
dump_ui "main"
adb shell dumpsys window windows 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" > "$OUT/focus-main.txt" || true

# Extract clickable widget centers from UI dump
python3 - "$OUT/ui-main.xml" > "$OUT/clickables.txt" 2>/dev/null <<'PY'
import re, sys
path = sys.argv[1]
try:
    xml = open(path, encoding='utf-8', errors='ignore').read()
except OSError:
    sys.exit(0)
seen = []
for m in re.finditer(r'<node[^>]*>', xml):
    node = m.group(0)
    if 'clickable="true"' not in node:
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
    if not b:
        continue
    x1,y1,x2,y2 = map(int, b.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    cx, cy = (x1+x2)//2, (y1+y2)//2
    if (x2-x1) < 40 or (y2-y1) < 40:
        continue
    t = re.search(r'text="([^"]*)"', node)
    d = re.search(r'content-desc="([^"]*)"', node)
    label = (t.group(1) if t else '') or (d.group(1) if d else '')
    label = label.replace(' ', '_')[:40]
    if any(abs(cx-px) < 30 and abs(cy-py) < 30 for px,py in seen):
        continue
    seen.append((cx,cy))
    print(f"{cx} {cy} {label}")
    if len(seen) >= 10:
        break
PY

TAPPED=0
while read -r X Y LABEL; do
  [ -z "${X:-}" ] && continue
  TAPPED=$((TAPPED+1))
  [ "$TAPPED" -gt 8 ] && break
  echo "tap $TAPPED: $X $Y $LABEL"
  adb logcat -c >/dev/null 2>&1 || true
  adb shell input tap "$X" "$Y" >/dev/null 2>&1 || true
  sleep 2
  adb logcat -d -v threadtime > "$OUT/logcat-tap$TAPPED.txt" 2>&1 || true
  if grep -q "FATAL EXCEPTION" "$OUT/logcat-tap$TAPPED.txt"; then
    grep -nE "FATAL EXCEPTION|AndroidRuntime|Process: $PKG" "$OUT/logcat-tap$TAPPED.txt" | head -n 60 > "$OUT/crash-tap$TAPPED.txt" 2>&1 || true
    echo "== FATAL EXCEPTION after tap $TAPPED =="
    head -n 60 "$OUT/crash-tap$TAPPED.txt"
    FAIL=1
    break
  fi
  PID="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r\n')"
  if [ -z "$PID" ]; then
    echo "process $PKG died after tap $TAPPED"
    FAIL=1
    break
  fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
  sleep 1
done < "$OUT/clickables.txt"

sleep 2
check_state "end"
adb exec-out screencap -p > "$OUT/screenshot-end.png" 2>/dev/null || true

if [ "$FAIL" = "0" ]; then
  echo "RESULT=PASS api=$API expanded taps=$TAPPED" | tee "$OUT/result.txt"
else
  echo "RESULT=FAIL api=$API expanded taps=$TAPPED" | tee "$OUT/result.txt"
fi

adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
exit "$FAIL"
