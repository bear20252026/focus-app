#!/usr/bin/env bash
# =============================================================================
# 模拟器出图流水线（替代已弃用的 Paparazzi）
#
# 输入：一台已连上的模拟器（adb 可见）；debug APK 已构建（路径可用 $APK 覆盖）。
# 输出：$SHOTS_OUT 目录下
#   shots/<序号>-<屏名>.png      逐屏 screencap
#   shots/ui/<序号>-<屏名>.xml   对应 uiautomator 层级转储（程序化核验到达哪屏）
#   shots/manifest.tsv           序号 / 屏名 / 核验关键词 / 是否命中 / 截图路径 / 备注
#   shots/device.txt             wm size / wm density 实测值
#
# 设计约束：
#   - 纯 Compose 单 Activity，没有深链；所有导航都靠 `adb shell input tap` 坐标点击。
#   - 坐标来自真实模拟器截图实测（320×640 @ density 160，1dp=1px），运行时读
#     `wm density` 做 dp→px 换算；不凭 390dp 设计稿猜像素。
#   - 每轮出图前 `pm clear`，保证从干净首启（引导页）开始。
#   - 脚本不依赖 Gradle / wrapper / Paparazzi；APK 由 CI 先 assembleDebug 产出。
#
# 可覆盖环境变量：
#   ADB=adb                 adb 可执行文件
#   APK=...                 debug APK 路径
#   PACKAGE=com.focus.app
#   ACTIVITY=.MainActivity
#   SHOTS_OUT=shots         输出目录（相对仓库根）
#   SETTLE=1.8              路由切换后等待秒数
#   SETTLE_OVERLAY=0.8      弹层开合后等待秒数
# =============================================================================
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

ADB="${ADB:-adb}"
APK="${APK:-app/build/outputs/apk/debug/app-debug.apk}"
PACKAGE="${PACKAGE:-com.focus.app}"
ACTIVITY="${ACTIVITY:-.MainActivity}"
SHOTS_OUT="${SHOTS_OUT:-shots}"
SETTLE="${SETTLE:-1.8}"
SETTLE_OVERLAY="${SETTLE_OVERLAY:-0.8}"

OUT="$ROOT/$SHOTS_OUT"
UI_DIR="$OUT/ui"
MANIFEST="$OUT/manifest.tsv"
STATE_XML="/tmp/_focus_state.xml"
mkdir -p "$UI_DIR"
: > "$MANIFEST"

# ---- 设备几何：读真实分辨率 / density，dp→px 比例 ----------------------------
WM_SIZE="$($ADB shell wm size 2>/dev/null | grep -oE '[0-9]+x[0-9]+' | head -1)"
WM_DENSITY="$($ADB shell wm density 2>/dev/null | grep -oE '[0-9]+' | head -1)"
PHYS_W="${WM_SIZE%x*}"
PHYS_H="${WM_SIZE#*x}"
DENSITY="${WM_DENSITY:-160}"
SCALE="$(awk -v d="$DENSITY" 'BEGIN{printf "%.6f", d/160}')"
WDP="$(awk -v w="$PHYS_W" -v s="$SCALE" 'BEGIN{printf "%.2f", w/s}')"
HDP="$(awk -v h="$PHYS_H" -v s="$SCALE" 'BEGIN{printf "%.2f", h/s}')"

{
  echo "wm size: $WM_SIZE"
  echo "wm density: $WM_DENSITY"
  echo "scale(px/dp): $SCALE"
  echo "screen dp: ${WDP} x ${HDP}"
  echo "package: $PACKAGE"
  echo "activity: $ACTIVITY"
} > "$OUT/device.txt"

echo "[shots] device ${PHYS_W}x${PHYS_H} density=${DENSITY} dp=${WDP}x${HDP}"

# ---- 坐标换算 / 点击 / 滑动 -------------------------------------------------
_to_px() { awk -v v="$1" -v s="$SCALE" 'BEGIN{printf "%d", (v*s)+0.5}'; }

