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
adb shell settings put secure immersive_mode_confirmations confirmed || true
adb shell wm dismiss-keyguard || true
# small display: software WebGL has to rasterise every pixel, this is the
# difference between the scene loading and the system killing the app
adb shell wm size 480x800 || true
adb shell wm density 160 || true
adb install -r "$APK"

probe () {
  {
    echo "===== $1"
    echo "-- date: $(date -u)"
    echo "-- pid: $(adb shell pidof $PKG || echo NONE)"
    echo "-- rotation: $(adb shell dumpsys input | grep -m1 SurfaceOrientation || true)"
    echo "-- resumed activity:"
    adb shell dumpsys activity activities | grep -iE "topResumedActivity|mResumedActivity" | head -3 || true
    echo "-- kill events:"
    adb logcat -b events -d | grep -iE "am_kill|am_proc_died|am_anr|lowmemorykiller" | tail -15 || true
    echo "-- crash buffer:"
    adb logcat -b crash -d | tail -40 || true
    echo "-- tuktuk log:"
    adb logcat -d -s TUKTUK:V | tail -20 || true
  } > "shots/$1.txt" 2>&1
  grep -E "^-- pid:|topResumedActivity|ready" "shots/$1.txt" | tail -3 || true
}

wait_ready () {   # poll for the page to report ready, max 260s
  for i in $(seq 1 52); do
    if adb logcat -d -s TUKTUK:V | grep -qE 'ready.{0,3}:true'; then
      echo "page ready after ~$((i*5))s"
      return 0
    fi
    if ! adb shell pidof $PKG >/dev/null 2>&1; then
      echo "process gone after ~$((i*5))s"
      return 1
    fi
    sleep 5
  done
  echo "page not ready after 260s"
  return 1
}

echo "== open with network"
adb logcat -c || true
T0=$(date +%s)
adb shell am start -W -n $PKG/.MainActivity || true
wait_ready || true
T1=$(date +%s)
echo "launch to ready: $((T1-T0)) s" | tee shots/timing-online.txt
sleep 12
probe probe-online
adb exec-out screencap -p > shots/1-online.png
sleep 25
adb exec-out screencap -p > shots/2-online-later.png
# touch the middle of the screen once, in case the scene waits for a first tap
adb shell input tap 400 240 || true
sleep 6
adb exec-out screencap -p > shots/3-driving.png

echo "== open with the network off"
adb shell svc wifi disable || true
adb shell svc data disable || true
adb shell am force-stop $PKG || true
adb logcat -c || true
sleep 3
T0=$(date +%s)
adb shell am start -W -n $PKG/.MainActivity || true
wait_ready || true
T1=$(date +%s)
echo "launch to ready (offline): $((T1-T0)) s" | tee shots/timing-offline.txt
sleep 12
probe probe-offline
adb exec-out screencap -p > shots/4-offline.png
adb shell svc wifi enable || true
adb shell svc data enable || true

ls -l shots
git config user.name instinct
git config user.email instinct@users.noreply.github.com
git add -f shots build-info.txt
git commit -m "screenshots run ${GITHUB_RUN_NUMBER:-local}" || true
git pull --rebase || true
git push || true
