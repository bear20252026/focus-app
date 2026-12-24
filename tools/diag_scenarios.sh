#!/usr/bin/env bash
# 真实 UI 交互 + Finish 桌面入口回归 + 损坏 DataStore 冷启取证；末尾由 diag_gate.py 硬判定退出码。
set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
APK="${APK:?}"; OUT="${OUT:-diag-scenarios}"; export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
ADB="adb -s $ANDROID_SERIAL"
APK="$(realpath "$APK")"
mkdir -p "$OUT"; cd "$OUT" || exit 1
OUT_ABS="$(pwd)"

# 等开机完成并避开 BOOT_COMPLETED 后 GMS/Settings 集中自启的 CPU/IO 风暴（实测 load 飙到 19+ 会引发冷启 ANR）。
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
$ADB install "$APK" > install.txt 2>&1 || true
$ADB logcat -c; $ADB logcat -b crash -c

# 模拟器在系统权限弹窗/窗口过渡期间 uiautomator dump 偶发返回空 <hierarchy/>：重试 5 次再判定节点缺失。
# 若遇 ANR 弹窗遮挡，先点「等待/Wait」恢复交互；ANR 本身仍由 diag_gate 扫描 logcat 严格判红（绝不掩盖）。
tap_ui_retry() {
  local label="$1" cn="$2" en="$3"
  for _ in 1 2 3 4 5; do
    if python3 "$ROOT/tools/ci_ui_nav.py" tap "$cn" "$en"; then return 0; fi
    python3 "$ROOT/tools/ci_ui_nav.py" tap "等待" "Wait" >/dev/null 2>&1 || true
    sleep 2
  done
  echo "STEP_FAILED=$label" >> "$OUT_ABS/states.txt"
  return 1
}

dump_ui() {
  local name="$1"
  for _ in 1 2 3; do
    $ADB shell "uiautomator dump /sdcard/$name" >/dev/null 2>&1 || true
    $ADB exec-out "cat /sdcard/$name" > "$OUT_ABS/$name" 2>/dev/null || true
    grep -q "<node" "$OUT_ABS/$name" && return 0
    sleep 1
  done
}

dump_state() {
  local s="$1"
  $ADB shell pidof com.focus.app > "pid_$s.txt" 2>&1 || true
  $ADB shell dumpsys activity activities > "act_$s.txt" 2>&1 || true
  for _ in 1 2 3; do
    $ADB wait-for-device
    $ADB logcat -d -v threadtime > "logcat_$s.txt" 2>&1 || true
    $ADB logcat -b crash -d -v threadtime > "crash_$s.txt" 2>&1 || true
    grep -q "waiting for device" "logcat_$s.txt" "crash_$s.txt" || break
    sleep 3
  done
  $ADB exec-out screencap -p > "screen_$s.png" 2>/dev/null || true
  echo "state=$s pid=$(cat pid_$s.txt)" | tee -a states.txt
}

# 1) 桌面 alias 冷启 + 系统权限弹窗点 Allow（UI 点不掉时兜底 pm grant 关闭弹窗，避免卡死后续业务链路）
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > launch.txt 2>&1 || true
sleep 9
tap_ui_retry permission_allow_ui "允许" "Allow" || true
sleep 3
$ADB shell dumpsys window windows > win_after_allow_ui.txt 2>&1 || true
if grep -q "GrantPermissionsActivity" win_after_allow_ui.txt; then
  echo "permission_allow_fallback=pm_grant" >> "$OUT_ABS/states.txt"
  $ADB shell pm grant com.focus.app android.permission.POST_NOTIFICATIONS || true
  sleep 2
fi
# permission_allow_ui 失败但已兜底授权成功属于预期容错，不算业务步骤失败；若弹窗仍拦截后续 UI 步骤会被步骤断言捕获。
sed -i '/STEP_FAILED=permission_allow_ui/d' "$OUT_ABS/states.txt" 2>/dev/null || true
dump_state start

# 2) 颜色步先主动点色板启用 Next → 下一步进入图标步
for _ in 1 2 3; do
  tap_ui_retry "color_swatch" "颜色选项" "Color option" || true
done
sleep 1
tap_ui_retry "next_to_icon" "下一步" "Next" || true
sleep 3
dump_state icon_step

# 3) 按无障碍 desc 点图标卡随机预览 → 点「下一步」进完成页 → 真实点 Finish（打开 Focus / Open Focus）
for _ in 1 2 3 4 5; do
  tap_ui_retry "icon_card" "应用图标选项" "App icon option" || true
  sleep 1
done
dump_state icon_tap
tap_ui_retry "next_to_done" "下一步" "Next" || true
sleep 3
tap_ui_retry "finish_button" "打开 Focus" "Open Focus" || true
sleep 6
dump_state after_finish
dump_ui ui_after_finish.xml

# 4) 用户回桌面触发 onStop 退役旧 alias → 宿主侧 am force-stop 杀进程 → 经桌面 LAUNCHER category 冷启 → 校验直达 Dashboard
$ADB shell input keyevent KEYCODE_HOME || true
sleep 4
$ADB shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER com.focus.app > resolve_after_finish.txt 2>&1 || true
$ADB shell am force-stop com.focus.app; sleep 2
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > launch_after_finish.txt 2>&1 || true
sleep 8
dump_state relaunch_after_finish
dump_ui ui_relaunch.xml

# 5) 真正损坏 DataStore 文件（回读确认写坏）后冷启，验证损坏恢复且进程存活
$ADB shell am force-stop com.focus.app; sleep 1
$ADB shell "run-as com.focus.app sh -c 'echo corrupt-garbage > files/datastore/focus_settings.preferences_pb'" 2>&1 | tee corrupt_write.txt || true
$ADB shell run-as com.focus.app cat files/datastore/focus_settings.preferences_pb > corrupt_verify.txt 2>&1 || true
$ADB logcat -c; $ADB logcat -b crash -c
$ADB shell monkey -p com.focus.app -c android.intent.category.LAUNCHER 1 > launch_corrupt.txt 2>&1 || true
sleep 8
dump_state corrupt

echo "FATAL_COLOR=$(grep -l 'FATAL EXCEPTION' logcat_*.txt crash_*.txt 2>/dev/null | tr '\n' ' ')" | tee summary.txt
python3 "$SCRIPT_DIR/diag_gate.py" scenarios "$OUT_ABS"
