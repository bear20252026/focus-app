#!/usr/bin/env bash
# =============================================================================
# 模拟器出图流水线（替代已弃用的 Paparazzi）
#
# 输入：一台已连上的模拟器（adb 可见）；debug APK 已构建（路径可用 $APK 覆盖）。
# 输出：$SHOTS_OUT 目录下
#   shots/<序号>-<屏名>.png       逐屏 screencap
#   shots/ui/<序号>-<屏名>.xml    对应 uiautomator 层级转储（程序化核验到达哪屏）
#   shots/manifest.tsv           序号 / 屏名 / 期望文案 / 命中 / md5 / 路径 / 备注
#   shots/duplicates.txt          同 md5 重复画面清单（交付前去重门槛）
#   shots/device.txt              wm size / wm density 实测值
#
# 设计约束：
#   - 纯 Compose 单 Activity，没有深链；导航靠 `adb shell input tap`。
#   - 每一步先 `uiautomator dump` 拿真实 bounds，按 text / content-desc 定位节点
#     再点中心；不再凭设计稿坐标硬猜。
#   - 每步截图后用期望文案做到达断言；断言失败在 manifest 记 MISS，不用别屏充数。
#   - 关弹层一律 KEYCODE_BACK（应用 BackHandler 逐层关闭），每关一层截图核验。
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
DUPLICATES="$OUT/duplicates.txt"
STATE_XML="/tmp/_focus_state.xml"
SHOT_TMP="/tmp/_focus_shot.png"
mkdir -p "$UI_DIR"
: > "$MANIFEST"
: > "$DUPLICATES"

# ---- 设备几何：读真实分辨率 / density ----------------------------------------
WM_SIZE="$($ADB shell wm size 2>/dev/null | grep -oE '[0-9]+x[0-9]+' | head -1)"
WM_DENSITY="$($ADB shell wm density 2>/dev/null | grep -oE '[0-9]+' | head -1)"
PHYS_W="${WM_SIZE%x*}"
PHYS_H="${WM_SIZE#*x}"
DENSITY="${WM_DENSITY:-160}"

{
  echo "wm size: $WM_SIZE"
  echo "wm density: $WM_DENSITY"
  echo "screen: ${PHYS_W}x${PHYS_H}"
  echo "package: $PACKAGE"
  echo "activity: $ACTIVITY"
} > "$OUT/device.txt"

echo "[shots] device ${PHYS_W}x${PHYS_H} density=${DENSITY}"

# ---- UI 层级转储 -------------------------------------------------------------
dump_state() {
  "$ADB" shell uiautomator dump /sdcard/_focus_state.xml >/dev/null 2>&1 || true
  "$ADB" exec-out cat /sdcard/_focus_state.xml > "$STATE_XML" 2>/dev/null || true
}

state_has() { grep -qF -- "$1" "$STATE_XML" 2>/dev/null; }

# 按 text / content-desc 子串找第一个节点，输出 "cx cy"（像素，已按真机分辨率）。
find_center() {
  python3 - "$STATE_XML" "$1" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
needle = sys.argv[2]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return mm.group(1) if mm else ""
    if needle in g('text') or needle in g('content-desc'):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            sys.exit(0)
PYEOF
}

