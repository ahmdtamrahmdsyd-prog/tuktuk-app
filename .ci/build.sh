#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

BASE="https://ahmdtamrahmdsyd-prog.github.io/tuktuk"
WWW="app/src/main/assets/www"
mkdir -p "$WWW"

echo "== the game page"
curl -fsSL --retry 3 --retry-delay 2 -o "$WWW/index.html" "$BASE/index.html"
printf '  %9d  %s\n' "$(stat -c%s "$WWW/index.html")" index.html

echo "== every file the page references (plus the Draco decoder trio)"
python3 - "$WWW" <<'PY' > /tmp/assets.txt
import os,re,sys
www=sys.argv[1]
html=open(os.path.join(www,'index.html'),encoding='utf-8').read()
refs=set(re.findall(r"['\"]([A-Za-z0-9_.\-]+\.(?:glb|gltf|js|wasm|png|jpg|jpeg|webp|json|css|mp3|ogg|bin))['\"]",html))
refs |= {"1-draco_wasm_wrapper.js","2-draco_decoder.wasm","3-draco_decoder.js"}
refs.discard("index.html")
for r in sorted(refs):
    print(r)
PY
cat /tmp/assets.txt
for f in $(cat /tmp/assets.txt); do
  curl -fsSL --retry 3 --retry-delay 2 -o "$WWW/$f" "$BASE/$f"
  sz=$(stat -c%s "$WWW/$f")
  if [ "$sz" -lt 500 ]; then echo "ASSET TOO SMALL: $f ($sz)"; exit 1; fi
  printf '  %9d  %s\n' "$sz" "$f"
done

echo "== nothing the page asks for may be missing"
python3 - "$WWW" <<'PY'
import os,re,sys
www=sys.argv[1]
html=open(os.path.join(www,'index.html'),encoding='utf-8').read()
refs=sorted(set(re.findall(r"['\"]([A-Za-z0-9_.\-]+\.(?:glb|gltf|js|wasm|png|json))['\"]",html)))
missing=[r for r in refs if not os.path.exists(os.path.join(www,r))]
print('refs:',refs)
if missing:
    print('MISSING:',missing); sys.exit(1)
print('all %d referenced files are bundled' % len(refs))
PY

VC="${GITHUB_RUN_NUMBER:-1}"
sed -i "s/versionCode 1$/versionCode $VC/" app/build.gradle
grep -n 'versionCode' app/build.gradle

echo "== signing key"
if [ -f keystore.b64 ]; then
  base64 -d keystore.b64 > app/keystore.jks
  echo "reused keystore.b64"
else
  keytool -genkeypair -keystore app/keystore.jks -alias tuktuk -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass tuktuk2026 -keypass tuktuk2026 -dname "CN=TukTuk Zabola,O=Mohmed,C=EG" >/dev/null 2>&1
  base64 -w0 app/keystore.jks > keystore.b64
  echo "created keystore.b64"
fi
ls -l app/keystore.jks

echo "== android sdk"
SDKMANAGER="$(command -v sdkmanager || echo "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager")"
yes | "$SDKMANAGER" --licenses >/dev/null 2>&1 || true
"$SDKMANAGER" "platform-tools" "platforms;android-34" "build-tools;34.0.0" >/dev/null

echo "== gradle build"
set +e
gradle :app:assembleRelease --no-daemon --console=plain > /tmp/gradle.log 2>&1
rc=$?
set -e
echo "gradle exit: $rc"
grep -nE "^e: |error:|What went wrong|FAILURE:|Caused by:|Execution failed|A problem occurred|FAILED$" /tmp/gradle.log | head -60 || true
echo "---- last 50 lines ----"
tail -50 /tmp/gradle.log || true

if [ "$rc" -ne 0 ]; then
  cp /tmp/gradle.log build-error.txt
  git config user.name instinct
  git config user.email instinct@users.noreply.github.com
  git add -f build-error.txt
  git commit -m "build error log" || true
  git push || true
  exit "$rc"
fi

cp app/build/outputs/apk/release/app-release.apk tuktuk-zabola.apk
{
  echo "run: ${GITHUB_RUN_NUMBER:-local}"
  echo "apk bytes: $(stat -c%s tuktuk-zabola.apk)"
  echo "apk sha256: $(sha256sum tuktuk-zabola.apk | cut -d' ' -f1)"
  echo "bundled assets bytes: $(du -sb "$WWW" | cut -f1)"
  echo "--- asset sizes ---"
  du -b "$WWW"/* | sort -k2
} > build-info.txt
cat build-info.txt

if ! git ls-files --error-unmatch keystore.b64 >/dev/null 2>&1; then
  git config user.name instinct
  git config user.email instinct@users.noreply.github.com
  git add -f keystore.b64
  git commit -m "signing key" || true
  git push || true
fi
