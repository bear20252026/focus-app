#!/usr/bin/env bash
# R30 release APK 冷启冒烟：R8/签名后的 release 包在模拟器上冷启，断言前台包与无崩溃。
set -euo pipefail
APK="${RELEASE_APK_PATH:-}"
if [ -z "$APK" ]; then
  APK="$(find app/build/outputs/apk/release -name '*.apk' | head -1 || true)"
fi
echo "smoke install $APK"
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "::error::未找到 release APK（路径 $APK）"
  exit 1
fi
adb install -r "$APK"
adb logcat -c || true
adb shell am start -W -n com.focus.app/.MainActivity | tee /tmp/release-start.txt
grep -q "Status: ok" /tmp/release-start.txt
sleep 8
adb shell pidof com.focus.app
mkdir -p ci-artifacts
adb exec-out screencap -p > ci-artifacts/first-frame-api34.png
adb logcat -d -b crash > ci-artifacts/crash-api34.txt
adb logcat -d '*:E' > ci-artifacts/errors-api34.txt
API_LEVEL=34 python3 tools/ci_crash_check.py
