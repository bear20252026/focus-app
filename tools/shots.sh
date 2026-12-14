#!/usr/bin/env bash
# =============================================================================
# 模拟器出图流水线（替代已弃用的 Paparazzi）
#
# 输入：一台已连上的模拟器（adb 可见）；debug APK 已构建（路径可用 $APK 覆盖）。
# 输出：$SHOTS_OUT 目录下
#   shots/<序号>-<屏名>.png        逐屏 screencap
#   shots/ui/<序号>-<屏名>.xml     uiautomator 层级转储（程序化核验到达哪屏）
#   shots/manifest.tsv             序号 / 屏名 / 期望文案 / 命中 / md5 / 路径 / 备注
#   shots/duplicates.txt           同 md5 重复画面清单（交付前去重门槛）
#   shots/device.txt              wm size / wm density 实测值
#
# 原则：
#   - 每一步先 `uiautomator dump` 拿真实 bounds，按 text / content-desc 定位节点
#     再点中心；不凭设计稿坐标硬猜。仅当节点被裁出语义树（如引导底部胶囊）时，
#     才用屏幕几何反推胶囊位置（全宽胶囊居中 + 距底 padding）。
#   - 每步截图后做到达断言；断言失败写 manifest（hit=0），不用别屏充数。
#   - BACK 只在弹层打开时发（先断言弹层文案存在）；tab 页无 prev 时 BACK 会退出
#     应用到桌面，严禁盲发。
#   - 应用被打到桌面时自愈：检测桌面节点 → 重新 am start。
#   - 收尾跑 md5 去重：存在重复 PNG 即 exit 1。
#
# 可覆盖环境变量：
#   ADB=adb / APK=... / PACKAGE / ACTIVITY / SHOTS_OUT / SETTLE / SETTLE_OVERLAY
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
# 玻璃档位强制覆盖：auto（按系统自选）/ agsl / blur / static。
# static 用于在 API 34 模拟器上复现 <31 降级档（白罩 0.40 + 1dp 亮暗描边 + InnerShadow 内描边 + 高光带，禁止纯灰块）。
GLASS_TIER="${GLASS_TIER:-auto}"
case "$GLASS_TIER" in
  auto|agsl|blur|static) ;;
  *) echo "[shots] FATAL: 非法 GLASS_TIER='$GLASS_TIER'（auto/agsl/blur/static）"; exit 1 ;;
esac

OUT="$ROOT/$SHOTS_OUT"
UI_DIR="$OUT/ui"
MANIFEST="$OUT/manifest.tsv"
DUPLICATES="$OUT/duplicates.txt"
STATE_XML="/tmp/_focus_state.xml"
SHOT_TMP="/tmp/_focus_shot.png"
mkdir -p "$UI_DIR"
: > "$MANIFEST"
: > "$DUPLICATES"

# ---- 设备几何 ----------------------------------------------------------------
WM_SIZE="$($ADB shell wm size 2>/dev/null | grep -oE '[0-9]+x[0-9]+' | head -1)"
WM_DENSITY="$($ADB shell wm density 2>/dev/null | grep -oE '[0-9]+' | head -1)"
PHYS_W="${WM_SIZE%x*}"
PHYS_H="${WM_SIZE#*x}"
DENSITY="${WM_DENSITY:-160}"
SCALE="$(awk -v d="$DENSITY" 'BEGIN{printf "%.6f", d/160}')"

{
  echo "wm size: $WM_SIZE"
  echo "wm density: $WM_DENSITY"
  echo "screen: ${PHYS_W}x${PHYS_H}"
  echo "package: $PACKAGE"
  echo "activity: $ACTIVITY"
  echo "glass_tier: $GLASS_TIER"
} > "$OUT/device.txt"

echo "[shots] device ${PHYS_W}x${PHYS_H} density=${DENSITY} scale=${SCALE} glass_tier=${GLASS_TIER}"

# ---- UI 层级转储 -------------------------------------------------------------
dump_state() {
  "$ADB" shell uiautomator dump /sdcard/_focus_state.xml >/dev/null 2>&1 || true
  "$ADB" exec-out cat /sdcard/_focus_state.xml > "$STATE_XML" 2>/dev/null || true
}

