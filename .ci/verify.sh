#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mkdir -p shots
APK=app/build/outputs/apk/release/app-release.apk
ls -l "$APK"

adb wait-for-device
adb shell input keyevent 82 || true
adb install -r "$APK"

echo "== open with network (software GL is slow, give the scene time)"
adb shell am start -W -n com.mohmed.tuktukzabola/.MainActivity || true
sleep 45
adb exec-out screencap -p > shots/1-online-45s.png
sleep 45
adb exec-out screencap -p > shots/2-online-90s.png
adb logcat -d -s TUKTUK:V | tail -60 > shots/logcat-online.txt || true

echo "== open with the network off"
adb shell svc wifi disable || true
adb shell svc data disable || true
adb shell am force-stop com.mohmed.tuktukzabola || true
sleep 3
adb shell am start -W -n com.mohmed.tuktukzabola/.MainActivity || true
sleep 90
adb exec-out screencap -p > shots/3-offline.png
adb logcat -d -s TUKTUK:V | tail -40 > shots/logcat-offline.txt || true
adb shell svc wifi enable || true
adb shell svc data enable || true

ls -l shots
git config user.name instinct
git config user.email instinct@users.noreply.github.com
git add -f shots build-info.txt
git commit -m "screenshots run ${GITHUB_RUN_NUMBER:-local}" || true
git pull --rebase || true
git push || true