tap_dp() {
  local xdp="$1" ydp="$2"
  local x y
  x="$(_to_px "$xdp")"; y="$(_to_px "$ydp")"
  echo "[shots] tap (${xdp}dp,${ydp}dp) -> (${x},${y})"
  "$ADB" shell input tap "$x" "$y"
  sleep "$SETTLE"
}

tap_frac() {
  local fx="$1" fy="$2"
  local xdp ydp
  xdp="$(awk -v f="$fx" -v w="$WDP" 'BEGIN{printf "%.2f", f*w}')"
  ydp="$(awk -v f="$fy" -v h="$HDP" 'BEGIN{printf "%.2f", f*h}')"
  tap_dp "$xdp" "$ydp"
}

swipe_dp() {
  local x1="$1" y1="$2" x2="$3" y2="$4" dur="${5:-300}"
  "$ADB" shell input swipe "$(_to_px "$x1")" "$(_to_px "$y1")" \
    "$(_to_px "$x2")" "$(_to_px "$y2")" "$dur"
  sleep "$SETTLE_OVERLAY"
}

# ---- UI 层级转储 / 状态核验 -------------------------------------------------
dump_state() {
  "$ADB" shell uiautomator dump /sdcard/_focus_state.xml >/dev/null 2>&1 || true
  "$ADB" exec-out cat /sdcard/_focus_state.xml > "$STATE_XML" 2>/dev/null || true
}

state_has() { grep -qF -- "$1" "$STATE_XML" 2>/dev/null; }

# ---- 截图 + 记录 -------------------------------------------------------------
SEQ=0
shoot() {
  local name="$1" keyword="$2" note="${3:-}"
  SEQ=$((SEQ+1))
  local num file uifile hit=0
  num="$(printf '%02d' "$SEQ")"
  file="$OUT/${num}-${name}.png"
  uifile="$UI_DIR/${num}-${name}.xml"

  "$ADB" exec-out screencap -p > "$file"
  dump_state
  cp "$STATE_XML" "$uifile" 2>/dev/null || true
  if [ -n "$keyword" ] && state_has "$keyword"; then hit=1; fi
  printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$num" "$name" "$keyword" "$hit" "$file" "$note" >> "$MANIFEST"
  echo "[shots] ${num}-${name}.png keyword='${keyword}' hit=${hit}"
}

# ---- 0. 清态 + 安装 + 冷启动 ----------------------------------------------
"$ADB" wait-for-device
for _ in $(seq 1 60); do
  boot="$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
  [ "$boot" = "1" ] && break
  sleep 2
done

if [ -f "$APK" ]; then
  echo "[shots] install $APK"
  "$ADB" install -r "$APK" >/dev/null
else
  echo "[shots] WARN APK 不存在: $APK（假定已安装）"
fi
echo "[shots] pm clear（干净首启）"
"$ADB" shell pm clear "$PACKAGE" >/dev/null
sleep 1

AM_COMPONENT="${PACKAGE}/${ACTIVITY}"
echo "[shots] am start -n $AM_COMPONENT"
"$ADB" shell am start -W -n "$AM_COMPONENT" | tee "$OUT/start.txt"
sleep 8
"$ADB" shell pidof "$PACKAGE" || { echo "[shots] FATAL: 进程未起来"; exit 1; }

# =============================================================================
# 一、引导三步（干净首启必然落在 step 0：选颜色）
# 实测坐标（320×640）：跳过钮右上 (271,69)；主胶囊居中 (160,588)。
# 注意：step0 有 4 行色板，在这种短屏上「下一步」胶囊可能被裁到屏外；
# 若点完仍停在 step0，回退点「跳过」直接完成引导（step1/2 已有首轮截图证据）。
# =============================================================================
ONB_PILL_X="$(awk -v w="$WDP" 'BEGIN{printf "%.2f", w/2}')"
# 实测可点节点 bounds [40,560][280,600]，圆心 y≈580（视觉胶囊顶 524，可点区从 560 起）。
ONB_PILL_Y="580"
SKIP_X="$(awk -v w="$WDP" 'BEGIN{printf "%.2f", w-26-23}')"
SKIP_Y="69"