state_has() { grep -qF -- "$1" "$STATE_XML" 2>/dev/null; }

# 桌面（launcher）判定：同时出现电话 / 信息等桌面节点。
is_launcher() {
  state_has "Phone" && state_has "Messages"
}

# 按 text / content-desc 子串找第一个节点，输出 "cx cy"（像素）。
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

# 按 text 正则找第 $2 个节点，输出 "x1 y1 x2 y2"（bounds 像素）。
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
                print(x1, y1, x2, y2)
                sys.exit(0)
PYEOF
}

# 统计 content-desc 精确等于 $1 的节点个数（防双顶栏回归用）。
count_desc() {
  python3 - "$STATE_XML" "$1" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
needle = sys.argv[2]
n = 0
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    mm = re.search(r'content-desc="([^"]*)"', tag)
    if mm and mm.group(1) == needle:
        n += 1
print(n)
PYEOF
}

# 活动页顶栏去重断言：滚过吸顶阈值后，页面只允许存在一套固定 Header。
# 期望：头像圆钮（设置）×1；右侧工具胶囊 日历/分享/添加/更多 各 ×1。
# 第二套吸顶栏复活时对应节点会出现 2 次；任一不符即 FATAL 并 exit 1。
assert_activity_topbar_single() {
  local failures=0 desc want got item
  local checks=("设置:1" "日历:1" "分享:1" "添加:1" "更多:1")
  for item in "${checks[@]}"; do
    desc="${item%%:*}"; want="${item##*:}"
    got="$(count_desc "$desc")"
    if [ "$got" != "$want" ]; then
      echo "[shots] FATAL: 顶栏节点 desc='$desc' 出现 $got 次（期望 $want）——疑似第二套顶栏"
      failures=1
    else
      echo "[shots] 顶栏节点 desc='$desc' ×$got"
    fi
  done
  if [ "$failures" -ne 0 ]; then
    echo "[shots] FATAL: 活动页顶栏未去重，双顶栏回归"
    exit 1
  fi
}

# 定位并点击节点。$1=匹配串 $2=重试次数。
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

swipe_px() {
  local x1="$1" y1="$2" x2="$3" y2="$4" dur="${5:-300}"
  "$ADB" shell input swipe "$x1" "$y1" "$x2" "$y2" "$dur"
  sleep "$SETTLE_OVERLAY"
}

current_md5() {
  "$ADB" exec-out screencap -p > "$SHOT_TMP" 2>/dev/null || true
  md5sum "$SHOT_TMP" 2>/dev/null | cut -d' ' -f1
}

# ---- 玻璃专项采样 -------------------------------------------------------------

# 局部放大：$1=屏名 $2=期望文案 $3-6=dp 矩形(x,y,w,h，按 390dp 宽基准) $7=放大倍率 $8=备注
# 用途：折射放大图 —— 裁出玻璃控件（顶栏胶囊 / 底栏 pill / 计时胶囊），
# 肉眼检查背景文字/图形在玻璃边缘是否位移或放大（AGSL 折射），以及降级档是否有描边/高光层次。
shot_zoom() {
  local name="$1" expect="$2" dx="$3" dy="$4" dw="$5" dh="$6" zoom="$7" note="$8"
  SEQ=$((SEQ+1))
  local num file uifile md5 hit=0
  num="$(printf '%02d' "$SEQ")"
  file="$OUT/zoom-${num}-${name}.png"
  uifile="$UI_DIR/zoom-${num}-${name}.xml"

  "$ADB" exec-out screencap -p > "$SHOT_TMP" 2>/dev/null || true
  python3 - "$SHOT_TMP" "$file" "$dx" "$dy" "$dw" "$dh" "$zoom" "$SCALE" <<'PYEOF'
import sys
from PIL import Image
src, dst, x, y, w, h, zoom, scale = sys.argv[1], sys.argv[2], *map(float, sys.argv[3:9])
img = Image.open(src)
s = scale
box = (int(x*s), int(y*s), int((x+w)*s), int((y+h)*s))
box = (max(0, box[0]), max(0, box[1]), min(img.width, box[2]), min(img.height, box[3]))
crop = img.crop(box)
crop = crop.resize((max(1, int(crop.width*zoom)), max(1, int(crop.height*zoom))), Image.LANCZOS)
crop.save(dst)
PYEOF
  dump_state
  cp "$STATE_XML" "$uifile" 2>/dev/null || true
  md5="$(md5sum "$file" | cut -d' ' -f1)"
  if [ -n "$expect" ] && state_has "$expect"; then hit=1; fi
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$num" "zoom-$name" "$expect" "$hit" "$md5" "$file" "$note" >> "$MANIFEST"
  echo "[shots] zoom-${num}-${name}.png (${dx},${dy},${dw}x${dh} dp ×${zoom}) expect='${expect}' hit=${hit}"
}

