#!/usr/bin/env bash
set -u
APK="${APK:?}"; OUT="${OUT:-diag-scenarios}"; SERIAL="${ANDROID_SERIAL:-emulator-5554}"
ADB="adb -s $SERIAL"; mkdir -p "$OUT"; cd "$OUT" || exit 1; APK="$(cd .. && realpath "$APK")"
$ADB shell settings put global window_animation_scale 0 || true
$ADB shell settings put global transition_animation_scale 0 || true
$ADB shell settings put global animator_duration_scale 0 || true
$ADB uninstall com.focus.app >/dev/null 2>&1 || true
$ADB install "$APK" > install.txt 2>&1 || true
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > launch.txt 2>&1 || true
sleep 9
tap_text() {
  $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  $ADB pull /sdcard/ui.xml ui_$1.xml >/dev/null 2>&1 || true
  [ -f ui_$1.xml ] || return 0
  C="$(python3 - "$1" <<'PY'
import re,sys
s=open('ui_'+sys.argv[1]+'.xml',encoding='utf-8',errors='ignore').read()
for t in ('Allow','Allow','Next','Finish','Done','Skip'):
 m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(t),s)
 if m:
  print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2); break
PY
)"
  echo "tap_$1=$C" >> taps.txt; [ -n "$C" ] && $ADB shell input tap $C
}
dump_state() {
  $ADB shell pidof com.focus.app > pid_$1.txt 2>&1 || true
  $ADB shell dumpsys activity activities > act_$1.txt 2>&1 || true
  $ADB logcat -d -v threadtime > logcat_$1.txt 2>&1 || true
  $ADB logcat -b crash -d -v threadtime > crash_$1.txt 2>&1 || true
  $ADB exec-out screencap -p > screen_$1.png 2>/dev/null || true
  echo "state=$1 pid=$(cat pid_$1.txt)" | tee -a states.txt
}
# 1 allow
tap_text allow; sleep 4; dump_state allow
# 2 click purple color (middle swatch)
$ADB shell input tap 160 464; sleep 2; dump_state color1
# click color several times rapid
for i in 1 2 3 4 5; do $ADB shell input tap 62 464; $ADB shell input tap 258 464; $ADB shell input tap 160 464; done; sleep 2; dump_state color_rapid
# 3 next -> icon step
tap_text next; sleep 3; dump_state icon_step
# tap icon card center
$ADB shell input tap 160 340; sleep 3; dump_state icon_tap1
$ADB shell input tap 160 340; sleep 3; dump_state icon_tap2
# next -> done
tap_text next; sleep 3; dump_state done
# finish if present
tap_text finish; sleep 4; dump_state after_finish
# 4 corrupt datastore then cold launch
$ADB shell am force-stop com.focus.app; sleep 1
$ADB shell run-as com.focus.app sh -c 'echo corrupt-garbage > files/datastore/focus_settings.preferences_pb' 2>&1 | tee corrupt_write.txt || true
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > launch_corrupt.txt 2>&1 || true
sleep 8; dump_state corrupt
echo "FATAL_COLOR=$(grep -l 'FATAL EXCEPTION' logcat_*.txt crash_*.txt 2>/dev/null | tr '\n' ' ')" | tee summary.txt