shoot "onboarding-color" "选择你的颜色" "引导 step0 选颜色"
tap_dp "$ONB_PILL_X" "$ONB_PILL_Y"
dump_state

if state_has "选择你的颜色"; then
  # 下一步胶囊被裁到屏外 → 回退跳过
  echo "[shots] step0 下一步未命中，回退跳过钮"
  tap_dp "$SKIP_X" "$SKIP_Y"
  dump_state
elif state_has "选择你的应用图标"; then
  shoot "onboarding-icon" "选择你的应用图标" "引导 step1 选图标"
  tap_dp "160" "360"                 # 选中中间候选图标
  tap_dp "$ONB_PILL_X" "$ONB_PILL_Y"
  dump_state
  if state_has "设置完成"; then
    shoot "onboarding-done" "设置完成" "引导 step2 完成态"
    tap_dp "$ONB_PILL_X" "$ONB_PILL_Y"
  fi
fi

# =============================================================================
# 二、底部三 tab 主框架（实测：tab 圆心 y=596；x=56/157/262）
# =============================================================================
TAB1_X="68"; TAB2_X="160"; TAB3_X="251"
TAB_Y="588"

shoot "dashboard" "仪表板" "仪表板主界面"

# ---- 任务总览 + 五个子页 -----------------------------------------------------
tap_dp "$TAB2_X" "$TAB_Y"
shoot "tasks" "任务" "任务总览（四宫格 + 已删除）"

# 四宫格卡片：左右 padding 20、卡间距 8；卡宽 136。
CARD_L_X="88"; CARD_R_X="232"
ROW1_Y="212"; ROW2_Y="318"; DEL_Y="442"

tap_dp "$CARD_L_X" "$ROW1_Y"
shoot "tasks-today" "今日" "任务子页：今日"
tap_dp "41" "69"

tap_dp "$CARD_R_X" "$ROW1_Y"
shoot "tasks-due" "即将到期" "任务子页：即将到期"
tap_dp "41" "69"

tap_dp "$CARD_L_X" "$ROW2_Y"
shoot "tasks-all" "全部任务" "任务子页：全部"
tap_dp "41" "69"

tap_dp "$CARD_R_X" "$ROW2_Y"
shoot "tasks-done" "已完成" "任务子页：已完成"
tap_dp "41" "69"

tap_dp "$(awk -v w="$WDP" 'BEGIN{printf "%.2f", w/2}')" "$DEL_Y"
shoot "tasks-deleted" "已删除" "任务子页：已删除（回收站）"
tap_dp "41" "69"

# ---- 活动页 ----------------------------------------------------------------
tap_dp "$TAB3_X" "$TAB_Y"
shoot "activity" "今天" "活动页"

# 注意：活动页顶栏工具钮随内容列滚动。分享 / 添加 / 计时器入口必须在任何
# 滚动操作之前点，否则顶栏滚出视口后坐标落空。年度概览需要滚到底部，放最后。

# ---- 分享 sheet：四页 pager（引语 / 圆环 / 进度 / 月报） -------------------
# 顶栏工具钮 bounds 实测：日历[114,45][160,93] 分享[160,45][206,93]
# 添加[206,45][252,93] 更多[252,45][300,93]，圆心 y=69。
tap_dp "183" "69"
shoot "share-quote" "全新的开始" "分享 pager 第 1/4 页：引语卡"
swipe_dp "280" "320" "40" "320" 300
shoot "share-ring" "Focus 时段" "分享 pager 第 2/4 页：同心圆环卡"
swipe_dp "280" "320" "40" "320" 300
shoot "share-progress" "准备开始今天" "分享 pager 第 3/4 页：进度圆环卡"
swipe_dp "280" "320" "40" "320" 300
shoot "share-month" "专注时间" "分享 pager 第 4/4 页：当月月报卡"
tap_frac "0.5" "0.55"
sleep "$SETTLE_OVERLAY"