# 换 tab 帧序列：screenrecord 录制一次导航切换，ffmpeg 每 8 帧抽 1 张，
# 用于核验选中片在行程中段的拉伸（morph 0→1）。失败不致命（模拟器无编码器时跳过）。
capture_tab_sequence() {
  local vid="$OUT/glass_tab.mp4"
  local seqdir="$OUT/seq-tab"
  mkdir -p "$seqdir"
  echo "[shots] 录制 tab 切换帧序列（Dashboard → 任务）"
  "$ADB" shell screenrecord --time-limit 3 --size 1080x2400 /sdcard/_glass_tab.mp4 >/dev/null 2>&1 &
  local rec=$!
  sleep 0.6
  tap_node "任务" || true
  sleep 2.4
  wait "$rec" 2>/dev/null || true
  "$ADB" pull /sdcard/_glass_tab.mp4 "$vid" >/dev/null 2>&1 || true
  if [ -s "$vid" ]; then
    ffmpeg -y -i "$vid" -vf "select='not(mod(n\,8))'" -vsync vfr "$seqdir/frame-%02d.png" >/dev/null 2>&1 || true
    local n
    n="$(ls "$seqdir"/*.png 2>/dev/null | wc -l)"
    echo "[shots] 帧序列 $n 张 → $seqdir"
    printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
      "-" "tab-sequence" "任务" "1" "-" "$seqdir" "每 8 帧抽 1 张，核验选中片中段拉伸" >> "$MANIFEST"
  else
    echo "[shots] WARN: screenrecord 未产出视频，帧序列跳过（待 CI 编码器可用后复测）"
    mark_unreachable "tab-sequence" "任务" "screenrecord 无产出；帧序列待 CI 复测"
  fi
}

# 自愈：若被打到桌面，重新冷启。
ensure_app() {
  dump_state
  if is_launcher; then
    echo "[shots] WARN: 应用在桌面，重新启动 $AM_COMPONENT"
    "$ADB" shell am start -W -n "$AM_COMPONENT" >/dev/null
    sleep "$SETTLE"
    dump_state
  fi
}

# ---- 截图 + 记录 -------------------------------------------------------------
SEQ=0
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

# 安全 BACK：仅当弹层文案当前可见时发；否则不发，避免退出到桌面。
back_if_overlay() {
  local token="$1"
  dump_state
  if state_has "$token"; then
    echo "[shots] BACK 关闭弹层（$token）"
    "$ADB" shell input keyevent 4
    sleep "$SETTLE_OVERLAY"
    dump_state
  else
    echo "[shots] 弹层未打开，跳过 BACK"
  fi
}

# ---- 0. 清态 + 安装 + 冷启动 ------------------------------------------------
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
# 玻璃档位 extra：auto 不传 extra；其余档位经 `--es glass_tier` 灌入 GlassConfig。
START_EXTRA=()
if [ "$GLASS_TIER" != "auto" ]; then START_EXTRA=(--es glass_tier "$GLASS_TIER"); fi
echo "[shots] am start -n $AM_COMPONENT ${START_EXTRA[*]:-}"
"$ADB" shell am start -W -n "$AM_COMPONENT" "${START_EXTRA[@]}" | tee "$OUT/start.txt"
sleep 8
"$ADB" shell pidof "$PACKAGE" || { echo "[shots] FATAL: 进程未起来"; exit 1; }

