#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mkdir -p shots
PKG=com.mohmed.tuktukzabola
APK=app/build/outputs/apk/release/app-release.apk
ls -l "$APK"

adb wait-for-device
adb shell input keyevent 82 || true
adb install -r "$APK"

probe () {  # $1 = label
  {
    echo "===== $1"
    echo "-- date: $(date -u)"
    echo "-- pid: $(adb shell pidof $PKG || echo NONE)"
    echo "-- resumed activity:"
    adb shell dumpsys activity activities | grep -iE "mResumedActivity|tuktuk" | head -5 || true
    echo "-- crash buffer:"
    adb logcat -b crash -d | tail -80 || true
    echo "-- errors:"
    adb logcat -d '*:E' | grep -iE "tuktuk|chromium|AndroidRuntime|WebView|libc|DEBUG" | tail -80 || true
    echo "-- tuktuk log:"
    adb logcat -d -s TUKTUK:V | tail -60 || true
  } > "shots/$1.txt" 2>&1
  grep -E "pid:|mResumedActivity" "shots/$1.txt" || true
}

echo "== open with network"
adb shell am start -W -n $PKG/.MainActivity || true
sleep 20
probe probe-online-20s
adb exec-out screencap -p > shots/1-online-20s.png
sleep 70
probe probe-online-90s
adb exec-out screencap -p > shots/2-online-90s.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
adb shell cat /sdcard/ui.xml > shots/ui-online.xml 2>/dev/null || true

echo "== open with the network off"
adb shell svc wifi disable || true
adb shell svc data disable || true
adb shell am force-stop $PKG || true
sleep 3
adb shell am start -W -n $PKG/.MainActivity || true
sleep 90
probe probe-offline
adb exec-out screencap -p > shots/3-offline.png
adb shell svc wifi enable || true
adb shell svc data enable || true

ls -l shots
git config user.name instinct
git config user.email instinct@users.noreply.github.com
git add -f shots build-info.txt
git commit -m "screenshots run ${GITHUB_RUN_NUMBER:-local}" || true
git pull --rebase || true
git push || true