# =============================================================================
# 三、添加活动全屏页（七态）
# 入口：活动顶栏「+」钮圆心 (229,69)。
# =============================================================================
tap_dp "229" "69"
shoot "add-default" "添加" "添加活动态 1/7：默认（Focus，无浮层）"

# 态 2：开始时间滚轮（该时段卡内第一行时间胶囊）
tap_dp "253" "244"
shoot "add-wheel-start" "添加" "添加活动态 2/7：开始时间滚轮"
tap_frac "0.5" "0.88"

# 态 3：结束时间滚轮（第二行）
tap_dp "253" "298"
shoot "add-wheel-end" "添加" "添加活动态 3/7：结束时间滚轮"
tap_frac "0.5" "0.88"

# 态 4：类型下拉菜单（类型名右侧箭头）
tap_dp "177" "174"
shoot "add-kind-menu" "Focus 时段" "添加活动态 4/7：类型下拉菜单"

# 态 5：长休（菜单第 3 行）
tap_dp "208" "319"
shoot "add-long" "长时间休息" "添加活动态 5/7：长休类型"

# 态 6：短休（再开菜单，第 2 行）
tap_dp "177" "174"
sleep "$SETTLE_OVERLAY"
tap_dp "208" "269"
shoot "add-short" "短暂休息" "添加活动态 6/7：短休类型"

# 回到 Focus（菜单第 1 行），选类型即标记脏，为放弃态做准备
tap_dp "177" "174"
sleep "$SETTLE_OVERLAY"
tap_dp "208" "219"

# 态 7：放弃更改胶囊（脏态下点左上 X 弹出确认胶囊）
tap_dp "41" "69"
shoot "add-discard" "放弃更改" "添加活动态 7/7：放弃更改确认胶囊"
tap_dp "216" "78"
sleep "$SETTLE_OVERLAY"

# =============================================================================
# 四、计时器面板（胶囊「…」钮；实测 dots (225,533)）
# =============================================================================
tap_dp "225" "533"
shoot "timer-sheet" "计时器" "全屏计时器面板"
tap_frac "0.5" "0.55"
sleep "$SETTLE_OVERLAY"

# ---- 设置（活动页左上用户圆钮；设置页返回钮 y=78） --------------------------
tap_dp "41" "69"
shoot "settings" "设置" "设置页"
tap_dp "41" "78"

# ---- 年度概览：滚到底部时间线卡，点头部右侧「全部」尾钮 --------------------
swipe_dp "160" "480" "160" "200" 250
swipe_dp "160" "480" "160" "200" 250
sleep "$SETTLE_OVERLAY"
tap_dp "$(awk -v w="$WDP" 'BEGIN{printf "%.2f", w-30}')" "120"
shoot "year-overview" "年度概览" "年度概览整页（12 个月柱图）"
tap_dp "41" "69"

# ---- 收尾：崩溃缓冲核验（有 FATAL/ANR 即红） ------------------------------
"$ADB" logcat -d -b crash > "$OUT/crash-buffer.txt" 2>/dev/null || true
"$ADB" logcat -d '*:E' > "$OUT/errors.txt" 2>/dev/null || true

if grep -qE "FATAL EXCEPTION|ANR in|Signal 11" "$OUT/crash-buffer.txt" 2>/dev/null; then
  echo "[shots] FATAL: crash buffer 非空"
  exit 1
fi

echo "[shots] done. manifest: $MANIFEST"
column -t -s $'\t' "$MANIFEST" || true