# =============================================================================
# 一、引导三步
# 实测：step0 色板 4 行 + 标题 + 胶囊总高约 774dp，短屏 640dp 下底部胶囊被
# 布局溢出裁出视口，dump 语义树里没有胶囊节点，点击落点落在色板上无法前进。
# 因此 step1 选图标 / step2 完成态在当前构建不可达（线 B Onboarding 布局问题），
# 记 MISSING；用「跳过」钮（desc=跳过，树内可见）落持久化标记进仪表板。
# =============================================================================
shot "onboarding-color" "选择你的颜色" "引导 step0 选颜色"
mark_unreachable "onboarding-icon" "选择你的应用图标" "不可达：step0 底部「下一步」胶囊被布局溢出裁出视口，dump 无节点、点击落空；属 Onboarding 布局问题（线 B），修布局后补拍"
mark_unreachable "onboarding-done" "设置完成" "不可达：依赖 step1 前进，step1 不可达；同上"
tap_node "跳过" || true
sleep "$SETTLE"; dump_state

# =============================================================================
# 二、底部三 tab + 任务总览五子页
# =============================================================================
ensure_app
shot "dashboard" "仪表板" "仪表板主界面"

# 折射放大图 1：底栏导航 pill（展开态），×3 裁 22,761,276x62 dp，
# 检查 pill 边缘背景文字/图形的折射位移；static 档下同时核验描边 + 高光层次（非灰块）。
shot_zoom "nav-pill" "仪表板" 22 761 276 62 3.0 \
  "底栏 pill 放大（$GLASS_TIER 档）"

# 换 tab 帧序列：Dashboard → 任务，每 8 帧抽 1 张，核验选中片中段拉伸。
capture_tab_sequence

tap_node "任务" || true
ensure_app
shot "tasks" "任务" "任务总览（四宫格 + 已删除）"

# 任务页顶栏核验：应只有右上头像圆钮，不得出现活动页专属的日历/分享/加号胶囊。
TOPBAR_OK=1
for f in 日历 分享 添加; do
  if grep -q "content-desc=\"$f\"" "$STATE_XML" 2>/dev/null; then TOPBAR_OK=0; fi
done
shot "tasks-topbar" "任务" "任务页顶栏核验：仅头像圆钮；串台标记=$TOPBAR_OK"

tap_node "今日" || true
ensure_app
shot "tasks-today" "今日" "任务子页：今日"
tap_node "返回" || true

tap_node "即将到期" || true
ensure_app
shot "tasks-due" "即将到期" "任务子页：即将到期"
tap_node "返回" || true

tap_node "全部" || true
ensure_app
shot "tasks-all" "全部任务" "任务子页：全部"
tap_node "返回" || true

tap_node "已完成" || true
ensure_app
shot "tasks-done" "已完成" "任务子页：已完成"
tap_node "返回" || true

tap_node "已删除" || true
ensure_app
shot "tasks-deleted" "已删除" "任务子页：已删除（回收站）"
tap_node "返回" || true

# =============================================================================
# 三、活动页：初始（展开态胶囊）/ 中途 / 滚到底（合并态胶囊）
# =============================================================================
tap_node "活动" || true
ensure_app
shot "activity-top" "每日目标" "活动页初始帧；底部胶囊为展开态"

# 折射放大图 2：活动页顶栏工具胶囊（日历/分享/添加/更多），×3 裁 228,56,140x46 dp。
shot_zoom "act-topbar" "每日目标" 228 56 140 46 3.0 \
  "活动页顶栏胶囊放大（$GLASS_TIER 档）"

swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 280
shot "activity-mid" "概要" "活动页滚动中途帧（卡片穿过日期条）"

# 防回归（双顶栏 P0）：再上滑一段确保滚过 56dp 吸顶阈值（≥300dp），
# dump 层级后断言头像圆钮与胶囊四钮各只出现一套；不符即 exit 1。
swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 200
dump_state
assert_activity_topbar_single
shot "activity-topbar" "概要" "双顶栏断言帧：头像×1、日历/分享/添加/更多各×1"

swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 280
shot "activity-bottom" "时间线" "活动页滚到底；底部胶囊为合并态"

# =============================================================================
# 四、分享 sheet（四页 HorizontalPager：引语 / 圆环 / 进度 / 月报）
# =============================================================================
tap_node "分享" || true
ensure_app
dump_state
if state_has "分享活动"; then
  shot "share-quote" "全新的开始" "分享 pager 第 1/4 页：引语卡"

  pager_step() {
    local before after
    before="$(current_md5)"
    swipe_px "$((PHYS_W*7/10))" "$((PHYS_H*45/100))" "$((PHYS_W*3/10))" "$((PHYS_H*45/100))" 350
    after="$(current_md5)"
    dump_state
    if ! state_has "分享活动"; then
      echo "[shots] WARN: 翻页后分享 sheet 已关闭"
    elif [ "$before" = "$after" ]; then
      echo "[shots] WARN: pager 前后帧相同"
    fi
  }

  pager_step
  shot "share-ring" "今天" "分享 pager 第 2/4 页：同心圆环 + 台灯"
  pager_step
  shot "share-progress" "准备开始今天的专注之旅" "分享 pager 第 3/4 页：进度圆环卡"
  pager_step
  shot "share-month" "专注时间" "分享 pager 第 4/4 页：当月月报卡"
  back_if_overlay "分享活动"
else
  shot "share-quote" "分享活动" "未到达：分享 sheet 未打开"
fi

# =============================================================================
# 五、添加活动全屏页（七态）
# 可达性：
#   - 默认 / 开始滚轮 / 结束滚轮：DateRow 行有 clickable，可达。
#   - 类型菜单 / 长休 / 短休：类型行当前未挂 clickable（线 B P0 修），KIND_MENU
#     仅 initialOverlay 测试参数可触发；本轮记 MISSING，不占位充数。
#   - 放弃更改：需脏态；时间线拖拽打脏后点左上关闭。
# =============================================================================
tap_node "添加" || true
ensure_app
shot "add-default" "添加" "添加活动态 1/7：默认（Focus，无浮层）"

# 态 2：开始时间滚轮（第一个 HH:MM 时间胶囊）
box="$(find_nth_regex '^\d{1,2}:\d{2}$' 1)"
if [ -n "$box" ]; then
  set -- $box; x1=$1; y1=$2; x2=$3; y2=$4
  x=$(((x1+x2)/2)); y=$(((y1+y2)/2))
  echo "[shots] tap 开始时间胶囊 @ ($x,$y)"
  "$ADB" shell input tap "$x" "$y"
  sleep "$SETTLE"; dump_state
fi
shot "add-wheel-start" "添加" "添加活动态 2/7：开始时间滚轮"
back_if_overlay "添加"

# 态 3：结束时间滚轮（第二个 HH:MM 时间胶囊）
box="$(find_nth_regex '^\d{1,2}:\d{2}$' 2)"
if [ -n "$box" ]; then
  set -- $box; x1=$1; y1=$2; x2=$3; y2=$4
  x=$(((x1+x2)/2)); y=$(((y1+y2)/2))
  echo "[shots] tap 结束时间胶囊 @ ($x,$y)"
  "$ADB" shell input tap "$x" "$y"
  sleep "$SETTLE"; dump_state
fi
shot "add-wheel-end" "添加" "添加活动态 3/7：结束时间滚轮"
back_if_overlay "添加"

mark_unreachable "add-kind-menu" "Focus 时段" "不可达：类型行未挂 clickable（线 B P0）；KIND_MENU 仅 initialOverlay 测试参数可触发"
mark_unreachable "add-long" "长时间休息" "不可达：依赖类型下拉菜单，菜单无生产入口"
mark_unreachable "add-short" "短暂休息" "不可达：依赖类型下拉菜单，菜单无生产入口"

