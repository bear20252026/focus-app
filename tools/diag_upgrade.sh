#!/usr/bin/env bash
# 升级路径诊断：先装旧 APK 真实启动并完成/跳过引导，再 -r 覆盖安装新 APK，保留 data 后按桌面 alias 启动
set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OLD_APK="${OLD_APK:?}"; NEW_APK="${NEW_APK:?}"; OUT="${OUT:-diag-upgrade}"
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"; SERIAL="$ANDROID_SERIAL"
ADB="adb -s $SERIAL"
OLD_APK="$(realpath "$OLD_APK")"; NEW_APK="$(realpath "$NEW_APK")"
mkdir -p "$OUT"; cd "$OUT" || exit 1
OUT_ABS="$(pwd)"
$ADB wait-for-device
for _ in $(seq 1 60); do
  [ "$($ADB shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
sleep 20
$ADB shell settings put global window_animation_scale 0 || true
$ADB shell settings put global transition_animation_scale 0 || true
$ADB shell settings put global animator_duration_scale 0 || true
$ADB uninstall com.focus.app >/dev/null 2>&1 || true
$ADB install "$OLD_APK" 2>&1 | tee install_old.txt
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > old_launch.txt 2>&1 || true
sleep 8
$ADB shell pm grant com.focus.app android.permission.POST_NOTIFICATIONS 2>/dev/null || true
sleep 2
# 尝试点 Skip/跳过 完成旧版引导（若存在）
$ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
$ADB pull /sdcard/ui.xml ui_old.xml >/dev/null 2>&1 || true
if [ -f ui_old.xml ]; then
  COORD="$(python3 - <<'PY'
import re
s=open('ui_old.xml',encoding='utf-8',errors='ignore').read()
for t in ('Skip','跳过'):
 m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%t,s)
 if m:
  x=(int(m.group(1))+int(m.group(3)))//2; y=(int(m.group(2))+int(m.group(4)))//2
  print(x,y); break
PY
)"
  [ -n "$COORD" ] && $ADB shell input tap $COORD
fi
sleep 3
$ADB shell pidof com.focus.app > old_pid.txt 2>&1 || true
$ADB shell am force-stop com.focus.app
sleep 1
$ADB shell run-as com.focus.app find files shared_prefs databases -maxdepth 3 -type f > old_data_files.txt 2>&1 || true
$ADB install -r "$NEW_APK" 2>&1 | tee install_new_over_old.txt
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > new_launch.txt 2>&1 || true
sleep 10
$ADB shell pidof com.focus.app > new_pid.txt 2>&1 || true
$ADB shell dumpsys activity activities > act_new.txt 2>&1 || true
for _ in 1 2 3; do
  $ADB wait-for-device
  $ADB logcat -d -v threadtime > logcat_new.txt 2>&1 || true
  $ADB logcat -b crash -d -v threadtime > crash_new.txt 2>&1 || true
  grep -q "waiting for device" logcat_new.txt crash_new.txt || break
  sleep 3
done
$ADB exec-out screencap -p > screen_new.png 2>/dev/null || true
echo "old_pid=$(cat old_pid.txt) new_pid=$(cat new_pid.txt)"
grep -E "FATAL EXCEPTION|Process: com.focus.app|Caused by:" logcat_new.txt crash_new.txt | head -40 || true
if grep -q "FATAL EXCEPTION" logcat_new.txt crash_new.txt 2>/dev/null; then echo FATAL_FOUND=1 | tee summary.txt; else echo FATAL_FOUND=0 | tee summary.txt; fi
python3 "$SCRIPT_DIR/diag_gate.py" upgrade "$OUT_ABS"
