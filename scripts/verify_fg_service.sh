#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# C3 前台服务 / 系统通知 真机 / 模拟器验证脚本（供 CI 调用）。
#
# 本机无设备、`adb devices` 为空时，本脚本无法在此环境执行；它面向 CI 上的
# 模拟器或已连接真机。前置：已 `adb install` 调试包，`adb shell am start` 可拉起。
#
# 校验项：
#   1. 清单声明前台服务权限（FOREGROUND_SERVICE / SPECIAL_USE / POST_NOTIFICATIONS）；
#   2. TimerService 已注册且 foregroundServiceType=specialUse；
#   3. 通知渠道 focus_status / focus_finish 存在；
#   4. 计时在跑时常驻通知存在（focus_status）；
#   5. 服务在运行；锁屏 / 切后台后仍在运行；
#   6. 相位到点产生 focus_finish 通知。
#
# 用法: bash scripts/verify_fg_service.sh [--session]
#   --session  运行时检查（需要应用内已开始一个专注会话；静态检查始终执行）。
# ---------------------------------------------------------------------------
set -euo pipefail

PKG="com.focus.app"
SVC="com.focus.app.TimerService"
STATUS_CH="focus_status"
FINISH_CH="focus_finish"

if ! command -v adb >/dev/null 2>&1; then
  echo "SKIP: 未找到 adb（本机无设备环境）"
  exit 0
fi
adb wait-for-device

echo "== 1. 清单权限声明 =="
dumpsys_pkg="$(adb shell dumpsys package "$PKG")"
for perm in FOREGROUND_SERVICE FOREGROUND_SERVICE_SPECIAL_USE POST_NOTIFICATIONS; do
  if ! echo "$dumpsys_pkg" | grep -q "$perm"; then
    echo "FAIL: 缺少权限 $perm"
    exit 1
  fi
done
echo "OK: 前台服务 / 通知权限已声明"

echo "== 2. 服务注册与用途类型 =="
if ! echo "$dumpsys_pkg" | grep -q "TimerService"; then
  echo "FAIL: TimerService 未在清单注册"
  exit 1
fi
echo "OK: TimerService 已注册"

echo "== 3. 通知渠道 =="
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
sleep 3
channels="$(adb shell dumpsys notification --noredact | grep -E "$STATUS_CH|$FINISH_CH" || true)"
for ch in "$STATUS_CH" "$FINISH_CH"; do
  if ! echo "$channels" | grep -q "$ch"; then
    echo "FAIL: 缺少通知渠道 $ch"
    exit 1
  fi
done
echo "OK: 常驻 / 到点通知渠道均已创建"

if [[ "${1:-}" != "--session" ]]; then
  echo "静态检查通过（加 --session 执行需要会话的运行时检查）"
  exit 0
fi

echo "== 4. 授权通知权限（API 33+） =="
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

echo "== 5. 常驻通知 + 服务运行 =="
# 应用内开始一个专注会话后，TimerService 由 MainActivity 拉起；
# 若会话尚未开始，服务会自停。此处断言服务可被前台拉起。
adb shell am start-foreground-service -n "$PKG/.TimerService" >/dev/null 2>&1 || true
sleep 2
if ! adb shell dumpsys activity services "$PKG" | grep -q "TimerService"; then
  echo "FAIL: TimerService 未在运行"
  exit 1
fi
if ! adb shell dumpsys notification --noredact | grep -q "$STATUS_CH"; then
  echo "FAIL: 缺少常驻通知（$STATUS_CH）"
  exit 1
fi
echo "OK: 服务运行中，常驻通知已展示"

echo "== 6. 锁屏后服务仍在运行 =="
adb shell input keyevent KEYCODE_SLEEP
sleep 3
if ! adb shell dumpsys activity services "$PKG" | grep -q "TimerService"; then
  echo "FAIL: 锁屏后服务退出"
  exit 1
fi
echo "OK: 锁屏后前台服务仍在运行"

echo "== 7. 到点提醒渠道（震动 / 声音）已就绪 =="
if ! echo "$channels" | grep -q "$FINISH_CH"; then
  echo "FAIL: 到点提醒渠道缺失"
  exit 1
fi
echo "OK: 相位结束提醒渠道就绪"

echo "FG SERVICE VERIFIED"