# 态 7：放弃更改胶囊 —— 时间线拖拽打脏态，再点左上关闭。
swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2+40))" "$((PHYS_H*3/4))" 200
tap_node "关闭" || true
shot "add-discard" "放弃更改" "添加活动态 7/7：放弃更改确认胶囊"
back_if_overlay "放弃更改"

# =============================================================================
# 六、计时器面板（胶囊「…」钮；钮无语义描述，按胶囊时钟文本 bounds 定位后
# 点其右侧圆点区）
# =============================================================================
box="$(find_nth_regex '^\d{1,2}:\d{2}$' 1)"
if [ -n "$box" ]; then
  set -- $box; x1=$1; y1=$2; x2=$3; y2=$4
  x=$((x2 + 17)); y=$(((y1+y2)/2))
  echo "[shots] tap 胶囊圆点区 @ ($x,$y)"
  "$ADB" shell input tap "$x" "$y"
  sleep "$SETTLE"; dump_state
fi
shot "timer-sheet" "计时器" "全屏计时器面板"
tap_node "关闭" || true

# =============================================================================
# 七、设置页
# =============================================================================
tap_node "设置" || true
ensure_app
shot "settings" "设置" "设置页"
tap_node "关闭" || true

# =============================================================================
# 八、年度概览（近期活动卡头部右侧「全部」尾钮）
# =============================================================================
tap_node "全部" || true
ensure_app
shot "year-overview" "十二月" "年度概览整页（12 个月行）"
back_if_overlay "年度"

# ---- 性能采样（gfxinfo） -----------------------------------------------------
# 首帧耗时 / 滚动帧率：从 dumpsys gfxinfo 取 Janky frames / 每帧耗时直方图；
# 本机无设备不出数，CI 跑完后人工/脚本读 gfxinfo.txt 核验滚动 ≥55fps；未取到则标“待 CI 实测”，不编数字。
"$ADB" shell dumpsys gfxinfo "$PACKAGE" > "$OUT/gfxinfo.txt" 2>/dev/null || true
if [ ! -s "$OUT/gfxinfo.txt" ]; then
  echo "[shots] WARN: gfxinfo 无输出，帧率/首帧耗时待 CI 实测"
fi

# static 降级档复核（API <31 路径在 API 34 上强制复现）：
# 放大图需可见 1dp 亮/暗描边 + 对角高光带 + 半透明白罩，禁止退化成纯灰块。
if [ "$GLASS_TIER" = "static" ]; then
  echo "[shots] static 档复核清单：1dp 描边可见 / InnerShadow 内描边可见 / 高光带可见 / 非纯灰块；详见 zoom-*.png"
fi

# ---- 崩溃缓冲核验 ------------------------------------------------------------
"$ADB" logcat -d -b crash > "$OUT/crash-buffer.txt" 2>/dev/null || true
"$ADB" logcat -d '*:E' > "$OUT/errors.txt" 2>/dev/null || true

if grep -qE "FATAL EXCEPTION|ANR in|Signal 11" "$OUT/crash-buffer.txt" 2>/dev/null; then
  echo "[shots] FATAL: crash buffer 非空"
  exit 1
fi

