#!/usr/bin/env bash
# 真机路径启动诊断：不清权限、不预授权、不指定 .MainActivity；走桌面 LAUNCHER alias（monkey）
set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APK="${APK:-app-debug.apk}"
OUT="${OUT:-diag}"
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
SERIAL="$ANDROID_SERIAL"
ADB="adb -s $SERIAL"
APK="$(realpath "$APK")"
mkdir -p "$OUT"; cd "$OUT" || exit 1
OUT_ABS="$(pwd)"
echo "=== diag api=$(adb -s $SERIAL shell getprop ro.build.version.sdk | tr -d '\r') model=$(adb -s $SERIAL shell getprop ro.product.model | tr -d '\r') ==="
$ADB wait-for-device
for _ in $(seq 1 60); do
  [ "$($ADB shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
sleep 20
$ADB shell settings put global window_animation_scale 0 || true
$ADB shell settings put global transition_animation_scale 0 || true
$ADB shell settings put global animator_duration_scale 0 || true
$ADB install -r "$APK" 2>&1 | tee install.txt
$ADB shell pm clear com.focus.app >/dev/null 2>&1 || true
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER com.focus.app > resolve.txt 2>&1 || true
cat resolve.txt
# 1) 用户点击桌面图标（monkey 走 LAUNCHER alias，不预授权，不禁用系统弹窗）
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > launch1.txt 2>&1 || true
sleep 10
$ADB shell pidof com.focus.app > pid1.txt 2>&1 || true
$ADB shell dumpsys activity activities > act1.txt 2>&1 || true
$ADB shell dumpsys window windows > win1.txt 2>&1 || true
$ADB logcat -d -v threadtime > logcat1.txt 2>&1 || true
$ADB logcat -b crash -d -v threadtime > crash1.txt 2>&1 || true
$ADB exec-out screencap -p > screen1.png 2>/dev/null || true
echo "phase1 pid=$(cat pid1.txt)"
grep -E "FATAL EXCEPTION|AndroidRuntime|Process: com.focus.app" logcat1.txt | head -20 || true
cat crash1.txt | head -80 || true
# 1b) 真实点击系统权限弹窗 Allow（不是 pm grant 绕过）
$ADB shell uiautomator dump /sdcard/ui_allow.xml >/dev/null 2>&1 || true
$ADB pull /sdcard/ui_allow.xml ui_allow.xml >/dev/null 2>&1 || true
if [ -f ui_allow.xml ]; then
  AC="$(python3 - <<'PYY'
import re
s=open('ui_allow.xml',encoding='utf-8',errors='ignore').read()
for t in ('Allow','允许'):
 m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%t,s)
 if m:
  print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2); break
PYY
)"
  echo "allow_coord=$AC"
  [ -n "$AC" ] && $ADB shell input tap $AC
fi
sleep 6
$ADB shell pidof com.focus.app > pid1_after_allow.txt 2>&1 || true
$ADB shell dumpsys activity activities > act1_after_allow.txt 2>&1 || true
$ADB logcat -d -v threadtime > logcat1_after_allow.txt 2>&1 || true
$ADB logcat -b crash -d -v threadtime > crash1_after_allow.txt 2>&1 || true
$ADB exec-out screencap -p > screen1_after_allow.png 2>/dev/null || true
echo "phase1_after_allow pid=$(cat pid1_after_allow.txt)"
grep -E "FATAL EXCEPTION|AndroidRuntime|Process: com.focus.app" logcat1_after_allow.txt | head -30 || true
cat crash1_after_allow.txt | head -80 || true
# 2) 后置授权（模拟用户在系统权限弹窗点允许）后冷启进入引导页
$ADB shell pm grant com.focus.app android.permission.POST_NOTIFICATIONS 2>/dev/null || true
$ADB shell am force-stop com.focus.app
sleep 2
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > launch2.txt 2>&1 || true
sleep 10
$ADB shell pidof com.focus.app > pid2.txt 2>&1 || true
$ADB shell dumpsys activity activities > act2.txt 2>&1 || true
$ADB logcat -d -v threadtime > logcat2.txt 2>&1 || true
$ADB logcat -b crash -d -v threadtime > crash2.txt 2>&1 || true
$ADB exec-out screencap -p > screen2.png 2>/dev/null || true
echo "phase2 pid=$(cat pid2.txt)"
grep -E "FATAL EXCEPTION|AndroidRuntime|Process: com.focus.app" logcat2.txt | head -30 || true
cat crash2.txt | head -80 || true
# 3) 直接 monkey -p（无 category）也走默认 launcher
$ADB shell am force-stop com.focus.app; sleep 2
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell monkey -p com.focus.app 1 > launch3.txt 2>&1 || true
sleep 8
$ADB shell pidof com.focus.app > pid3.txt 2>&1 || true
$ADB logcat -d -v threadtime > logcat3.txt 2>&1 || true
$ADB logcat -b crash -d -v threadtime > crash3.txt 2>&1 || true
$ADB exec-out screencap -p > screen3.png 2>/dev/null || true
echo "phase3 pid=$(cat pid3.txt)"
grep -E "FATAL EXCEPTION|AndroidRuntime|Process: com.focus.app" logcat3.txt | head -30 || true
cat crash3.txt | head -80 || true
# 汇总 FATAL
if grep -q "FATAL EXCEPTION" logcat1.txt logcat1_after_allow.txt logcat2.txt logcat3.txt crash1.txt crash1_after_allow.txt crash2.txt crash3.txt 2>/dev/null; then
  echo "FATAL_FOUND=1" | tee summary.txt
else
  echo "FATAL_FOUND=0" | tee summary.txt
fi
python3 "$SCRIPT_DIR/diag_gate.py" startup "$OUT_ABS"