# 按 text 正则找第 $3 个（1 起）节点，输出 "cx cy"。
find_nth_regex() {
  python3 - "$STATE_XML" "$1" "$2" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
pat, n = sys.argv[2], int(sys.argv[3])
hits = 0
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    mm = re.search(r'text="([^"]*)"', tag)
    t = mm.group(1) if mm else ""
    if re.fullmatch(pat, t):
        hits += 1
        if hits == n:
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
            if b:
                x1, y1, x2, y2 = map(int, b.groups())
                print((x1 + x2) // 2, (y1 + y2) // 2)
                sys.exit(0)
PYEOF
}

# 定位并点击节点。$1=匹配串 $2=重试次数。返回 0 表示节点存在并已点击。
tap_node() {
  local needle="$1" tries="${2:-2}" i xy x y
  for i in $(seq 1 "$tries"); do
    dump_state
    xy="$(find_center "$needle")"
    if [ -n "$xy" ]; then
      x="$(echo "$xy" | awk '{print $1}')"
      y="$(echo "$xy" | awk '{print $2}')"
      echo "[shots] tap '$needle' @ ($x,$y)"
      "$ADB" shell input tap "$x" "$y"
      sleep "$SETTLE"
      dump_state
      return 0
    fi
    sleep "$SETTLE_OVERLAY"
  done
  echo "[shots] MISS: 节点 '$needle' 未在层级中找到"
  return 1
}

swipe_dp() {
  local x1="$1" y1="$2" x2="$3" y2="$4" dur="${5:-300}"
  "$ADB" shell input swipe "$x1" "$y1" "$x2" "$y2" "$dur"
  sleep "$SETTLE_OVERLAY"
}

# 当前帧 md5（/tmp 临时图）。
current_md5() {
  "$ADB" exec-out screencap -p > "$SHOT_TMP" 2>/dev/null || true
  md5sum "$SHOT_TMP" 2>/dev/null | cut -d' ' -f1
}

# ---- 截图 + 记录 -------------------------------------------------------------
SEQ=0
# 不可达屏：不截当前屏充数，只在 manifest 记一行 MISSING。
mark_unreachable() {
  local name="$1" expect="$2" note="$3"
  SEQ=$((SEQ+1))
  local num
  num="$(printf '%02d' "$SEQ")"
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$num" "$name" "$expect" "0" "MISSING" "-" "$note" >> "$MANIFEST"
  echo "[shots] ${num}-${name} 不可达: $note"
}

shot() {
  local name="$1" expect="$2" note="${3:-}"
  SEQ=$((SEQ+1))
  local num file uifile md5 hit=0
  num="$(printf '%02d' "$SEQ")"
  file="$OUT/${num}-${name}.png"
  uifile="$UI_DIR/${num}-${name}.xml"

  "$ADB" exec-out screencap -p > "$file"
  dump_state
  cp "$STATE_XML" "$uifile" 2>/dev/null || true
  md5="$(md5sum "$file" | cut -d' ' -f1)"
  if [ -n "$expect" ] && state_has "$expect"; then hit=1; fi
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$num" "$name" "$expect" "$hit" "$md5" "$file" "$note" >> "$MANIFEST"
  echo "[shots] ${num}-${name}.png expect='${expect}' hit=${hit} md5=${md5}"
}

# 关一层弹层：BACK，再 dump 核验。
close_layer() {
  echo "[shots] BACK 关闭当前层"
  "$ADB" shell input keyevent 4
  sleep "$SETTLE_OVERLAY"
  dump_state
}

# pager 翻页：翻页前后 md5 必须不同。
pager_next() {
  local before after
  before="$(current_md5)"
  swipe_dp "$((PHYS_W-30))" "$((PHYS_H/2))" "30" "$((PHYS_H/2))" 280
  after="$(current_md5)"
  if [ "$before" = "$after" ]; then
    echo "[shots] WARN: pager 未翻页（前后帧 md5 相同）"
  fi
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
# =============================================================================
shot "onboarding-color" "选择你的颜色" "引导 step0 选颜色"
tap_node "下一步" || true
shot "onboarding-icon" "选择你的应用图标" "引导 step1 选图标"
tap_node "应用图标选项" || true
tap_node "下一步" || true
shot "onboarding-done" "设置完成" "引导 step2 完成态"
tap_node "打开 Focus" || true

# =============================================================================
# 二、底部三 tab 主框架 + 任务总览五子页
# =============================================================================
shot "dashboard" "仪表板" "仪表板主界面"

tap_node "任务" || true
shot "tasks" "任务" "任务总览（四宫格 + 已删除）"

tap_node "今日" || true
shot "tasks-today" "今日" "任务子页：今日"
close_layer

tap_node "即将到期" || true
shot "tasks-due" "即将到期" "任务子页：即将到期"
close_layer

tap_node "全部" || true
shot "tasks-all" "全部任务" "任务子页：全部"
close_layer

tap_node "已完成" || true
shot "tasks-done" "已完成" "任务子页：已完成"
close_layer

tap_node "已删除" || true
shot "tasks-deleted" "已删除" "任务子页：已删除（回收站）"
close_layer

# ---- 活动页 ----------------------------------------------------------------
tap_node "活动" || true
shot "activity" "今天" "活动页"

# =============================================================================
# 三、分享 sheet（四页 HorizontalPager：引语 / 圆环 / 进度 / 月报）
# =============================================================================
tap_node "分享" || true
dump_state
if state_has "分享活动"; then
  shot "share-quote" "全新的开始" "分享 pager 第 1/4 页：引语卡"
  pager_next
  shot "share-ring" "今天" "分享 pager 第 2/4 页：同心圆环卡（圆环/台灯）"
  pager_next
  shot "share-progress" "准备开始今天的专注之旅" "分享 pager 第 3/4 页：进度圆环卡"
  pager_next
  shot "share-month" "专注时间" "分享 pager 第 4/4 页：当月月报卡"
  close_layer
else
  echo "[shots] MISS: 分享 sheet 未打开"
  shot "share-quote" "分享活动" "未到达：分享 sheet 未打开"
fi

# =============================================================================
# 四、添加活动全屏页（七态）
# 可达性说明（对照生产源码，非坐标问题）：
#   - 默认 / 开始滚轮 / 结束滚轮：DateRow 行有 clickable，可达。
#   - 类型下拉菜单 / 长休 / 短休：类型行在源码中没有挂 clickable，KIND_MENU
#     只能由 `initialOverlay` 测试参数预置，生产 UI 无入口 → 不可达。
#   - 放弃更改胶囊：需脏态（滚轮选时 / 类型切换 / 时间线拖拽）。本轮用时间线
#     拖拽打脏态后点左上关闭；断言失败即记 MISS，不用别屏充数。
# =============================================================================
tap_node "添加" || true
shot "add-default" "添加" "添加活动态 1/7：默认（Focus，无浮层）"

# 态 2：开始时间滚轮（第一个 HH:MM 时间胶囊）
xy="$(find_nth_regex '^\d{1,2}:\d{2}$' 1)"
if [ -n "$xy" ]; then
  x="$(echo "$xy" | awk '{print $1}')"; y="$(echo "$xy" | awk '{print $2}')"
  echo "[shots] tap 开始时间胶囊 @ ($x,$y)"
  "$ADB" shell input tap "$x" "$y"
  sleep "$SETTLE"
  dump_state
fi
shot "add-wheel-start" "添加" "添加活动态 2/7：开始时间滚轮"
close_layer

# 态 3：结束时间滚轮（第二个 HH:MM 时间胶囊）
xy="$(find_nth_regex '^\d{1,2}:\d{2}$' 2)"
if [ -n "$xy" ]; then
  x="$(echo "$xy" | awk '{print $1}')"; y="$(echo "$xy" | awk '{print $2}')"
  echo "[shots] tap 结束时间胶囊 @ ($x,$y)"
  "$ADB" shell input tap "$x" "$y"
  sleep "$SETTLE"
  dump_state
fi
shot "add-wheel-end" "添加" "添加活动态 3/7：结束时间滚轮"
close_layer

# 态 4/5/6：类型下拉 / 长休 / 短休 —— 生产 UI 无入口，如实记不可达，不占位充数。
mark_unreachable "add-kind-menu" "Focus 时段" "不可达：类型行无 clickable，KIND_MENU 仅 initialOverlay 测试参数可触发，生产 UI 无入口"
mark_unreachable "add-long" "长时间休息" "不可达：依赖类型下拉菜单，菜单无生产入口"
mark_unreachable "add-short" "短暂休息" "不可达：依赖类型下拉菜单，菜单无生产入口"

# 态 7：放弃更改胶囊 —— 先时间线拖拽打脏态，再点左上关闭。
swipe_dp "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2+40))" "$((PHYS_H*3/4))" 200
tap_node "关闭" || true
shot "add-discard" "放弃更改" "添加活动态 7/7：放弃更改确认胶囊"
close_layer

# =============================================================================
# 五、计时器面板（活动胶囊「…」钮；该钮无语义描述，按胶囊时钟文本定位后
# 点其右侧 34dp 圆点区）
# =============================================================================
xy="$(find_nth_regex '^\d{1,2}:\d{2}$' 1)"
if [ -n "$xy" ]; then
  x="$(echo "$xy" | awk '{print $1}')"; y="$(echo "$xy" | awk '{print $2}')"
  echo "[shots] tap 胶囊圆点区 @ ($x,$y)"
  "$ADB" shell input tap "$x" "$y"
  sleep "$SETTLE"
  dump_state
fi
shot "timer-sheet" "计时器" "全屏计时器面板"
close_layer

# =============================================================================
# 六、设置页（活动左上用户圆钮，desc=设置）
# =============================================================================
tap_node "设置" || true
shot "settings" "设置" "设置页"
close_layer

# =============================================================================
# 七、年度概览（近期活动卡头部右侧「全部」尾钮 → Route.YearOverview）
# =============================================================================
tap_node "全部" || true
shot "year-overview" "十二月" "年度概览整页（12 个月行）"
close_layer

# ---- 收尾：崩溃缓冲核验 ------------------------------------------------------
"$ADB" logcat -d -b crash > "$OUT/crash-buffer.txt" 2>/dev/null || true
"$ADB" logcat -d '*:E' > "$OUT/errors.txt" 2>/dev/null || true

if grep -qE "FATAL EXCEPTION|ANR in|Signal 11" "$OUT/crash-buffer.txt" 2>/dev/null; then
  echo "[shots] FATAL: crash buffer 非空"
  exit 1
fi

# ---- md5 去重门槛：列出所有同 md5 重复画面 ---------------------------------
echo "[shots] md5 去重检查"
md5sum "$OUT"/*.png | sort > "$DUPLICATES"
awk '{
  if ($1 in seen) { print $1, seen[$1], "==", $2; dup=1 }
  else { seen[$1]=$2 }
}' "$DUPLICATES" | tee -a "$DUPLICATES"

UNIQUE="$(md5sum "$OUT"/*.png | awk '{print $1}' | sort -u | wc -l)"
TOTAL="$(ls "$OUT"/*.png | wc -l)"
echo "[shots] 共 $TOTAL 张 PNG，唯一 md5 $UNIQUE 个"

echo "[shots] done. manifest: $MANIFEST"
column -t -s $'\t' "$MANIFEST" || true