# ---- md5 去重门槛 ------------------------------------------------------------
echo "[shots] md5 去重检查"
: > "$DUPLICATES"
declare -A SEEN
DUP=0
for f in "$OUT"/*.png; do
  [ -e "$f" ] || continue
  m="$(md5sum "$f" | cut -d' ' -f1)"
  if [ -n "${SEEN[$m]:-}" ]; then
    echo "$m  ${SEEN[$m]}  ==  $f" | tee -a "$DUPLICATES"
    DUP=1
  else
    SEEN[$m]="$f"
  fi
done

UNIQUE="$(md5sum "$OUT"/*.png 2>/dev/null | awk '{print $1}' | sort -u | wc -l)"
TOTAL="$(ls "$OUT"/*.png 2>/dev/null | wc -l)"
echo "[shots] 共 $TOTAL 张 PNG，唯一 md5 $UNIQUE 个"

echo "[shots] done. manifest: $MANIFEST"
column -t -s $'\t' "$MANIFEST" || true

if [ "$DUP" -ne 0 ]; then
  echo "[shots] FATAL: 存在重复画面，去重未通过"
  exit 1
fi

# =============================================================================
# B 线（操控质感）动效帧序列采样 —— 可选，B_MOTION_SAMPLE=1 时启用。
# 仅在有连接设备时出帧；本机无 KVM/adb 不出图，触觉/帧率留 CI 实测，不编数字。
# 复用现有 tap_node / swipe_px / manifest / SHOT_TMP；不改动 A 线已加的采样函数。
# =============================================================================

# 推入转场帧序列：仪表板 → 设置，核验新页 100%→0% 滑入、旧页 0→-25%、暗幕 0→0.08。
capture_push_sequence() {
  local vid="$OUT/b_push.mp4" seqdir="$OUT/seq-push"
  mkdir -p "$seqdir"
  echo "[shots] 录制推入转场帧序列（仪表板 → 设置）"
  "$ADB" shell screenrecord --time-limit 3 --size 1080x2400 /sdcard/_b_push.mp4 >/dev/null 2>&1 &
  local rec=$!
  sleep 0.6
  tap_node "设置" || true
  sleep 2.4
  wait "$rec" 2>/dev/null || true
  "$ADB" pull /sdcard/_b_push.mp4 "$vid" >/dev/null 2>&1 || true
  if [ -s "$vid" ]; then
    ffmpeg -y -i "$vid" -vf "select='not(mod(n\,8))'" -vsync vfr "$seqdir/frame-%02d.png" >/dev/null 2>&1 || true
    local n; n="$(ls "$seqdir"/*.png 2>/dev/null | wc -l)"
    echo "[shots] 推入帧序列 $n 张 → $seqdir"
    printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "-" "push-sequence" "设置" "1" "-" "$seqdir" "新页滑入/旧页 -25%/暗幕 0.08 帧核验" >> "$MANIFEST"
  else
    echo "[shots] WARN: push 帧序列跳过（screenrecord 无产出，待 CI 复测）"
    mark_unreachable "push-sequence" "设置" "screenrecord 无产出；推入转场帧序列待 CI 复测"
  fi
}

# Sheet 跟手下拉帧序列：活动 → 分享 sheet，核验 offsetY 1:1 跟手、未达阈值回弹。
capture_sheet_drag() {
  local vid="$OUT/b_sheet.mp4" seqdir="$OUT/seq-sheet"
  mkdir -p "$seqdir"
  echo "[shots] 录制 sheet 跟手下拉帧序列（活动 → 分享 sheet）"
  "$ADB" shell screenrecord --time-limit 3 --size 1080x2400 /sdcard/_b_sheet.mp4 >/dev/null 2>&1 &
  local rec=$!
  sleep 0.6
  tap_node "分享" || true
  sleep 1.2
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*1/3))" "$((PHYS_W/2))" "$((PHYS_H*2/3))" 280
  sleep 1.6
  wait "$rec" 2>/dev/null || true
  "$ADB" pull /sdcard/_b_sheet.mp4 "$vid" >/dev/null 2>&1 || true
  if [ -s "$vid" ]; then
    ffmpeg -y -i "$vid" -vf "select='not(mod(n\,8))'" -vsync vfr "$seqdir/frame-%02d.png" >/dev/null 2>&1 || true
    local n; n="$(ls "$seqdir"/*.png 2>/dev/null | wc -l)"
    echo "[shots] sheet 帧序列 $n 张 → $seqdir"
    printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "-" "sheet-sequence" "分享活动" "1" "-" "$seqdir" "跟手下拉/回弹帧核验" >> "$MANIFEST"
  else
    echo "[shots] WARN: sheet 帧序列跳过（screenrecord 无产出，待 CI 复测）"
    mark_unreachable "sheet-sequence" "分享活动" "screenrecord 无产出；sheet 跟手回弹帧序列待 CI 复测"
  fi
}

if [ "${B_MOTION_SAMPLE:-0}" = "1" ]; then
  capture_push_sequence
  capture_sheet_drag
fi
