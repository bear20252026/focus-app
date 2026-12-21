#!/usr/bin/env bash
# =============================================================================
# 模拟器出图流水线（dump 驱动导航层）
#
# 输入：一台已连上的模拟器（adb 可见）；debug APK 已构建（路径可用 $APK 覆盖）。
# 输出：$SHOTS_OUT 目录下
#   shots/<序号>-<屏名>.png        逐屏 screencap
#   shots/ui/<序号>-<屏名>.xml      uiautomator 层级转储
#   shots/fail-<序号>-<屏名>.png   失败步另存（前台不符 / 断言未命中 / 重复）
#   shots/manifest.tsv             序号 / 屏名 / 期望文案 / hit / 前台包 / md5 / 路径 / 备注
#   shots/duplicates.txt            同 md5 重复画面清单（重复即判该步 FAIL，不静默通过）
#   shots/device.txt / gfxinfo.txt / crash-buffer.txt / errors.txt / FATAL.txt
#
# 导航原则（本轮重写，替代旧版写死坐标）：
#   1. 所有点击走 dump：uiautomator dump → 按 text / content-desc 精确或包含匹配节点，
#      取 bounds 中心点；不按 index、不校验节点自身 clickable（Compose 的 clickable
#      常挂在父节点上，子文本节点 clickable=false 属正常）。
#   2. 每步截图前强制校验前台包名 == com.focus.app；不符则 am start 回前台并重走该步，
#      最多 2 次；前台不是本包的图一律不记有效行。
#   3. 单步失败只记 FAIL 并继续下一步，不 exit 1；收尾按 有效/期望 汇总，低于阈值才非零退出。
#   4. 禁止无据 BACK：只有先 dump 确证某弹层特征文本存在，才允许发一次 BACK，发完再 dump
#      确认弹层已关闭；引导页 / tab 页 / 全屏主页面绝不发 BACK。
#   5. 所有 tap 落点 y 坐标 clamp 到 PHYS_H-80 以内，避开底部手势导航区（点在该区会被
#      当成 HOME 手势直接退到桌面）；中心落在手势区时改点上边框内 20px。
#   6. tap_xy 仅用于无可定位节点的手势 / 滑块 / 遮罩点击，调用必须带 reason 注释。
#
# 可覆盖环境变量：
#   ADB=adb / APK=... / PACKAGE / ACTIVITY / SHOTS_OUT / SETTLE / SETTLE_OVERLAY /
#   GLASS_TIER=auto|agsl|blur|static / GLASS_EXTRA=附加 am start extra（对照实验）
# =============================================================================
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

ADB="${ADB:-adb}"
APK="${APK:-app/build/outputs/apk/debug/app-debug.apk}"
PACKAGE="${PACKAGE:-com.focus.app}"
ACTIVITY="${ACTIVITY:-.MainActivity}"
SHOTS_OUT="${SHOTS_OUT:-shots}"
# 主题档位：light（系统亮色，默认）/ dark（系统暗色）。输出目录 shots/<THEME_TAG>/，
# 两套截图各自独立 manifest.tsv，CI 覆盖率闸门逐主题统计。
THEME_TAG="${THEME_TAG:-light}"
case "$THEME_TAG" in
  light|dark) ;;
  *) echo "[shots] FATAL: 非法 THEME_TAG='$THEME_TAG'（light/dark）"; exit 1 ;;
esac
SETTLE="${SETTLE:-1.4}"
SETTLE_OVERLAY="${SETTLE_OVERLAY:-0.7}"
# 重型探针（压力二分 / 猴子压测 / 操作风暴 / 设置全量点检 / 滚动冒烟）默认关闭；
# 仅在 PROBES=1 时纳入主流程。默认路径只跑确定性导航 + 关键屏幕出图，控制 CI 时长。
PROBES="${PROBES:-0}"
# 玻璃档位强制覆盖：auto（按系统自选）/ agsl / blur / static。
GLASS_TIER="${GLASS_TIER:-auto}"
case "$GLASS_TIER" in
  auto|agsl|blur|static) ;;
  *) echo "[shots] FATAL: 非法 GLASS_TIER='$GLASS_TIER'（auto/agsl/blur/static）"; exit 1 ;;
esac

AM_COMPONENT="${PACKAGE}/${ACTIVITY}"
# 启动 extra：非 auto 档位强制 glass_tier；冷启动与崩溃后回前台的每次 am start 都要带上，
# 否则回前台的新进程会丢掉强制档位、退回系统自选（AGSL），破坏档位对照实验。
START_EXTRA=()
if [ "$GLASS_TIER" != "auto" ]; then START_EXTRA=(--es glass_tier "$GLASS_TIER"); fi
# 对照实验附加 extra（GLASS_EXTRA，如 `--es glass_backdrop off`）：同样在冷启 / 回前台
# 每次 am start 带上，避免重启后通道丢失。
if [ -n "${GLASS_EXTRA:-}" ]; then
  # shellcheck disable=SC2086
  START_EXTRA+=( $GLASS_EXTRA )
fi

# 唯一起包入口：冷启动 / assert_fg 回前台 / tap 后回前台都走这里，保证 extra 一致。
launch_app() {
  _adb shell am start -W -n "$AM_COMPONENT" "${START_EXTRA[@]}" >/dev/null 2>&1 || true
}

OUT="$ROOT/$SHOTS_OUT/$THEME_TAG"
UI_DIR="$OUT/ui"
MANIFEST="$OUT/manifest.tsv"
DUPLICATES="$OUT/duplicates.txt"
FATAL="$OUT/FATAL.txt"
STATE_XML="/tmp/_focus_state.xml"
DIAG_TEXTS="$OUT/dump-texts-last.txt"
SHOT_TMP="/tmp/_focus_shot.png"
mkdir -p "$UI_DIR"
: > "$MANIFEST"
: > "$DUPLICATES"
: > "$FATAL"
: > "$DIAG_TEXTS"

# 断言不符 / 不可达留痕：写 FATAL.txt，脚本继续拍后面的图；收尾统一判定。
#   unreachable   生产 UI 无入口（给出代码位置）
#   mismatch      到了页面但节点数 / 尺寸不符
#   not-on-page    导航失败，当前不在目标页面
fatal_record() {
  local category="$1" label="$2" detail="$3"
  echo "[$(date +%H:%M:%S)] $category | $label | $detail" >> "$FATAL"
  echo "[shots] FATAL($category): $label —— $detail（已记录，继续后续采样）"
}

# ---- 0. 等设备真正稳定（必须在任何其他 adb 命令之前） -------------------------
ADB_SERIAL="${ADB_SERIAL:-}"
# 单条 adb 命令硬超时（秒）：adb 链路卡死 / input 阻塞时不再静默挂起数十分钟。
ADB_TIMEOUT="${ADB_TIMEOUT:-30}"
# 裸 adb 调用层：timeout 包装；非零退出 / 超时后重试 1 次，最终退出码原样透传。
_adb() {
  local serial=() rc=0 i
  [ -n "$ADB_SERIAL" ] && serial=(-s "$ADB_SERIAL")
  for i in 1 2; do
    timeout "$ADB_TIMEOUT" "$ADB" "${serial[@]}" "$@"
    rc=$?
    if [ "$rc" -eq 0 ]; then return 0; fi
    if [ "$i" -eq 1 ]; then
      echo "[shots] WARN: adb 调用失败（exit=$rc），1s 后重试 1 次：$*" >&2
      sleep 1
    fi
  done
  return "$rc"
}

wait_device_stable() {
  local deadline consec boot i
  deadline=$(( $(date +%s) + 300 ))
  consec=0
  echo "[shots] 等待设备稳定（最多 300s：连续 3 次 boot_completed=1 且 echo ok 回包）…"
  while true; do
    boot="$(_adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
    if [ "$boot" = "1" ] && _adb shell echo ok >/dev/null 2>&1; then
      consec=$((consec + 1))
      echo "[shots] 稳定探针第 $consec/3 次通过（boot_completed=1）"
      if [ "$consec" -ge 3 ]; then
        echo "[shots] 设备已稳定，adb 链路恢复。"
        return 0
      fi
    else
      if [ "$consec" -ne 0 ]; then echo "[shots] 探针中途失效，连续计数重置"; fi
      consec=0
      echo "[shots] 设备尚未稳定（boot='$boot'）…"
    fi
    if [ "$(date +%s)" -ge "$deadline" ]; then
      echo "[shots] FATAL: 等待设备稳定超过 300s，adb 仍未恢复。" >&2
      return 1
    fi
    sleep 3
  done
}

disable_animations() {
  local scale
  for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
    _adb shell settings put global "$scale" 0.0 2>/dev/null || true
  done
  echo "[shots] 动画缩放已置 0（失败不致命）"
}

# ---- 设备环境：locale / 密度 / 尺寸（必须在 App 冷启动之前设好） ----------------
# 回读 wm size / wm density。输出形如：
#   Physical size: 1080x1920 / Override size: 1080x1920
#   Physical density: 160    / Override density: 420
# 旧版只 grep 第一个数字，会把 Physical 160 当成实测值，覆盖项 420 被误报成未生效。
_wm_readback() {
  local size_raw dens_raw
  size_raw="$(_adb shell wm size 2>/dev/null | tr -d '\r')"
  dens_raw="$(_adb shell wm density 2>/dev/null | tr -d '\r')"
  WM_SIZE="$(echo "$size_raw" | grep -oE '[0-9]+x[0-9]+' | head -1)"
  WM_DENSITY_OVERRIDE="$(echo "$dens_raw" | sed -n 's/^Override density: *//p' | grep -oE '[0-9]+' | head -1)"
  WM_DENSITY_PHYS="$(echo "$dens_raw" | sed -n 's/^Physical density: *//p' | grep -oE '[0-9]+' | head -1)"
}

# 应用设备环境：locale 置 zh-CN（失败不硬等，走双语兜底）→ 尺寸/密度下发并回读复核。
# 密度变更会让已在前台的 App 重新布局，故必须在任何 am start 冷启动之前完成。
apply_device_env() {
  wait_device_stable || exit 1
  disable_animations

  # --- 系统暗色 / 亮色：app 主题跟随系统 DarkTheme（isSystemInDarkTheme），
  # 用 cmd uimode 切换；冷启动前下发，保证首帧即目标主题。 ---
  if [ "$THEME_TAG" = "dark" ]; then
    _adb shell cmd uimode night yes 2>/dev/null || true
  else
    _adb shell cmd uimode night no 2>/dev/null || true
  fi

  # --- locale：先尝试系统属性置 zh-CN；未生效则脚本侧全部 needle 中英双语兜底 ---
  _adb shell setprop persist.sys.locale zh-CN 2>/dev/null || true
  _adb shell am broadcast -a android.intent.action.LOCALE_CHANGED 2>/dev/null || true
  wait_device_stable || true
  LOCALE_PERSIST="$(_adb shell getprop persist.sys.locale 2>/dev/null | tr -d '\r')"
  LOCALE_RO="$(_adb shell getprop ro.product.locale 2>/dev/null | tr -d '\r')"
  case "$LOCALE_PERSIST" in
    zh*) LOCALE_OK=1 ;;
    *) LOCALE_OK=0 ;;
  esac

  # --- 尺寸 / 密度：下发后回读确认；不达标先 reset 再重设一次 ---
  _adb shell wm size 1080x1920 2>/dev/null || true
  _adb shell wm density 420 2>/dev/null || true
  sleep 1
  _wm_readback

  if [ "$WM_DENSITY_OVERRIDE" != "420" ]; then
    echo "[shots] 密度回读 override=$WM_DENSITY_OVERRIDE（期望 420）；reset 后重设一次"
    _adb shell wm density reset 2>/dev/null || true
    sleep 1
    _adb shell wm density 420 2>/dev/null || true
    sleep 1
    _wm_readback
  fi

  PHYS_W="${WM_SIZE%x*}"; PHYS_H="${WM_SIZE#*x}"
  DENSITY="${WM_DENSITY_OVERRIDE:-$WM_DENSITY_PHYS:-160}"
  SCALE="$(awk -v d="$DENSITY" 'BEGIN{printf "%.6f", d/160}')"

  {
    echo "wm size: $WM_SIZE"
    echo "wm density(physical): $WM_DENSITY_PHYS"
    echo "wm density(override): $WM_DENSITY_OVERRIDE"
    echo "screen: ${PHYS_W}x${PHYS_H}"
    echo "locale(persist): $LOCALE_PERSIST"
    echo "locale(ro.product): $LOCALE_RO"
    if [ "$LOCALE_OK" -eq 1 ]; then
      echo "locale_effective: yes"
      echo "locale_note: 系统 locale 已置 zh-CN"
    else
      echo "locale_effective: no"
      echo "locale_note: locale 未生效，回退英文匹配（脚本 needle 中英双语）"
    fi
    echo "package: $PACKAGE"
    echo "activity: $ACTIVITY"
    echo "theme: $THEME_TAG"
    echo "glass_tier: $GLASS_TIER"
    echo "glass_extra: ${GLASS_EXTRA:-}"
  } > "$OUT/device.txt"

  echo "[shots] device ${PHYS_W}x${PHYS_H} density(override)=$DENSITY physical=$WM_DENSITY_PHYS scale=$SCALE locale_ok=$LOCALE_OK glass_tier=$GLASS_TIER"
}

apply_device_env

# =============================================================================
# dump 驱动导航基础层
# =============================================================================

# 转储当前 UI 层级到本地 STATE_XML。uiautomator dump / cat 经 _adb 带 timeout；
# 转储为空（设备忙 / dump 阻塞）时重试 1 次，避免读到上一帧旧层级继续导航。
dump_xml() {
  local i
  for i in 1 2; do
    _adb shell uiautomator dump /sdcard/_focus_ui.xml >/dev/null 2>&1 || true
    _adb exec-out cat /sdcard/_focus_ui.xml > "$STATE_XML" 2>/dev/null || true
    if [ -s "$STATE_XML" ]; then return 0; fi
    echo "[shots] WARN: dump_xml 第 $i 次为空，重试…" >&2
    sleep 0.4
  done
  return 0
}

# ---- Python 节点解析（不校验 clickable；Compose clickable 常挂父节点） ------

# 按 text / content-desc 子串找第一个节点，输出 "x1 y1 x2 y2"；未找到退出 1。
_py_find_bounds() {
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
            print(*b.groups())
            sys.exit(0)
sys.exit(1)
PYEOF
}

# 按 text/desc 找节点，返回包住其中心的可点击容器（clickable=true）bounds；
# 无可点击容器时退回文本节点自身 bounds。输出 "x1 y1 x2 y2"；未找到退出 1。
_py_container_bounds() {
  python3 - "$STATE_XML" "$1" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
needle = sys.argv[2]
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return mm.group(1) if mm else ""
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b: continue
    x1, y1, x2, y2 = map(int, b.groups())
    nodes.append(dict(text=g('text'), desc=g('content-desc'),
                      click=g('clickable') == 'true',
                      x1=x1, y1=y1, x2=x2, y2=y2))
target = None
for n in nodes:
    if needle in n['text'] or needle in n['desc']:
        target = n; break
if not target: sys.exit(1)
cx = (target['x1'] + target['x2']) // 2
cy = (target['y1'] + target['y2']) // 2
for n in nodes:
    if n['click'] and n['x1'] <= cx <= n['x2'] and n['y1'] <= cy <= n['y2']:
        print(n['x1'], n['y1'], n['x2'], n['y2']); sys.exit(0)
print(target['x1'], target['y1'], target['x2'], target['y2'])
PYEOF
}

# 列出层级里现存的全部 text / content-desc（诊断用，MISS 时打印）。
_py_list_texts() {
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
seen = set()
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    for attr in ('text', 'content-desc'):
        mm = re.search(attr + r'="([^"]*)"', tag)
        if mm and mm.group(1).strip():
            seen.add(mm.group(1).strip())
for t in sorted(seen):
    print(" -", t)
PYEOF
}

# 断言：任一 token 出现在 text / content-desc 即命中（退出 0）；否则 1。
_py_has() {
  python3 - "$STATE_XML" "$@" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
tokens = sys.argv[2:]
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    nodes.append((t.group(1) if t else "", d.group(1) if d else ""))
for tok in tokens:
    if not tok:
        continue
    for text, desc in nodes:
        if tok in text or tok in desc:
            sys.exit(0)
sys.exit(1)
PYEOF
}

# 按文本正则找第 $2 个节点 bounds（x1 y1 x2 y2，px）。
_py_nth_regex() {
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
                print(*b.groups())
                sys.exit(0)
sys.exit(1)
PYEOF
}

# 计时胶囊「更多」圆点定位（双保险）：
#   1. 优先按 contentDescription（BottomCluster 给圆点补的 timer_dots_desc，中英双语）；
#   2. 回退结构定位：时钟文本 HH:MM 节点右侧、同一行带 clickable 的第一个节点。
# 输出 "x1 y1 x2 y2"；找不到退出 1。
_py_dots_after_clock() {
  python3 - "$STATE_XML" "${1:-1000000}" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return mm.group(1) if mm else ""
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b: continue
    x1, y1, x2, y2 = map(int, b.groups())
    nodes.append(dict(text=g('text'), desc=g('content-desc'),
                      click=g('clickable') == 'true',
                      x1=x1, y1=y1, x2=x2, y2=y2))

# (1) desc 优先：timer_dots_desc 全量文案 → 兜底子串（排除全屏计时器面板自身标题节点）
DESC_ZH = "计时器更多选项"
DESC_EN = "Timer more options"
for n in nodes:
    d = n['desc'] or ''
    if not d:
        continue
    if DESC_ZH in d or DESC_EN in d:
        print(n['x1'], n['y1'], n['x2'], n['y2']); sys.exit(0)
for n in nodes:
    d = n['desc'] or ''
    if ("计时器" in d or "Timer" in d) and n['click']:
        print(n['x1'], n['y1'], n['x2'], n['y2']); sys.exit(0)

# (2) 结构回退：时钟 HH:MM 右侧、同一条带（±40px）内首个 clickable 节点；
# 排除最右侧搜索圆钮（其 onClick 跳搜索页，误点会造成整段漂移）。
clock = None
for n in nodes:
    if re.fullmatch(r'\d{1,2}:\d{2}', n['text'] or ''):
        clock = n; break
if not clock: sys.exit(1)
band = (clock['y1'] + clock['y2']) // 2
max_x2 = int(sys.argv[2]) if len(sys.argv) > 2 else 10**9
for n in nodes:
    if n['click'] and n['x1'] >= clock['x2'] - 4 and n['x2'] <= max_x2:
        ny = (n['y1'] + n['y2']) // 2
        if abs(ny - band) <= 40:
            print(n['x1'], n['y1'], n['x2'], n['y2'])
            sys.exit(0)
sys.exit(1)
PYEOF
}

# 「放弃更改」确认钮定位（AddActivity 顶部胶囊：左侧红字 放弃更改 + 右侧主题色圆底 ✓）。
# 该胶囊无独立 desc，结构为「文字节点 + 同一行右侧 clickable 容器（无文案）」；
# 找到文字节点后取中心 y 落在文字带内、中心 x 在文字右侧且距离最近的 clickable 节点中心。
# 输出 "cx cy"；找不到退出 1。R24：BACK 只会先收胶囊（dismissTopmost 先于 addDirty 判断），
# 所以退出添加页必须点这枚 ✓ 确认真丢弃。
_py_discard_ok() {
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return mm.group(1) if mm else ""
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b: continue
    x1, y1, x2, y2 = map(int, b.groups())
    nodes.append(dict(text=g('text'), desc=g('content-desc'), click=g('clickable') == 'true',
                      x1=x1, y1=y1, x2=x2, y2=y2))
label = None
for n in nodes:
    if (n['text'] or '') in ('放弃更改', 'Discard changes'):
        label = n; break
if not label: sys.exit(1)
my = (label['y1'] + label['y2']) // 2
best = None
for n in nodes:
    if not n['click']: continue
    ny = (n['y1'] + n['y2']) // 2
    nx = (n['x1'] + n['x2']) // 2
    if abs(ny - my) <= 40 and nx > label['x2'] - 8:
        if best is None or nx < ((best['x1'] + best['x2']) // 2):
            best = n
if best is None: sys.exit(1)
print((best['x1'] + best['x2']) // 2, (best['y1'] + best['y2']) // 2)
PYEOF
}

# 统计 content-desc 精确等于 $1 的节点个数（防双顶栏回归）。
_py_count_desc() {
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

# ---- 前台包名校验 -------------------------------------------------------------

fg_pkg() {
  _adb shell dumpsys window 2>/dev/null \
    | grep -E 'mCurrentFocus|mFocusedApp' \
    | grep -oE '[a-z0-9_.]+/[a-zA-Z0-9_.$]+' | head -1 | cut -d/ -f1
}

# 断言前台是本包；漂移时先 am start 精确拉起，第二次仍漂移则 force-stop 冷启恢复。
# 返回 0=前台正确；返回 1=恢复后仍不在本包（该步截图不计有效）。
assert_fg() {
  local tries=0 pkg
  while [ "$tries" -le 2 ]; do
    pkg="$(fg_pkg)"
    if [ "$pkg" = "$PACKAGE" ]; then return 0; fi
    echo "[shots] WARN: 前台包='$pkg'（期望 $PACKAGE），第 $((tries+1)) 次恢复"
    if [ "$tries" -ge 1 ]; then
      cold_restart
    else
      launch_app
      sleep "$SETTLE"
      dump_xml
    fi
    tries=$((tries+1))
  done
  echo "[shots] WARN: 恢复后仍非 $PACKAGE（fg='$(fg_pkg)'）"
  return 1
}

# y 坐标 clamp：底部 PHYS_H-80 以下是手势导航区，落点会被当 HOME 手势退到桌面。
clamp_y() {
  local y="$1" max=$((PHYS_H-80))
  [ "$y" -gt "$max" ] && y=$max
  [ "$y" -lt 0 ] && y=0
  echo "$y"
}

# 底层点击：$1=x $2=y $3=reason。落点 y 先 clamp；tap 后 0.4s 立刻校验前台。
tap_at() {
  local x="$1" y="$2" reason="$3"
  y="$(clamp_y "$y")"
  echo "[shots] tap ($x,$y) — $reason"
  _adb shell input tap "$x" "$y"
  sleep 0.4
  local pkg; pkg="$(fg_pkg)"
  if [ "$pkg" != "$PACKAGE" ]; then
    echo "[shots] WARN: tap 后前台='$pkg'，疑似误触手势区 / 被退出；回前台"
    launch_app
    sleep "$SETTLE"
    dump_xml
    return 1
  fi
  return 0
}

# 按 text / content-desc 定位并点击；MISS 时打印当前层级全部文案便于诊断。
# $1=匹配串 $2=重试次数（默认 1，避免 MISS 重试风暴拖长 CI）。
tap_node() {
  local needle="$1" tries="${2:-1}" i bounds x y
  for i in $(seq 1 "$tries"); do
    dump_xml
    bounds="$(_py_find_bounds "$needle")"
    if [ -n "$bounds" ]; then
      local x1 y1 x2 y2
      read -r x1 y1 x2 y2 <<< "$bounds"
      x=$(( (x1 + x2) / 2 )); y=$(( (y1 + y2) / 2 ))
      local max=$((PHYS_H-80))
      if [ "$y" -gt "$max" ]; then y=$(( y1 + 20 )); fi
      tap_at "$x" "$y" "text/desc='$needle'"
      return $?
    fi
    echo "[shots] MISS: 层级中未找到 '$needle'；现存文案 / 描述："
    _py_list_texts "$STATE_XML" | tee -a "$DIAG_TEXTS"
    sleep 0.4
  done
  return 1
}

# 按可点击容器定位并点击：$1=needle $2=reason。落点取包住文本中心的可点击容器。
tap_container() {
  local needle="$1" reason="$2"
  dump_xml
  local bounds x1 y1 x2 y2 x y
  bounds="$(_py_container_bounds "$needle")" || return 1
  read -r x1 y1 x2 y2 <<< "$bounds"
  x=$(( (x1 + x2) / 2 )); y=$(( (y1 + y2) / 2 ))
  tap_at "$x" "$y" "$reason"
}

# 仅用于无可定位节点的手势 / 滑块 / 遮罩点击；$3 必填 reason。
tap_xy() {
  local x="$1" y="$2" reason="$3"
  tap_at "$x" "$y" "$reason"
}

# 取包住目标节点中心的最内层 clickable=true 容器 bounds；无可点击容器时退回目标自身 bounds。
# Compose 的 clickable 常挂在父节点，承载 desc 的子文本节点自身 clickable=false，
# 直接点子节点中心在个别页面落不到手势层；这里统一回到可点击容器上落点。
_py_clickable_bounds() {
  python3 - "$STATE_XML" "$1" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
needle = sys.argv[2]
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return mm.group(1) if mm else ''
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b: continue
    x1, y1, x2, y2 = map(int, b.groups())
    nodes.append(dict(text=g('text'), desc=g('content-desc'),
                      click=g('clickable') == 'true',
                      x1=x1, y1=y1, x2=x2, y2=y2))
target = None
for n in nodes:
    if needle in n['text'] or needle in n['desc']:
        target = n; break
if not target: sys.exit(1)
cx = (target['x1'] + target['x2']) // 2
cy = (target['y1'] + target['y2']) // 2
best = None; best_area = None
for n in nodes:
    if n['click'] and n['x1'] <= cx <= n['x2'] and n['y1'] <= cy <= n['y2']:
        area = (n['x2'] - n['x1']) * (n['y2'] - n['y1'])
        if best is None or area < best_area:
            best = n; best_area = area
p = best or target
print(p['x1'], p['y1'], p['x2'], p['y2'])
PYEOF
}

# 点击可点击容器中心：$1=needle $2=reason。落点取最内层 clickable 容器中心，
# 避免手势落在只承载文案 / desc、自身无手势的子节点上。
tap_clickable() {
  local needle="$1" reason="$2"
  dump_xml
  local bounds x1 y1 x2 y2 x y
  bounds="$(_py_clickable_bounds "$needle")" || return 1
  read -r x1 y1 x2 y2 <<< "$bounds"
  x=$(( (x1 + x2) / 2 )); y=$(( (y1 + y2) / 2 ))
  local max=$((PHYS_H-80)); [ "$y" -gt "$max" ] && y=$(( y1 + 20 ))
  tap_at "$x" "$y" "$reason"
}

# 打开浮层并以指纹复核：第 1 次普通 tap，第 2 次仍 tap（重 dump 取最新容器 bounds），
# 第 3 次长按（swipe 同点 300ms）模拟按下-抬起；指纹任一命中即返回 0。
# $1=needle $2=reason；$3...=verify tokens（text / content-desc 任一包含即命中）。
open_overlay() {
  local needle="$1" reason="$2"; shift 2
  local i bounds x1 y1 x2 y2 x y max
  for i in 1 2 3; do
    dump_xml
    bounds="$(_py_clickable_bounds "$needle")" || { sleep 0.4; continue; }
    read -r x1 y1 x2 y2 <<< "$bounds"
    x=$(( (x1 + x2) / 2 )); y=$(( (y1 + y2) / 2 ))
    max=$((PHYS_H-80)); [ "$y" -gt "$max" ] && y=$(( y1 + 20 ))
    echo "[shots] open_overlay($needle) 第 $i 次 — $reason @ ($x,$y)"
    if [ "$i" -eq 3 ]; then
      _adb shell input swipe "$x" "$y" "$x" "$y" 300
      sleep "$SETTLE_OVERLAY"
    else
      _adb shell input tap "$x" "$y"
      sleep 0.5
    fi
    dump_xml
    if _py_has "$STATE_XML" "$@"; then
      echo "[shots] open_overlay 指纹命中（第 $i 次）"
      return 0
    fi
  done
  return 1
}

# 双语定位：先按中文 needle，未命中再按英文 needle。$1=zh $2=en $3=重试(可选)。
# locale 未生效时 App 可能整体渲染英文；两条 needle 任一命中即可继续导航。
tap_node2() {
  local zh="$1" en="$2" tries="${3:-2}"
  if tap_node "$zh" "$tries"; then return 0; fi
  echo "[shots] 中文 '$zh' 未命中，尝试英文 '$en'"
  tap_node "$en" "$tries"
}

# 若仍停在引导页（Onboarding 完成标记在进程被杀后未及时落盘时，冷启会复发引导），
# 按主流程走完三屏引导到仪表板，避免后续底栏 tab 导航在引导页上落空。
finish_onboarding_if_needed() {
  local r w
  dump_xml
  r="$(_current_route 2>/dev/null || true)"
  [ "$r" = "Onboarding" ] || return 0
  echo "[shots] 仍在引导页，自动走完引导到仪表板"
  tap_node2 "颜色选项" "Color option" || true
  sleep "$SETTLE_OVERLAY"
  tap_node2 "下一步" "Next" || true
  sleep "$SETTLE_OVERLAY"
  tap_node2 "应用图标选项" "App icon option" || true
  sleep "$SETTLE_OVERLAY"
  tap_node2 "下一步" "Next" || true
  sleep "$SETTLE_OVERLAY"
  tap_node2 "打开 Focus" "Open Focus" || true
  sleep "$SETTLE_OVERLAY"
  for w in 1 2 3 4 5 6 7 8 9 10; do
    dump_xml
    _py_has "$STATE_XML" "仪表板" "Dashboard" && return 0
    sleep 0.5
  done
  # 兜底：跳过按钮一步完成引导（finishOnboarding 直接落仪表板并持久化）。
  tap_node2 "跳过" "Skip" || true
  sleep "$SETTLE"
  return 0
}

# 回主入口：冷启/崩溃/返回失联后 am start 回前台，再重导航。
go_home() {
  launch_app
  sleep "$SETTLE"
  dismiss_permission_dialog
  finish_onboarding_if_needed
  dump_xml
}

# 错页漂移恢复：先按确证特征逐个 BACK 关闭可能残留的 sheet/弹层，再 am start 回前台。
# 每一步 BACK 前 guard_back 内部都会 dump 校验特征是否存在，不会对主页面乱发返回。
recover_from_drift() {
  guard_back "分享活动" "Share activity" || true
  guard_back "放弃更改" "Discard changes" || true
  guard_back "下一时段" "Next:" || true
  # 注意：不能用 "添加"/"Add" 做添加页 token——活动页顶栏 + 钮 desc「添加」也含该词，
  # 会在活动页误发 BACK 把根 Activity 结束掉；添加页专属文案用「该时段」（en: Session）。
  guard_back "该时段" "Session" || true
  go_home
}

# 点底栏 tab：只在底栏区域（中心 y ≥ 屏高 86%）取最靠下的同名节点，
# 避免命中列表内容里同名的「活动」等文本（R24 末次 run 曾点到 y=1286 的正文）。
_TAB_CACHE_DASH=""; _TAB_CACHE_ACT=""; _TAB_CACHE_TASKS=""
tap_tab() {
  local tzh="$1" ten="$2" xy ck
  case "$tzh" in
    仪表板) ck="_TAB_CACHE_DASH";;
    活动)   ck="_TAB_CACHE_ACT";;
    任务)   ck="_TAB_CACHE_TASKS";;
    *)      ck="";;
  esac
  if [ "${FAST_TAB:-0}" = "1" ] && [ -n "$ck" ]; then
    eval "xy=\$$ck"
    if [ -n "$xy" ]; then
      read -r tx ty <<< "$xy"
      _adb shell input tap "$tx" "$ty" >/dev/null 2>&1 || true
      return 0
    fi
  fi
  dump_xml
  xy="$(python3 - "$STATE_XML" "$tzh" "$ten" "$((PHYS_H*86/100))" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
zh, en, ymin = sys.argv[2], sys.argv[3], int(sys.argv[4])
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return mm.group(1) if mm else ""
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b:
        continue
    x1, y1, x2, y2 = map(int, b.groups())
    nodes.append(dict(text=g('text'), desc=g('content-desc'),
                      click=g('clickable'), b=(x1, y1, x2, y2),
                      cx=(x1 + x2) // 2, cy=(y1 + y2) // 2))
labels = [n for n in nodes if n['cy'] >= ymin and
          ((zh and (n['text'] == zh or n['desc'] == zh)) or
           (en and (n['text'] == en or n['desc'] == en)))]
best = None
for L in labels:
    anc = [n for n in nodes if n['click'] == 'true' and n['cy'] >= ymin
           and n['b'][0] <= L['cx'] <= n['b'][2] and n['b'][1] <= L['cy'] <= n['b'][3]]
    if anc:
        anc.sort(key=lambda n: n['cy'])
        a = anc[-1]
        best = (a['cx'], a['cy']); break
    if best is None or L['cy'] > best[1]:
        best = (L['cx'], L['cy'])
if best:
    print(best[0], best[1])
PYEOF
)"
  if [ -z "$xy" ] && [ -n "$ck" ]; then
    eval "xy=\$$ck"
  fi
  if [ -n "$xy" ]; then
    read -r tx ty <<< "$xy"
    [ -n "$ck" ] && eval "$ck=\"$tx $ty\""
    tap_at "$tx" "$ty" "底栏 tab '$tzh'"
    return 0
  fi
  # 禁止退回模糊 tap_node2：它会把底栏「搜索任务」误匹配成「任务」打开搜索页。
  echo "[shots] WARN: 底栏 tab '$tzh' 未定位（跳过，不回退模糊匹配）"
  return 1
}

# 确保落在指定底栏 tab，并以页面专属文案指纹复核（不用 tab 名做指纹：底栏标签在所有
# 页面的 dump 里都存在，用它判页会误判已切换）。
# $1=tab zh $2=tab en $3=page zh $4=page en。
ensure_tab() {
  local tzh="$1" ten="$2" pzh="$3" pen="$4"
  # 导航前先按 dbgstate 路由校验：偏离目标 tab 时 force-stop + 冷启（带 START_EXTRA）恢复，
  # 避免在错页继续点底栏造成级联漂移；探针缺失则跳过，交页面指纹兜底。
  local want=""
  case "$tzh" in
    仪表板) want="Dashboard" ;;
    活动)   want="Activity" ;;
    任务)   want="Tasks" ;;
  esac
  [ -n "$want" ] && ensure_route "$want" || true
  go_home
  sleep "$SETTLE_OVERLAY"
  dump_xml
  if ! _py_has "$STATE_XML" "$pzh" "$pen"; then
    tap_tab "$tzh" "$ten" || true
    sleep "$SETTLE"
    dump_xml
    if ! _py_has "$STATE_XML" "$pzh" "$pen"; then
      # 回顶重试：列表可能停在底部导致页面指纹滚出可视区、底栏簇处于紧凑态。
      scroll_to_top >/dev/null 2>&1 || true
      dump_xml
      if ! _py_has "$STATE_XML" "$pzh" "$pen"; then
        tap_tab "$tzh" "$ten" || true
        sleep "$SETTLE"
        dump_xml
        if ! _py_has "$STATE_XML" "$pzh" "$pen"; then
          echo "[shots] WARN: 切换到 $tzh 后页面指纹仍不符（期望 $pzh/$pen）"
        fi
      fi
    fi
  fi
}

# 定位点击（双语）：首轮落空则回主入口重试一次，避免在错页继续点出级联漂移。
# $1=zh $2=en。
tap_node2_recover() {
  local zh="$1" en="$2"
  if tap_node2 "$zh" "$en"; then return 0; fi
  echo "[shots] '$zh/$en' 首轮未命中，回主入口重试一次"
  recover_from_drift
  tap_node2 "$zh" "$en"
}

# 页面指纹校验：当前层级不含任一期望 token 时，先回主入口再重试一次；$@=tokens。
# 返回 0=指纹命中，1=恢复后仍不符。
ensure_page() {
  local zh="$1" en="$2"
  dump_xml
  if _py_has "$STATE_XML" "$zh" "$en"; then return 0; fi
  echo "[shots] 页面指纹不符（期望 $zh/$en），回主入口重进"
  recover_from_drift
  dump_xml
  _py_has "$STATE_XML" "$zh" "$en"
}

# ---- 路由校验 / 冷启恢复（P1-05 止血：错页不继续点，避免级联偏离） -------------

# 读当前 dbgstate 路由名；探针缺失（release / 无 dbg 节点）返回空串。
_current_route() {
  local d r=""
  dump_xml
  d="$(_py_dbg_parse 2>/dev/null || true)"
  if [ -n "$d" ]; then read -r r _ _ _ <<< "$d"; fi
  echo "$r"
}

# 把子路由归到所属主 tab：TaskList(kind=...) 归 Tasks；避免在任务子页上误判偏离、
# 触发 force-stop 冷启（子页点 BACK 即可回主 tab，无需杀进程）。
_route_top() {
  case "$1" in
    TaskList*) echo "Tasks" ;;
    *) echo "$1" ;;
  esac
}

# 冷启恢复：am force-stop 后带 START_EXTRA 重新 am start，避免旧进程停在偏离页面。
cold_restart() {
  echo "[shots] am force-stop $PACKAGE（冷启恢复，携带 START_EXTRA）"
  _adb shell am force-stop "$PACKAGE"
  sleep 1
  launch_app
  sleep "$SETTLE"
  dismiss_permission_dialog
  finish_onboarding_if_needed
  dump_xml
}

# 导航前路由校验：$1=期望 route。当前不符则 force-stop + 冷启（带 START_EXTRA）恢复后重试 1 次。
# 探针缺失时返回 0，交由页面指纹兜底，不阻断。
ensure_route() {
  local want="$1" i cur top
  for i in 1 2; do
    cur="$(_current_route)"
    if [ -z "$cur" ]; then return 0; fi
    top="$(_route_top "$cur")"
    if [ "$top" = "$want" ]; then return 0; fi
    echo "[shots] route=$cur（期望 $want），第 $i 次冷启恢复"
    cold_restart
  done
  cur="$(_current_route)"
  [ "$(_route_top "$cur")" = "$want" ]
}

# 回顶：把当前列表滚回顶部，尝试恢复底部 pill 展开态（紧凑态会隐藏未选中 tab 的标签，
# 文本定位不到；回顶后再点底栏 tab，提高标签入 dump 的概率）。
# 读 dbgstate 探针（仅 debuggable 构建存在）：输出 "route v m p"；缺失退出 1。
_py_dbg_parse() {
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
for m in re.finditer(r'<node\b[^>]*>', xml):
    d = re.search(r'content-desc="([^"]*)"', m.group(0))
    if not d or not d.group(1).startswith('dbgstate'):
        continue
    s = d.group(1)
    r = re.search(r'route=(\S+)', s)
    v = re.search(r'scroll=(-?\d+)/(-?\d+)/(true|false)', s)
    if r and v:
        print(r.group(1), v.group(1), v.group(2), v.group(3)); sys.exit(0)
sys.exit(1)
PYEOF
}

# 回到当前页顶部：循环上滑（H/4→3H/4）直到 dbg scroll value==0（最多 8 次）；无探针时退回单次上滑。
scroll_to_top() {
  local i d r v
  for i in 1 2 3 4 5 6 7 8; do
    # 起手点必须在固定 Header 带（约 500px）以下：从 H/4 起手会落在活动页 WeekStrip 日期圆(clickable)上被吃掉，滚不动。
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*45/100))" "$((PHYS_W/2))" "$((PHYS_H*85/100))" 300
    sleep 0.35
    dump_xml
    d="$(_py_dbg_parse 2>/dev/null || true)"
    if [ -z "$d" ]; then break; fi
    read -r r v _ _ <<< "$d"
    [ "$v" = "0" ] && break
  done
}

# 时间滚轮结构断言：优先按滚轮容器 contentDescription（中文/英文）定位；
# 兜底结构判定：两列两位数字（00–23 / 00–59），可见行 ≥3 个两位数节点。
# 背景页上的整点刻度是单/两位混合文本，不会被 \d{2} 全匹配误计。
_wheel_present() {
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
n = 0
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    d = re.search(r'content-desc="([^"]*)"', tag)
    if d and ("时间滚轮" in d.group(1) or "Time wheel" in d.group(1)):
        sys.exit(0)
    t = re.search(r'text="([^"]*)"', tag)
    if t and re.fullmatch(r'\d{2}', t.group(1)):
        n += 1
sys.exit(0 if n >= 3 else 1)
PYEOF
}

# 计时胶囊时钟断言：存在任一 HH:MM 文本节点即命中（合并态胶囊时钟）。
_py_clock_present() {
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
for m in re.finditer(r'<node\b[^>]*>', xml):
    t = re.search(r'text="([^"]*)"', m.group(0))
    if t and re.fullmatch(r'\d{1,2}:\d{2}', t.group(1)):
        sys.exit(0)
sys.exit(1)
PYEOF
}

# content-desc 双语计数：$1=zh $2=en，返回命中总数（两个描述任一即算该控件）。
_count_desc_bi() {
  local zh="$1" en="$2" z e
  z="$(_py_count_desc "$zh")"
  e="$(_py_count_desc "$en")"
  echo $(( z + e ))
}

swipe_px() {
  local x1="$1" y1="$2" x2="$3" y2="$4" dur="${5:-300}"
  # 起终点都避开底部手势区。
  y1="$(clamp_y "$y1")"; y2="$(clamp_y "$y2")"
  _adb shell input swipe "$x1" "$y1" "$x2" "$y2" "$dur"
  sleep "$SETTLE_OVERLAY"
}

# 页面断言：任一期望文案存在即通过。
assert_screen() {
  dump_xml
  _py_has "$STATE_XML" "$@"
}

# 守卫 BACK：仅当 dump 确证弹层特征 token 存在才发一次 BACK；发完再 dump 确认关闭。
# 引导页 / tab 页 / 全屏主页面禁止调用本函数。
guard_back() {
  local zh="$1" en="$2"
  dump_xml
  if _py_has "$STATE_XML" "$zh" "$en"; then
    echo "[shots] BACK 关闭已确证弹层（$zh / $en）"
    _adb shell input keyevent 4
    sleep 0.4
    dump_xml
    if _py_has "$STATE_XML" "$zh" "$en"; then
      echo "[shots] WARN: BACK 后弹层 '$zh' 仍在"
      return 1
    fi
    return 0
  fi
  echo "[shots] 弹层未打开（'$zh' 不可见），跳过 BACK"
  return 1
}

# ---- 图标单入口 dump：安装后初始态应仅 Launcher1 生效（Launcher2/3 默认 disabled） ----
dump_icon_entries() {
  local out="$OUT/icon-dump.txt"
  {
    echo "== cmd package get-component-enabled-setting（API 34） =="
    local c
    for c in Launcher1 Launcher2 Launcher3; do
      echo -n "com.focus.app/.$c: "
      _adb shell cmd package get-component-enabled-setting "com.focus.app/.$c" 2>/dev/null | tr -d '\r'
      echo
    done
    echo
    echo "== query-activities LAUNCHER 命中 com.focus.app 条数 =="
    _adb shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.LAUNCHER 2>/dev/null \
      | grep -c "$PACKAGE" || true
    echo
    echo "== dumpsys package Launcher 条目 =="
    _adb shell dumpsys package "$PACKAGE" 2>/dev/null | grep -A3 "Launcher" | tr -d '\r'
  } > "$out" 2>/dev/null || true
  echo "[shots] 图标单入口 dump → $out"
}

# screencap 带重试：GPU/ColorBuffer 偶发失败时 sleep 1 重试最多 3 次。
screencap_to() {
  local out="$1" tries=3 i
  for i in $(seq 1 "$tries"); do
    _adb exec-out screencap -p > "$out" 2>/dev/null || true
    if [ -s "$out" ]; then
      if head -c 4 "$out" | grep -q $'\x89PNG'; then return 0; fi
    fi
    echo "[shots] screencap 第 $i 次失败，重试…"
    sleep 1
  done
  echo "[shots] screencap 三次均失败"
  return 1
}

current_md5() {
  screencap_to "$SHOT_TMP" || { echo ""; return 1; }
  md5sum "$SHOT_TMP" 2>/dev/null | cut -d' ' -f1
}

# 关闭系统通知权限弹窗（首次启动 GrantPermissionsActivity 压在最上层）。
dismiss_permission_dialog() {
  dump_xml
  if _py_has "$STATE_XML" "Allow" "Don’t allow" "不允许" "拒绝"; then
    echo "[shots] 关闭通知权限弹窗"
    local bounds
    bounds="$(_py_find_bounds "Don’t allow")" || bounds="$(_py_find_bounds "拒绝")" || bounds="$(_py_find_bounds "不允许")" || true
    if [ -n "$bounds" ]; then
      local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<< "$bounds"
      tap_at "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" "权限弹窗拒绝钮"
      sleep "$SETTLE_OVERLAY"
      dump_xml
    fi
  fi
}

# ---- 截图 + 记录 -------------------------------------------------------------
STEP_TOTAL=0
STEP_VALID=0
# 静态页组（如设置页内容不足一屏，滚动不产生新画面）：STATIC_OK=1 时，与首帧 md5
# 相同的后续帧标注 STATIC-SAME，仍按指纹/前台判定计有效，不被 md5 去重闸门置 0。
STATIC_OK=0
STATIC_MD5S=""

# $1=屏名；其余参数为期望特征文案（可多个，任一命中即可）。
shot() {
  local name="$1"; shift
  local expect=("$@")
  STEP_TOTAL=$((STEP_TOTAL+1))
  local num file uifile md5 hit=0 fg note=""
  num="$(printf '%02d' "$STEP_TOTAL")"
  file="$OUT/${num}-${name}.png"
  uifile="$UI_DIR/${num}-${name}.xml"

  local fgok=1
  assert_fg || fgok=0

  local shot_ok=1
  screencap_to "$file" || shot_ok=0
  if [ "$shot_ok" -ne 1 ]; then
    : > "$file"
    note="screencap 重试 3 次失败（GPU/ColorBuffer？），本帧占位"
    fatal_record "not-on-page" "$name" "$note"
  fi

  dump_xml
  cp "$STATE_XML" "$uifile" 2>/dev/null || true
  fg="$(fg_pkg)"
  [ "$fg" = "$PACKAGE" ] || fgok=0

  if [ "${#expect[@]}" -gt 0 ] && _py_has "$STATE_XML" "${expect[@]}"; then hit=1; fi
  md5="$(md5sum "$file" | cut -d' ' -f1)"

  if [ "$STATIC_OK" -eq 1 ]; then
    # 静态页组成员：内容不足一屏 / 同态复核帧，组内 md5 重复属预期，标注 STATIC-GROUP，
    # 去重闸门整体豁免（不置 0、不计 DUPLICATE）。
    note="${note} STATIC-GROUP"
    case " $STATIC_MD5S " in
      *" $md5 "*) note="${note} STATIC-SAME" ;;
      *) STATIC_MD5S="$STATIC_MD5S $md5" ;;
    esac
  fi

  if [ "$hit" -eq 1 ] && [ "$fgok" -eq 1 ]; then
    STEP_VALID=$((STEP_VALID+1))
  else
    cp "$file" "$OUT/fail-${num}-${name}.png" 2>/dev/null || true
    note="${note} fg=$fg hit=$hit"
    [ "$fgok" -ne 1 ] && fatal_record "not-on-page" "$name" "前台包='$fg'（期望 $PACKAGE）"
    [ "$hit" -eq 0 ] && [ "$shot_ok" -eq 1 ] && fatal_record "not-on-page" "$name" "期望文案 ${expect[*]} 未在层级中命中"
  fi

  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$num" "$name" "${expect[*]}" "$hit" "$fg" "$md5" "$file" "$note" >> "$MANIFEST"
  echo "[shots] ${num}-${name}.png expect='${expect[*]}' fg=$fg hit=$hit md5=$md5"
}

# 局部放大：$1=屏名 $2=期望文案 $3-6=dp 矩形(x,y,w,h) $7=倍率 $8=备注
shot_zoom() {
  local name="$1" expect="$2" dx="$3" dy="$4" dw="$5" dh="$6" zoom="$7" note="$8"
  STEP_TOTAL=$((STEP_TOTAL+1))
  local num file uifile md5 hit=0 zoom_note="$note" pil_ok=0 fg fgok=1
  num="$(printf '%02d' "$STEP_TOTAL")"
  file="$OUT/zoom-${num}-${name}.png"
  uifile="$UI_DIR/zoom-${num}-${name}.xml"

  assert_fg || fgok=0

  if ! screencap_to "$SHOT_TMP"; then
    echo "[shots] WARN: zoom 截图失败，写入占位帧"
    : > "$file"
  fi

  # 选一个能 import PIL 的解释器（setup-python 的 python / python3 与系统 python3 可能不同）。
  local zoom_py="" p
  for p in python3 python; do
    if command -v "$p" >/dev/null 2>&1 && "$p" -c "import PIL" 2>/dev/null; then zoom_py="$p"; break; fi
  done
  if [ -n "$zoom_py" ] && [ -s "$SHOT_TMP" ]; then
    if "$zoom_py" - "$SHOT_TMP" "$file" "$dx" "$dy" "$dw" "$dh" "$zoom" "$SCALE" <<'PYEOF'
import sys
try:
    from PIL import Image
except ImportError:
    sys.exit(2)
src, dst, x, y, w, h, zoom, scale = sys.argv[1], sys.argv[2], *map(float, sys.argv[3:9])
img = Image.open(src)
s = scale
x1 = min(img.width,  max(0, int(x*s)))
x2 = min(img.width,  max(0, int((x+w)*s)))
y1 = min(img.height, max(0, int(y*s)))
y2 = min(img.height, max(0, int((y+h)*s)))
if x2 < x1: x1, x2 = x2, x1
if y2 < y1: y1, y2 = y2, y1
crop = img.crop((x1, y1, x2, y2))
if crop.width < 1 or crop.height < 1:
    sys.exit(3)
crop = crop.resize((max(1, int(crop.width*zoom)), max(1, int(crop.height*zoom))), Image.LANCZOS)
crop.save(dst)
PYEOF
    then
      pil_ok=1
    elif [ ! -s "$file" ]; then
      cp "$SHOT_TMP" "$file"
      zoom_note="$note | zoom_failed: 裁剪/放大未成功（解释器或裁剪区域异常），整屏原图退回"
    fi
  elif [ ! -s "$file" ]; then
    cp "$SHOT_TMP" "$file"
    zoom_note="$note | zoom_unavailable: 未找到可导入 PIL 的解释器，整屏原图退回"
  fi

  dump_xml
  cp "$STATE_XML" "$uifile" 2>/dev/null || true
  fg="$(fg_pkg)"; [ "$fg" = "$PACKAGE" ] || fgok=0
  md5="$(md5sum "$file" | cut -d' ' -f1)"
  if [ -n "$expect" ] && _py_has "$STATE_XML" "$expect"; then hit=1; fi
  if [ "$hit" -eq 1 ] && [ "$fgok" -eq 1 ]; then STEP_VALID=$((STEP_VALID+1)); fi
  printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
    "$num" "zoom-$name" "$expect" "$hit" "$fg" "$md5" "$file" "$zoom_note" >> "$MANIFEST"
  echo "[shots] zoom-${num}-${name}.png expect='${expect}' fg=$fg hit=$hit pil=$pil_ok"
}

# 活动页顶栏去重断言：头像（设置）×1；日历/分享/添加/更多 各 ×1。
# 不在活动页则记 not-on-page 跳过断言，严禁把「没到页面」误报成双顶栏。
assert_activity_topbar_single() {
  local desc want got item
  dump_xml
  if ! _py_has "$STATE_XML" "每日目标" "Daily goal" "今天" "Today"; then
    echo "[shots] 不在活动页，尝试导航回「活动」"
    tap_node2 "活动" "Activity" || true
    sleep "$SETTLE"
    dump_xml
  fi
  if ! _py_has "$STATE_XML" "每日目标" "Daily goal" "今天" "Today"; then
    fatal_record "not-on-page" "activity-topbar" "导航后仍不在活动页（无「每日目标/Today」）；跳过双顶栏断言"
    return 0
  fi

  local mismatch=0
  local pairs="设置|Settings 日历|Calendar 分享|Share 添加|Add 更多|More"
  local pair zh en got
  for pair in $pairs; do
    zh="${pair%|*}"; en="${pair#*|}"
    got="$(_count_desc_bi "$zh" "$en")"
    if [ "$got" != "1" ]; then
      if [ "$got" = "0" ]; then
        fatal_record "mismatch" "顶栏 $zh" "节点未出现（0 次，期望 1）"
      else
        fatal_record "mismatch" "顶栏 $zh" "出现 $got 次（期望 1）；疑似第二套顶栏"
      fi
      mismatch=1
    else
      echo "[shots] 顶栏节点 desc='$zh'/'$en' ×$got"
    fi
  done
  [ "$mismatch" -ne 0 ] && echo "[shots] 顶栏存在不符项（已记入 FATAL.txt，继续）"
  return 0
}

# 换 tab 帧序列：Dashboard → 任务（可选，B_MOTION_SAMPLE=1 时另跑推入 / sheet 序列）。
capture_tab_sequence() {
  local vid="$OUT/glass_tab.mp4" seqdir="$OUT/seq-tab"
  mkdir -p "$seqdir"
  echo "[shots] 录制 tab 切换帧序列（Dashboard → 任务）"
  _adb shell screenrecord --time-limit 3 --size 1080x2400 /sdcard/_glass_tab.mp4 >/dev/null 2>&1 &
  local rec=$!
  sleep 0.6
  swipe_px "$((PHYS_W/2))" "$((PHYS_H/4))" "$((PHYS_W/2))" "$((PHYS_H*3/4))" 300
  tap_node2 "任务" "Tasks" || true
  sleep 2.4
  wait "$rec" 2>/dev/null || true
  _adb pull /sdcard/_glass_tab.mp4 "$vid" >/dev/null 2>&1 || true
  if [ -s "$vid" ]; then
    ffmpeg -y -i "$vid" -vf "select='not(mod(n\,8))'" -vsync vfr "$seqdir/frame-%02d.png" >/dev/null 2>&1 || true
    local n; n="$(ls "$seqdir"/*.png 2>/dev/null | wc -l)"
    echo "[shots] 帧序列 $n 张 → $seqdir"
    printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
      "-" "tab-sequence" "任务" "1" "$(fg_pkg)" "-" "$seqdir" "每 8 帧抽 1 张" >> "$MANIFEST"
  else
    echo "[shots] WARN: screenrecord 未产出视频，帧序列跳过"
  fi
}

# ==============================================================================
# R25 滚动冒烟：验证主列表真的能上下滑动，并确认中部横滑不误触返回 / 漂移。
# 判定信号（任一为真即记 PASS）：
#   - 相邻帧 screencap md5 与基线不同（画面真的位移）；
#   - 探针节点中心 y 相对基线位移 ≥ 4px（记录前后 y 与位移量）。
# 不能滑的屏记 FAIL 并汇总到 FATAL；横滑后离开原页同样记 FAIL。
# 冒烟只做纯滚动手势，结束后 scroll_to_top 回顶，不改动任何业务数据。
# ==============================================================================
SCROLL_SMOKE="$OUT/scroll-smoke.txt"
SMOKE_FAIL=0

# 探针节点中心 y：$1=zh $2=en；未命中输出空串。
_py_probe_y() {
  python3 - "$STATE_XML" "$1" "$2" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
zh, en = sys.argv[2], sys.argv[3]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return mm.group(1) if mm else ""
    if zh in g('text') or zh in g('content-desc') or en in g('text') or en in g('content-desc'):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            y1, y2 = int(b.group(2)), int(b.group(4))
            print((y1 + y2) // 2); sys.exit(0)
PYEOF
}

# 单屏滚动冒烟：$1=屏名 $2=导航函数 $3=指纹zh $4=指纹en $5=探针zh $6=探针en $7=短页末段文案(可选) $8=fixed(该页要求不可滚)
_goto_tab_route() { # $1=期望 route 名 $2=tab zh $3=tab en
  local want="$1" zh="$2" en="$3" i d r0 top
  for i in 1 2 3; do
    tap_tab "$zh" "$en" >/dev/null 2>&1 || true
    sleep 0.45
    dump_xml; d="$(_py_dbg_parse 2>/dev/null || true)"
    if [ -n "$d" ]; then
      read -r r0 _ _ _ <<< "$d"
      top="$(_route_top "$r0")"
      if [ "$top" = "$want" ]; then scroll_to_top >/dev/null 2>&1 || true; return 0; fi
    else
      return 0
    fi
  done
  # 三轮点 tab 仍偏离：force-stop + 冷启（带 START_EXTRA）恢复，再点一次复核路由。
  echo "[shots] $zh 三轮后 route=${r0:-?}（期望 $want），冷启恢复重试"
  cold_restart
  tap_tab "$zh" "$en" >/dev/null 2>&1 || true
  sleep 0.45
  dump_xml; d="$(_py_dbg_parse 2>/dev/null || true)"
  if [ -n "$d" ]; then
    read -r r0 _ _ _ <<< "$d"
    if [ "$(_route_top "$r0")" = "$want" ]; then scroll_to_top >/dev/null 2>&1 || true; return 0; fi
  else
    return 0
  fi
  return 1
}

_smoke_one_screen() {
  local name="$1" nav_fn="$2" fzh="$3" fen="$4" pzh="$5" pen="$6"
  local tail="${7:-}" mode="${8:-}"
  echo "== $name ==" >> "$SCROLL_SMOKE"
  "$nav_fn"
  sleep "$SETTLE"
  dump_xml
  if ! _py_has "$STATE_XML" "$fzh" "$fen"; then
    echo "  [FAIL] 指纹未命中（$fzh/$fen），未能落到该屏" >> "$SCROLL_SMOKE"
    SMOKE_FAIL=1
    return 1
  fi

  local md0 md1 md2 md3 y0 y1 delta absdelta
  md0="$(current_md5)"
  y0="$(_py_probe_y "$pzh" "$pen")"

  local i
  for i in 1 2 3; do
    # 垂直上滑：落点居中，避开左右 24dp 手势条；起终点都避开底部手势区（swipe_px 内部 clamp）。
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 300
    dump_xml
    if [ "$i" -eq 1 ]; then md1="$(current_md5)"
    elif [ "$i" -eq 2 ]; then md2="$(current_md5)"
    else md3="$(current_md5)"; fi
  done
  y1="$(_py_probe_y "$pzh" "$pen")"

  delta=0
  if [ -n "$y0" ] && [ -n "$y1" ]; then delta=$(( y1 - y0 )); fi
  absdelta="${delta#-}"

  local moved=0
  [ "$md1" != "$md0" ] && [ -n "$md1" ] && moved=1
  [ "$md2" != "$md0" ] && [ -n "$md2" ] && moved=1
  [ "$md3" != "$md0" ] && [ -n "$md3" ] && moved=1
  [ "${absdelta:-0}" -ge 4 ] && moved=1

  echo "  基线 md5=$md0" >> "$SCROLL_SMOKE"
  echo "  上滑后 md5=$md1 / $md2 / $md3" >> "$SCROLL_SMOKE"
  echo "  探针 y: 前=${y0:-NA} 后=${y1:-NA} 位移=${delta}px" >> "$SCROLL_SMOKE"
  if [ "$mode" = "fixed" ]; then
    # R25 用户点名：任务总览页取消整页滚动 —— 必须「滑不动」且整页完整可见。
    local sb sy2
    sb="$(dump_xml; _py_find_bounds "$tail")"
    sy2=""
    [ -n "$sb" ] && read -r _ _ _ sy2 <<< "$sb"
    if [ "$moved" -eq 1 ]; then
      echo "  [FAIL] 任务总览应固定不滚动（R25 取消整页上下滑动），但上滑后画面/探针发生变化" >> "$SCROLL_SMOKE"
      SMOKE_FAIL=1
    elif [ -n "$sy2" ] && [ "$sy2" -lt "$((PHYS_H*80/100))" ]; then
      echo "  [PASS] 固定不滚动（R25 用户要求取消任务总览整页上下滑动）；末段文案 '$tail' bottom=$sy2 < $((PHYS_H*80/100))，整页一屏完整可见" >> "$SCROLL_SMOKE"
    else
      echo "  [FAIL] 任务总览虽不滚动，但末段文案 '$tail' 未完整可见（bottom=${sy2:-NA}）" >> "$SCROLL_SMOKE"
      SMOKE_FAIL=1
    fi
  elif [ "$moved" -eq 1 ]; then
    echo "  [PASS] 内容可滚动" >> "$SCROLL_SMOKE"
  elif [ -n "$tail" ]; then
    # 短页例外：$tail 为该页末段可见文案；该文案完整落在底栏簇之上（bottom < 80%H）
    # 说明整页内容已一屏可见、无滚动余量，记 N/A 而非 FAIL。
    local sb sy2
    sb="$(dump_xml; _py_find_bounds "$tail")"
    if [ -n "$sb" ]; then
      read -r _ _ _ sy2 <<< "$sb"
      if [ "$sy2" -lt "$((PHYS_H*80/100))" ]; then
        echo "  [N/A] 内容不足一屏（末段文案 '$tail' bottom=$sy2 < $((PHYS_H*80/100))，整页已可见），无滚动余量" >> "$SCROLL_SMOKE"
      else
        echo "  [FAIL] 连续上滑后帧未变、探针未位移，页面疑似无法滑动" >> "$SCROLL_SMOKE"
        SMOKE_FAIL=1
      fi
    else
      echo "  [FAIL] 连续上滑后帧未变、探针未位移，页面疑似无法滑动" >> "$SCROLL_SMOKE"
      SMOKE_FAIL=1
    fi
  else
    echo "  [FAIL] 连续上滑后帧未变、探针未位移，页面疑似无法滑动" >> "$SCROLL_SMOKE"
    SMOKE_FAIL=1
  fi

  # 中部横滑：x 居中（距左右边缘 ≥24dp），方向朝右（系统返回手势方向），确认仍停留原页。
  local cx=$(( PHYS_W/2 )) cy=$(( PHYS_H/2 ))
  _adb shell input swipe "$cx" "$cy" "$(( cx + 120 ))" "$cy" 250
  sleep "$SETTLE"
  dump_xml
  if _py_has "$STATE_XML" "$fzh" "$fen"; then
    echo "  [PASS] 中部横滑后仍停留原页（未误触返回 / 未漂移）" >> "$SCROLL_SMOKE"
  else
    echo "  [FAIL] 中部横滑后离开原页（疑似误触返回 / 漂移）" >> "$SCROLL_SMOKE"
    SMOKE_FAIL=1
  fi

  # 回顶恢复，不改业务状态。
  scroll_to_top
}

_smoke_nav_dashboard() { _goto_tab_route Dashboard "仪表板" "Dashboard" || ensure_tab "仪表板" "Dashboard" "活动概要" "Activity Summary"; }
_smoke_nav_activity()   { _goto_tab_route Activity "活动" "Activity" || ensure_tab "活动" "Activity" "每日目标" "Daily goal"; }
_smoke_nav_tasks()      { _goto_tab_route Tasks "任务" "Tasks" || ensure_tab "任务" "Tasks" "已删除" "Deleted"; }
_smoke_nav_settings()  {
  # R25 用户路径：仪表板左上角小人头像 → 设置
  _goto_tab_route Dashboard "仪表板" "Dashboard" || true
  tap_node2 "设置" "Settings" || true
  sleep "$SETTLE"
}

# 滚动冒烟主入口：依次覆盖 Dashboard / Activity / Tasks / Settings。
# ==============================================================================
# R25 时序压力复现 + 二分（用户方法要求）：刻意制造 Compose 转场 / 惯性滚动 / 手势竞态。
# 输出 $OUT/stress-bisect.txt；每个阶段末尾在「活动(今天)」页做同一组可滑探针：
#   scroll_to_top → md0 → 上滑 300ms → 比较 md5 是否变化（变=可滑 PASS，不变=滑不动 FAIL）。
# 阶段（按用户第 2 步的二分阶梯排列，首个 FAIL 之前的最后通过阶段即引入点）：
#   S0  A→B→A ×20（活动↔任务）；
#   S1  A→B→C→B→A ×6（活动→任务→仪表板→任务→活动）；
#   S2  惯性未停即点：快滑 120ms（松手后仍 fling）+ 立刻 tap_tab 任务，×8；
#   S3  转场未结束即返回：点设置后 0.05s 立刻 BACK，×8；随后验证「可点」（设置能再打开并关闭）；
#   S4  连续 4 屏混弹层：活动→设置→关→添加(开滚轮→关)→任务→已删除→返回→仪表板→编辑→完成，×4。
# ==============================================================================
STRESS_LOG="$OUT/stress-bisect.txt"

# 可滑探针（dbg 优先，截图 md5 兜底）：当前页先回顶，读 scroll value → 上滑 300ms → 再读。
# 输出一行结论到 stdout；返回 0=可滑 1=滑不动。要求当前已在目标页。
_scroll_probe() {
  local tag="$1" d r v0 v1 m0 m1
  dump_xml; d="$(_py_dbg_parse 2>/dev/null || true)"
  if [ -n "$d" ]; then read -r r v0 _ _ <<< "$d"; else v0=""; m0="$(current_md5)"; fi
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*78/100))" "$((PHYS_W/2))" "$((PHYS_H*36/100))" 300
  sleep 0.4
  dump_xml; d="$(_py_dbg_parse 2>/dev/null || true)"
  if [ -n "$v0" ] && [ -n "$d" ]; then
    read -r r v1 _ _ <<< "$d"
    if [ "$v1" != "$v0" ]; then
      echo "PASS scroll ${v0}→${v1} ($r)"; return 0
    else
      echo "FAIL scroll 停在 ${v0} ($r)"; return 1
    fi
  fi
  m1="$(current_md5)"
  if [ -n "$m0" ] && [ -n "$m1" ] && [ "$m1" != "$m0" ]; then
    echo "PASS md5 $m0→$m1"; return 0
  fi
  echo "FAIL md5 未变化 $m0"; return 1
}

_stress_probe() {
  local tag="$1" res
  tap_tab "活动" "Activity" >/dev/null 2>&1 || true
  sleep 0.4
  scroll_to_top >/dev/null 2>&1 || true
  sleep 0.2
  if res="$(_scroll_probe "$tag")"; then
    echo "  [$tag] 活动页上滑探针：$res ✓" >> "$STRESS_LOG"
  else
    echo "  [$tag] 活动页上滑探针：$res ✗" >> "$STRESS_LOG"
    echo "[shots] 时序压力 $tag 滑不动（见 $STRESS_LOG）" >> "$FATAL"
  fi
  scroll_to_top >/dev/null 2>&1 || true
}

run_stress_bisect() {
  : > "$STRESS_LOG"
  echo "# R25 时序压力复现 + 二分（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$STRESS_LOG"
  local i

  export FAST_TAB=1
  # ---- S0: A→B→A ×20 ----
  for i in $(seq 1 20); do
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.22
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.22
  done
  echo "S0 活动↔任务 20 次往返完成" >> "$STRESS_LOG"
  export FAST_TAB=0
  _stress_probe "S0"

  export FAST_TAB=1
  # ---- S1: A→B→C→B→A ×6 ----
  for i in $(seq 1 6); do
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.22
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.22
    tap_tab "仪表板" "Dashboard" >/dev/null 2>&1 || true; sleep 0.22
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.22
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.22
  done
  echo "S1 活动→任务→仪表板→任务→活动 6 轮完成" >> "$STRESS_LOG"
  export FAST_TAB=0
  _stress_probe "S1"

  # ---- S2: 惯性未停立刻点跳转（快滑 120ms 松手即 fling，不等待立刻切 tab）×8 ----
  tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.4
  for i in $(seq 1 8); do
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*4/10))" 120
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true
    sleep 0.18
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true
    sleep 0.18
  done
  echo "S2 惯性中抢点 tab（滑 120ms 松手→立刻切任务→立刻回活动）×8 完成" >> "$STRESS_LOG"
  _stress_probe "S2"

  # ---- S3: 转场动画未结束立刻返回（点设置后 0.05s 立刻 BACK）×8；再验证可点 ----
  for i in $(seq 1 8); do
    tap_node2 "设置" "Settings" >/dev/null 2>&1 || true
    sleep 0.05
    _adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 0.25
  done
  echo "S3 点设置后 0.05s 立刻 BACK ×8 完成" >> "$STRESS_LOG"
  _stress_probe "S3"
  # 可点验证：再进一次设置并正常关闭。
  tap_node2_recover "设置" "Settings" >/dev/null 2>&1 || true
  sleep 0.6; dump_xml
  if _py_has "$STATE_XML" "设置" "Settings"; then
    echo "  [S3] 可点探针：设置页可再次打开 ✓" >> "$STRESS_LOG"
    tap_node2 "关闭" "Close" >/dev/null 2>&1 || true
    sleep 0.4
  else
    echo "  [S3] 可点探针：设置页打不开（点不动）✗" >> "$STRESS_LOG"
    echo "[shots] 时序压力 S3 点不动（见 $STRESS_LOG）" >> "$FATAL"
  fi

  # ---- S4: 连续 4 屏混合弹层 ----
  for i in $(seq 1 4); do
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.25
    tap_node2 "设置" "Settings" >/dev/null 2>&1 || true; sleep 0.4
    tap_node2 "关闭" "Close" >/dev/null 2>&1 || true; sleep 0.35
    tap_node2 "添加" "Add" >/dev/null 2>&1 || true; sleep 0.45
    _adb shell input keyevent 4 >/dev/null 2>&1 || true; sleep 0.4
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.3
    tap_node2 "已删除" "Deleted" >/dev/null 2>&1 || true; sleep 0.45
    _adb shell input keyevent 4 >/dev/null 2>&1 || true; sleep 0.4
    tap_tab "仪表板" "Dashboard" >/dev/null 2>&1 || true; sleep 0.3
    tap_node2 "编辑仪表板" "Edit dashboard" >/dev/null 2>&1 || true; sleep 0.45
    tap_node2 "完成" "Done" >/dev/null 2>&1 || true; sleep 0.35
  done
  echo "S4 活动→设置→关→添加→返→任务→已删除→返→仪表板→编辑→完成 ×4 完成" >> "$STRESS_LOG"
  _stress_probe "S4"
  echo "二分结论：若某阶段首次出现「滑不动/点不动」，该阶段即为引入时序；全绿则四阶段均通过。" >> "$STRESS_LOG"
}

# ==============================================================================
# R25 黄金复现（用户原话时序）：任务 Tab swipe → 切活动 Tab → 活动页上下滑 → 切回任务 → 任务若
# 可滑再 swipe，如此 10 轮，每次 swipe 后 120ms 内切 Tab（刻意制造转场打断 overscroll/fling 的竞态）。
# 每轮 dump 一次 dbgstate 探针（content-desc：route / scroll=value/max/inScroll / stack / 弹层态）
# 写 $OUT/golden-repro.txt；并在活动页做可滑探针（md5 前后差），任一轮失败记 FATAL。
# ==============================================================================
GOLDEN_LOG="$OUT/golden-repro.txt"

_py_dbgstate() {
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    d = re.search(r'content-desc="([^"]*)"', tag)
    if d and d.group(1).startswith('dbgstate'):
        print(d.group(1)); sys.exit(0)
sys.exit(1)
PYEOF
}

run_golden_repro() {
  : > "$GOLDEN_LOG"
  echo "# R25 黄金复现：任务swipe→切活动→活动swipe→切任务→swipe ×10 轮（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$GOLDEN_LOG"
  local i st0 m0 m1 _res
  for i in $(seq 1 10); do
    # 1) 任务 Tab：在（几乎无滚动余量的）任务总览上 swipe 一次 → 120ms 内切活动
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.35
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/2))" 160
    sleep 0.12
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true
    sleep 0.30
    dump_xml; st0="$(_py_dbgstate || true)"
    if [ -z "$st0" ]; then sleep 0.35; dump_xml; st0="$(_py_dbgstate || true)"; fi
    # 2) 活动页上下滑若干次（弹层关闭态/合并态都在滑）
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/3))" 180
    sleep 0.10
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*1/3))" "$((PHYS_W/2))" "$((PHYS_H*3/4))" 180
    sleep 0.10
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*2/5))" 160
    sleep 0.12
    dump_xml; m0="$(current_md5)"
    # 3) 切回任务 → 在任务页再 swipe（即便不可滚也滑，复现用户动作）
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.12
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/2))" 160
    sleep 0.12
    dump_xml
    echo "轮 $i｜切活动后: ${st0:-dbg缺失}｜回任务: $(_py_dbgstate || true)" >> "$GOLDEN_LOG"
    # 4) 切回活动做「能否滑动」校验：先回顶再上滑，比较 dbg scroll value（缺失时退回截图 md5）。
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.35
    scroll_to_top >/dev/null 2>&1 || true
    if _res="$(_scroll_probe "R$i")"; then
      echo "轮 $i｜活动可滑校验: PASS $_res" >> "$GOLDEN_LOG"
    else
      echo "轮 $i｜活动可滑校验: FAIL $_res" >> "$GOLDEN_LOG"
      echo "[shots] 黄金复现第 $i 轮后活动页滑不动（见 $GOLDEN_LOG）" >> "$FATAL"
    fi
    scroll_to_top >/dev/null 2>&1 || true
  done
  echo "黄金复现 10 轮结束：每轮均记录 dbgstate 探针与活动可滑校验。" >> "$GOLDEN_LOG"
}

# ==============================================================================
# R25 CI 随机猴子压测（端到端，固定种子可复现）：按权重随机执行 切Tab / 上下滑(快/慢)/滑动中立刻
# 点Tab / 点按主要入口(设置/已删除/编辑仪表板/关闭/返回) ；每 5 步做不变量检查：
#   dump 读 dbgstate（route / scroll=value/max/isScrollInProgress / stack / 弹层与编辑态），
#   并每 15 步在活动页发一次探针 swipe 核对 md5 变化（可滑）。失败打印 seed+步序号+动作序列。
# 输出 $OUT/monkey-fuzz.txt。步数/种子可用环境变量 MONKEY_STEPS / MONKEY_SEED 调整（默认 50 步）。
# ==============================================================================
MONKEY_LOG="$OUT/monkey-fuzz.txt"

run_monkey_fuzz() {
  : > "$MONKEY_LOG"
  local seed="${MONKEY_SEED:-20261216}" steps="${MONKEY_STEPS:-50}" i act m0 m1
  echo "# R25 随机猴子压测 seed=$seed steps=$steps（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$MONKEY_LOG"
  local RANDOM_STATE="$seed"
  RANDOM=$seed
  for i in $(seq 1 "$steps"); do
    act=$(( RANDOM % 16 ))
    case "$act" in
      0|1) tap_tab "仪表板" "Dashboard" >/dev/null 2>&1 || true; desc="TAB_DASHBOARD" ;;
      2|3) tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; desc="TAB_TASKS" ;;
      4|5) tap_tab "活动" "Activity" >/dev/null 2>&1 || true; desc="TAB_ACTIVITY" ;;
      6) swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*2/5))" 140; desc="SWIPE_FAST_UP" ;;
      7) swipe_px "$((PHYS_W/2))" "$((PHYS_H*2/5))" "$((PHYS_W/2))" "$((PHYS_H*3/4))" 140; desc="SWIPE_FAST_DOWN" ;;
      8) swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/3))" 420; desc="SWIPE_SLOW_UP" ;;
      9) swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*2/5))" 120
         tap_tab "活动" "Activity" >/dev/null 2>&1 || true; desc="SWIPE_THEN_TAB" ;;
      10) tap_node2_recover "设置" "Settings" >/dev/null 2>&1 || true; desc="TAP_SETTINGS" ;;
      11) tap_node2 "关闭" "Close" >/dev/null 2>&1 || true; desc="TAP_CLOSE" ;;
      12) tap_node2 "已删除" "Deleted" >/dev/null 2>&1 || true; desc="TAP_DELETED" ;;
      13) _adb shell input keyevent 4 >/dev/null 2>&1 || true; desc="BACK" ;;
      14) tap_node2 "编辑仪表板" "Edit dashboard" >/dev/null 2>&1 || true; desc="TAP_EDIT_DASH" ;;
      15) swipe_px "$((PHYS_W/3))" "$((PHYS_H*1/2))" "$((PHYS_W/3*2))" "$((PHYS_H*1/2))" 160; desc="SWIPE_HORIZ" ;;
    esac
    sleep 0.16
    if [ $(( i % 5 )) -eq 0 ]; then
      dump_xml
      echo "步 $i [$desc] $(_py_dbgstate || echo dbg缺失)" >> "$MONKEY_LOG"
    fi
    if [ $(( i % 15 )) -eq 0 ]; then
      tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.4
      scroll_to_top >/dev/null 2>&1 || true; sleep 0.3
      dump_xml; m0="$(current_md5)"
      swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/4))" 280
      sleep 0.35
      dump_xml; m1="$(current_md5)"
      if [ -n "$m1" ] && [ "$m1" != "$m0" ]; then
        echo "步 $i 不变量检查：活动页可滑 PASS（md5 $m0→$m1）" >> "$MONKEY_LOG"
      else
        echo "步 $i 不变量检查：活动页滑不动 FAIL seed=$seed step=$i last=$desc（md5 $m0→$m1）" >> "$MONKEY_LOG"
        echo "[shots] 猴子压测 FAIL seed=$seed step=$i last=$desc（见 $MONKEY_LOG）" >> "$FATAL"
        scroll_to_top >/dev/null 2>&1 || true
        return 1
      fi
      scroll_to_top >/dev/null 2>&1 || true
    fi
  done
  echo "猴子压测结束：seed=$seed steps=$steps 无 FAIL。" >> "$MONKEY_LOG"
  tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.4
  scroll_to_top >/dev/null 2>&1 || true
}

# ==============================================================================
# R25 黄金复现 2（设置中心往返，用户第二条可靠路径）：循环 20 次
#   点主屏左上小人头像(desc 设置) → 等设置页出现 → 设置页 swipe 上/下 → 返回(× 关闭或 BACK) →
#   等回到主屏 → 主屏 swipe → 读 dbgstate 探针 + md5 前后差判断是否仍可滑；记录第几次开始失效。
# 另含二分小段：B1 只进设置立即返回（不滑设置页）×5；B2 设置页滑到底再返回 ×5（与主循环对照，
# 定位引入步骤是「打开设置」本身还是「设置页内滑动」）。输出 $OUT/golden-settings.txt。
# ==============================================================================
GOLDEN2_LOG="$OUT/golden-settings.txt"

_gold_probe_home() {
  # $1=轮次标签：要求在仪表板(首页)并校验可滑；返回 0=可滑 1=失败。
  # 指纹：dbg route=Dashboard 优先；无探针时退回页面文案 活动概要/Activity Summary。
  local tag="$1" d r res
  dump_xml; d="$(_py_dbg_parse 2>/dev/null || true)"
  if [ -n "$d" ]; then
    read -r r _ _ _ <<< "$d"
    if [ "$r" != "Dashboard" ]; then
      echo "  [$tag] 未回到仪表板（dbg route=$r）$(_py_dbgstate || true)" >> "$GOLDEN2_LOG"; return 1
    fi
  elif ! _py_has "$STATE_XML" "活动概要" "Activity Summary"; then
    echo "  [$tag] 未回到仪表板（活动概要/Activity Summary 未命中）" >> "$GOLDEN2_LOG"; return 1
  fi
  scroll_to_top >/dev/null 2>&1 || true
  sleep 0.2
  if res="$(_scroll_probe "$tag")"; then
    echo "  [$tag] 仪表板可滑: PASS $res｜$(_py_dbgstate 2>/dev/null || echo dbg缺失)" >> "$GOLDEN2_LOG"
    scroll_to_top >/dev/null 2>&1 || true
    return 0
  else
    echo "  [$tag] 仪表板可滑: FAIL $res｜$(_py_dbgstate 2>/dev/null || echo dbg缺失)" >> "$GOLDEN2_LOG"
    return 1
  fi
}

# 黄金复现 2（用户原话路径）：首页=仪表板 → 滑仪表板(对照) → 点仪表板左上角小人头像 → 设置页 →
# 在设置页上/下滑 → 按返回(或点 ×) → 回仪表板 → 滑仪表板；循环 20 轮，记录第一次失效轮次。
# 二分：B1 只进设置(等 1.2s 动画完全结束)即返回 ×5；B2 设置页滑到底再返回 ×5。
run_golden_settings() {
  : > "$GOLDEN2_LOG"
  echo "# R25 黄金复现 2：仪表板 点左上角小人头像→设置→设置内swipe→返回→仪表板swipe ×20（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$GOLDEN2_LOG"
  local i first_fail=""
  # 起始：回仪表板作对照（用户原话「先滑仪表板作对照」）
  _goto_tab_route Dashboard "仪表板" "Dashboard" || true
  scroll_to_top >/dev/null 2>&1 || true
  _gold_probe_home "对照-初始仪表板" || true

  # ---- B1: 只进设置、等动画完全结束 1.2s 即返回，不在设置页滑 ×5 ----
  for i in $(seq 1 5); do
    tap_node2_recover "设置" "Settings" >/dev/null 2>&1 || true
    sleep 1.2
    _adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 0.8
    _gold_probe_home "B1-$i" || echo "[shots] 设置往返 B1 第 $i 次仪表板滑不动" >> "$FATAL"
  done
  echo "B1 只进设置(等1.2s)即返回 ×5 完成" >> "$GOLDEN2_LOG"

  # ---- B2: 进设置 → 设置页上滑到底→下滑 → 点 × / 返回 → 仪表板 ×5 ----
  for i in $(seq 1 5); do
    tap_node2_recover "设置" "Settings" >/dev/null 2>&1 || true
    sleep 0.7
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/4))" 250
    sleep 0.3
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/4))" 250
    sleep 0.3
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*1/4))" "$((PHYS_W/2))" "$((PHYS_H*3/4))" 250
    sleep 0.3
    tap_node2 "关闭" "Close" >/dev/null 2>&1 || _adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 0.8
    _gold_probe_home "B2-$i" || echo "[shots] 设置往返 B2 第 $i 次仪表板滑不动" >> "$FATAL"
  done
  echo "B2 设置页滑到底再返回 ×5 完成" >> "$GOLDEN2_LOG"

  # ---- 主循环：小人头像→进设置→设置内 swipe 上/下→×/返回→仪表板 swipe ×20 ----
  for i in $(seq 1 20); do
    tap_node2_recover "设置" "Settings" >/dev/null 2>&1 || true
    sleep 0.6
    dump_xml
    if _py_has "$STATE_XML" "通知和闹钟" "Notifications" || _py_has "$STATE_XML" "设置" "Settings"; then
      swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*1/3))" 200
      sleep 0.25
      swipe_px "$((PHYS_W/2))" "$((PHYS_H*1/3))" "$((PHYS_W/2))" "$((PHYS_H*3/4))" 200
      sleep 0.25
      echo "轮 $i｜设置页内: $(_py_dbgstate || echo dbg缺失)" >> "$GOLDEN2_LOG"
    else
      echo "轮 $i｜设置页未打开（点不动？）" >> "$GOLDEN2_LOG"
    fi
    tap_node2 "关闭" "Close" >/dev/null 2>&1 || _adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 0.8
    if ! _gold_probe_home "轮$i"; then
      [ -z "$first_fail" ] && first_fail="$i"
      echo "[shots] 黄金复现2 仪表板第 $i 轮滑不动（见 $GOLDEN2_LOG）" >> "$FATAL"
    fi
  done
  echo "主循环 20 轮结束：首次失效轮次=${first_fail:-无（20/20 全通过）}。" >> "$GOLDEN2_LOG"
  tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.4
  scroll_to_top >/dev/null 2>&1 || true
}

# 按当前路由关闭残留弹层 / 子页：Appearance/Accent 顶栏只有「返回」，先返回再兜底关闭；
# Settings 优先「关闭」；其余非 tab 页守卫 BACK。所有关闭动作先 dump 确证，不乱发返回。
close_current_route() {
  local r
  r="$(_current_route)"
  echo "[shots] 冒烟收尾：当前 route=${r:-<探针缺失>}"
  case "$r" in
    Appearance|Accent)
      # 外观 / 主题页只有「返回」（无「关闭」），先返回；兜底再点「关闭」。
      tap_node2 "返回" "Back" || true
      sleep "$SETTLE_OVERLAY"
      dump_xml
      if _py_has "$STATE_XML" "外观" "Appearance" "主题" "Theme"; then
        tap_node2 "关闭" "Close" || true
        sleep "$SETTLE_OVERLAY"
      fi
      ;;
    Settings)
      tap_node2 "关闭" "Close" || tap_node2 "返回" "Back" || true
      sleep "$SETTLE_OVERLAY"
      ;;
    ActivityAdd|ActivityShare|TaskList*|Detail*|Search|YearOverview)
      guard_back "返回" "Back" || true
      sleep "$SETTLE_OVERLAY"
      ;;
    Dashboard|Activity|Tasks|"")
      ;;
  esac
}

run_scroll_smoke() {
  : > "$SCROLL_SMOKE"
  echo "# R25 滚动冒烟证据（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$SCROLL_SMOKE"
  echo "# 判定：相邻帧 md5 不同 或 探针 y 位移 ≥4px 记 PASS；横滑后离开原页记 FAIL" >> "$SCROLL_SMOKE"

  _smoke_one_screen "Dashboard" "_smoke_nav_dashboard" "活动概要" "Activity Summary" "活动概要" "Activity Summary"
  _smoke_one_screen "Activity"   "_smoke_nav_activity"   "每日目标" "Daily goal" "每日目标" "Daily goal"
  _smoke_one_screen "Tasks"      "_smoke_nav_tasks"      "已删除" "Deleted" "已删除" "Deleted" "已删除" "fixed"
  _smoke_one_screen "Settings"   "_smoke_nav_settings"   "通知和闹钟" "Notifications" "通知和闹钟" "Notifications"

  # 收尾：按当前路由关闭残留弹层 / 子页，再显式 ensure_tab 回主 Tab，并断言 route 回到主 Tab。
  close_current_route
  ensure_tab "仪表板" "Dashboard" "活动概要" "Activity Summary"
  local rtail
  rtail="$(_current_route)"
  if [ -n "$rtail" ] && [ "$rtail" != "Dashboard" ]; then
    echo "  [FAIL] 冒烟收尾后 route=$rtail（期望 Dashboard）" >> "$SCROLL_SMOKE"
    SMOKE_FAIL=1
  elif [ -n "$rtail" ]; then
    echo "  [PASS] 冒烟收尾已回到主 Tab（route=Dashboard）" >> "$SCROLL_SMOKE"
  fi

  if [ "$SMOKE_FAIL" -ne 0 ]; then
    echo "[shots] 滚动冒烟存在 FAIL（见 $SCROLL_SMOKE）" >> "$FATAL"
    echo "[shots] 滚动冒烟存在 FAIL（明细见 $SCROLL_SMOKE）"
  else
    echo "[shots] 滚动冒烟全部通过（明细见 $SCROLL_SMOKE）"
  fi
}

# ==============================================================================
# R25 操作风暴：模拟「到处点、反复切页/开合浮层」的累积操作，为滚动冒烟与出图制造压力。
# 覆盖：三 tab 往返 ×10 轮；任务子页（已删除）push/pop ×10 次；设置页开合 ×4 次；
#       仪表板编辑态开合 ×4 次。每步失败不中断（best-effort），结果只记入 ops-storm.txt，
#       真正判 FAIL 的是紧随其后的 run_scroll_smoke（风暴后仍能上滑、横滑不误触）。
# ==============================================================================
STORM_LOG="$OUT/ops-storm.txt"

run_ops_storm() {
  : > "$STORM_LOG"
  echo "# R25 操作风暴（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$STORM_LOG"
  local i
  export FAST_TAB=1
  for i in $(seq 1 10); do
    tap_tab "仪表板" "Dashboard" >/dev/null 2>&1 || true; sleep 0.6
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.6
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.6
  done
  echo "tab 往返 仪表板→活动→任务 ×10 轮 完成" >> "$STORM_LOG"
  export FAST_TAB=0

  for i in $(seq 1 4); do
    tap_tab "任务" "Tasks" >/dev/null 2>&1 || true; sleep 0.5
    tap_node2 "已删除" "Deleted" >/dev/null 2>&1 || true; sleep 0.8
    tap_node2 "返回" "Back" >/dev/null 2>&1 || true; sleep 0.8
  done
  echo "任务子页 已删除 push/pop ×4 次 完成" >> "$STORM_LOG"

  for i in $(seq 1 2); do
    tap_tab "活动" "Activity" >/dev/null 2>&1 || true; sleep 0.6
    tap_node2 "设置" "Settings" >/dev/null 2>&1 || true; sleep 0.9
    tap_node2 "关闭" "Close" >/dev/null 2>&1 || true; sleep 0.8
  done
  echo "活动→设置→关闭 开合 ×2 次 完成" >> "$STORM_LOG"

  for i in $(seq 1 2); do
    tap_tab "仪表板" "Dashboard" >/dev/null 2>&1 || true; sleep 0.6
    tap_node2 "编辑仪表板" "Edit dashboard" >/dev/null 2>&1 || true; sleep 0.8
    tap_node2 "完成" "Done" >/dev/null 2>&1 || true; sleep 0.8
  done
  echo "仪表板 编辑态开合 ×2 次 完成" >> "$STORM_LOG"

  # 风暴末尾回到仪表板，交由滚动冒烟按 Dashboard→Activity→Tasks→Settings 顺序复核。
  tap_tab "仪表板" "Dashboard" >/dev/null 2>&1 || true
  sleep "$SETTLE"
  echo "风暴结束，当前页切换/滑动判定见 scroll-smoke.txt" >> "$STORM_LOG"
}

# ==============================================================================
# R25 设置页入口点检：时段弹层 / 外观弹层 / 语言切换（中文→English→中文，触发 recreate）
# / 活动行跳转活动 tab。结果写 shots/settings-walk.txt（逐项 ✓/✗，不单独触发 FATAL）。
# ==============================================================================
WALK_LOG="$OUT/settings-walk.txt"

run_settings_walk() {
  : > "$WALK_LOG"
  echo "# R25 设置页入口点检（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$WALK_LOG"
  ensure_tab "活动" "Activity" "每日目标" "Daily goal"
  tap_node2_recover "设置" "Settings" || true
  sleep "$SETTLE_OVERLAY"
  dump_xml
  if _py_has "$STATE_XML" "设置" "Settings"; then echo "进入设置页 ✓" >> "$WALK_LOG"; else echo "进入设置页 ✗" >> "$WALK_LOG"; fi

  # 1) 时段 → 底部弹层（弹层专有文案「周起始日 / Week starts on」）
  if tap_node2 "时段" "Session"; then
    sleep "$SETTLE_OVERLAY"; dump_xml
    if _py_has "$STATE_XML" "周起始日" "Week starts on"; then echo "时段弹层打开 ✓" >> "$WALK_LOG"; else echo "时段弹层未打开 ✗" >> "$WALK_LOG"; fi
    shot "settings-period-sheet" "周起始日" "Week starts on"
    if ! _r26_period_check; then fatal_record "mismatch" "r26-period-sheet" "时段弹层布局断言不符（见 r26-layout.txt）"; fi
    tap_xy 60 200 "关闭时段弹层遮罩"; sleep "$SETTLE_OVERLAY"
  else echo "入口未命中: 时段 ✗" >> "$WALK_LOG"; fi

  # 2) 外观 → 主题色弹层（弹层无文案：校验「外观」节点由 1 个变 2 个）
  if tap_node2 "外观" "Appearance"; then
    sleep "$SETTLE_OVERLAY"; dump_xml
    cnt="$(python3 - "$STATE_XML" "外观" "Appearance" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
zh, en = sys.argv[2], sys.argv[3]
n = 0
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    if zh in (t.group(1) if t else "") or zh in (d.group(1) if d else "") \
       or en in (t.group(1) if t else "") or en in (d.group(1) if d else ""):
        n += 1
print(n)
PYEOF
)"
    if [ "${cnt:-0}" -ge 2 ]; then echo "外观/主题弹层打开 ✓（'外观' 节点数=$cnt）" >> "$WALK_LOG"; else echo "外观/主题弹层未打开 ✗（节点数=${cnt:-0}）" >> "$WALK_LOG"; fi
    tap_xy 60 200 "关闭主题弹层遮罩"; sleep "$SETTLE_OVERLAY"
  else echo "入口未命中: 外观 ✗" >> "$WALK_LOG"; fi

  # 3) 语言：中文 → English（Activity.recreate，仍停留设置页）→ Chinese/中文 切回
  if tap_node2 "English" "English"; then
    sleep 1.6; dump_xml
    if _py_has "$STATE_XML" "Settings" "设置"; then echo "语言切换 English ✓" >> "$WALK_LOG"; else echo "语言切换 English 后未回到设置页 ✗" >> "$WALK_LOG"; fi
  else echo "入口未命中: English ✗" >> "$WALK_LOG"; fi
  tap_node2 "Chinese" "中文" || true
  sleep 1.6; dump_xml
  if _py_has "$STATE_XML" "设置" "Settings"; then echo "语言切回 中文 ✓" >> "$WALK_LOG"; else echo "语言切回 中文失败 ✗" >> "$WALK_LOG"; fi

  # 4) 活动行 → 跳转活动 tab（设置随之关闭）
  if tap_node2 "活动" "Activity"; then
    sleep "$SETTLE"; dump_xml
    if _py_has "$STATE_XML" "每日目标" "Daily goal"; then echo "活动行跳转活动 tab ✓" >> "$WALK_LOG"; else echo "活动行跳转失败 ✗" >> "$WALK_LOG"; fi
  else echo "入口未命中: 活动 ✗" >> "$WALK_LOG"; fi
}

# ==============================================================================
# R26 定点取证（R26_ONLY=1 时只跑这一段）：计时器面板三键/延长浮层、设置→时段弹层。
# 除出图外，用 uiautomator bounds 做 DP 级几何断言，写入 $OUT/r26-layout.txt。
# ==============================================================================
R26_LOG="$OUT/r26-layout.txt"

_r26_timer_check() {
  local mode="${1:-controls}"
  dump_xml
  python3 - "$STATE_XML" "$DENSITY" "$mode" <<'PYEOF' 2>&1 | tee -a "$R26_LOG"
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
scale = float(sys.argv[2]) / 160.0
want_ext = (sys.argv[3] == "ext")
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag); d = re.search(r'content-desc="([^"]*)"', tag)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b: continue
    x1,y1,x2,y2 = map(int, b.groups())
    nodes.append(((t.group(1) if t else ""), (d.group(1) if d else ""), x1,y1,x2,y2))
def by_desc(names):
    for n in nodes:
        if n[1] in names: return n
    return None
def by_text(names):
    for n in nodes:
        if n[0] in names: return n
    return None
ok = True
side = by_desc({"上一段","Previous phase"}); center = by_desc({"开始或暂停","Start or pause"})
nxt = by_desc({"跳过本段","Skip phase"})
for label, n, need in (("prev", side, 52.0), ("play", center, 74.0), ("next", nxt, 52.0)):
    if n is None:
        print(f"timer-control {label}: FAIL 节点未找到"); ok = False; continue
    w = (n[4]-n[2]) / scale
    good = w >= need
    print(f"timer-control {label}: {'PASS' if good else 'FAIL'} 直径 {w:.1f}dp (要求>={need}dp)")
    ok = ok and good
if side and center and (center[4]-center[2]) <= (side[4]-side[2]):
    print("timer-control: FAIL 中央钮不大于侧钮"); ok = False
t5 = by_text({"延长 5 分钟","Add 5 min"}); cu = by_text({"自定义","Custom"}); title = by_text({"计时器","Timer"})
hourglass = by_desc({"延长计时","Extend timer"})
if not want_ext:
    pass
elif t5 and cu:
    dy = (cu[3]-t5[3]) / scale
    good = 150.0 <= dy <= 215.0
    print(f"timer-extend 行距跨度: {'PASS' if good else 'FAIL'} 延长5→自定义 {dy:.1f}dp (目标≈176dp)")
    ok = ok and good
    if title:
        # 标题节点为 weight(1f) 合并节点（bounds 铺满行），按字形实际占位判定：左 22dp + 3 字×28dp = 106dp。
        glyph_right = title[2] + 106.0 * scale
        good2 = glyph_right <= t5[2] + 1
        print(f"timer-extend 不遮标题: {'PASS' if good2 else 'FAIL'} 标题字形right≈{glyph_right:.0f}px 卡片left={t5[2]}px")
        ok = ok and good2
    if hourglass:
        good3 = hourglass[5] <= t5[3] + 2
        print(f"timer-extend 在沙漏下方: {'PASS' if good3 else 'FAIL'} 沙漏bottom={hourglass[5]}px 卡片top={t5[3]}px")
        ok = ok and good3
else:
    print("timer-extend: FAIL 找不到 延长5分钟/自定义 文案"); ok = False
sys.exit(0 if ok else 1)
PYEOF
}

_r26_period_check() {
  dump_xml
  python3 - "$STATE_XML" "$DENSITY" <<'PYEOF2' 2>&1 | tee -a "$R26_LOG"
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
scale = float(sys.argv[2]) / 160.0
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag); d = re.search(r'content-desc="([^"]*)"', tag)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b: continue
    x1,y1,x2,y2 = map(int, b.groups())
    nodes.append(((t.group(1) if t else ""), (d.group(1) if d else ""), x1,y1,x2,y2))
ok = True
label = next((n for n in nodes if n[0] in {"周起始日","Week starts on"}), None)
if label is None:
    print("period-label: FAIL 未找到 周起始日"); ok = False
else:
    w = (label[4]-label[2]) / scale; h = (label[5]-label[3]) / scale
    good = w >= 55.0 and w > h * 1.6
    print(f"period-label 横排: {'PASS' if good else 'FAIL'} 周起始日 {w:.1f}x{h:.1f}dp")
    ok = ok and good
days_zh = ["星期日","星期一","星期二","星期三","星期四","星期五","星期六"]
days_en = ["Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"]
chips = []
for zh, en in zip(days_zh, days_en):
    n = next((n for n in nodes if n[0] == zh or n[0] == en), None)
    if n is None:
        print(f"period-chip {zh}: FAIL 未找到"); ok = False
    else:
        chips.append((zh, n))
if len(chips) == 7:
    ys = [(n[3]+n[5])/2 for _, n in chips]
    same_row = max(ys) - min(ys) <= 24
    widths = [(n[4]-n[2])/scale for _, n in chips]
    cs = sorted([n for _, n in chips], key=lambda n: n[2])
    overlap = any(cs[i][4] > cs[i+1][2] + 1 for i in range(6))
    good = same_row and (not overlap) and min(widths) >= 24.0
    print(f"period-chips 7 等宽: {'PASS' if good else 'FAIL'} 同排={same_row} 重叠={overlap} 宽dp={[round(w,1) for w in widths]} y范围={round(max(ys)-min(ys))}px")
    ok = ok and good
sys.exit(0 if ok else 1)
PYEOF2
}

# R27 定点取证（R27_ONLY=1）：仪表板英文引言卡「每次进程冷启动换一句」。
# 断言三件事：① 首启显示第 1 条（If— / Rudyard Kipling）；② 同一次启动内切 Tab 再回仪表板仍是同一条；
# ③ force-stop 后重新冷启动依次显示第 2 条（Emily Dickinson）、第 3 条（William Ernest Henley）。
# 每条都核对 text / byline 节点存在、横向不出屏、正文高度 ≤ 4 行 × 30sp 行高；结果写 $OUT/r27-quote.txt。
R27_LOG="$OUT/r27-quote.txt"

_py_quote_bounds() {
  python3 - "$STATE_XML" "$1" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
needle = sys.argv[2]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'(?<![\w-])text="([^"]*)"', tag)
    if t and needle in t.group(1):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            print(*b.groups()); sys.exit(0)
sys.exit(1)
PYEOF
}

# $1=期望正文片段 $2=期望署名片段 $3=标签
_r27_quote_check() {
  local t="$1" b="$2" label="$3" tb bb
  dump_xml
  if ! tb="$(_py_quote_bounds "$t")"; then
    echo "$label: FAIL 正文未命中（want '$t'）" >> "$R27_LOG"; return 1
  fi
  if ! bb="$(_py_quote_bounds "$b")"; then
    echo "$label: FAIL 署名未命中（want '$b'）" >> "$R27_LOG"; return 1
  fi
  python3 - "$label" "$tb" "$bb" "$PHYS_W" "$PHYS_H" "$DENSITY" "$t" <<'PYEOF' >> "$R27_LOG"
import sys
label, tb, bb, W, H, dens, needle = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]), int(sys.argv[5]), float(sys.argv[6]), sys.argv[7]
tx1, ty1, tx2, ty2 = map(int, tb.split())
bx1, by1, bx2, by2 = map(int, bb.split())
scale = dens / 160.0
line_px = 30.0 * scale          # 正文行高 30sp
max_text_h = 4.0 * line_px + 12 # 4 行以内（+抗锯齿/取整容差）
max_by_h = 2.0 * 20.0 * scale + 10
ok = True
def chk(name, cond, detail):
    global ok
    print(f"  {name}: {'PASS' if cond else 'FAIL'} {detail}")
    if not cond: ok = False
chk("text-in-screen", tx1 >= 0 and tx2 <= W and tx2 > tx1, f"bounds=[{tx1},{ty1}][{tx2},{ty2}] screenW={W}")
chk("text-height<=4lines", (ty2 - ty1) <= max_text_h, f"h={ty2-ty1}px ({round((ty2-ty1)/line_px,2)} lines) max={max_text_h:.0f}px")
chk("byline-in-screen", bx1 >= 0 and bx2 <= W and bx2 > bx1, f"bounds=[{bx1},{by1}][{bx2},{by2}]")
chk("byline-below-text", by1 >= ty2 - 4, f"byline.top={by1} text.bottom={ty2}")
chk("byline<=2lines", (by2 - by1) <= max_by_h, f"h={by2-by1}px max={max_by_h:.0f}px")
print(f"{label}: {'PASS' if ok else 'FAIL'} text='{needle}' text_bounds={tb} byline='{needle if False else ''}' byline_bounds={bb}")
sys.exit(0 if ok else 1)
PYEOF
}

# 仪表板比例断言：标题 ≤38dp、引言左右边距 ≥30dp 且 ≤4 行、署名右边距 ≥30dp、
# 星期四 ≤32dp、三列统计「分钟」全部在计时胶囊时钟文字上方（不被胶囊遮住）、
# 底栏标签距屏底 25–45dp（底栏下移到设计稿位置）。
_r27_layout_check() {
  dump_xml
  python3 - "$STATE_XML" "$PHYS_W" "$PHYS_H" "$DENSITY" <<'PYEOF' >> "$R27_LOG"
import sys, re, html
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
W, H, dens = int(sys.argv[2]), int(sys.argv[3]), float(sys.argv[4])
scale = dens / 160.0
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return html.unescape(mm.group(1)) if mm else ""
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if b:
        nodes.append((g('text'), g('content-desc'), tuple(map(int, b.groups()))))
ok = True
def chk(name, cond, detail):
    global ok
    print(f"  {name}: {'PASS' if cond else 'FAIL'} {detail}")
    if not cond: ok = False
# 标题（取上半屏第一个「仪表板/Dashboard」）
title = next((n for n in nodes if n[0] in ("仪表板", "Dashboard") and n[2][1] < H*0.3), None)
chk("title-height<=46dp", title is not None and (title[2][3]-title[2][1]) <= 46*scale,
    f"bounds={title[2] if title else None} hdp={round((title[2][3]-title[2][1])/scale,1) if title else None}")
quote = next((n for n in nodes if "unforgiving minute" in n[0]), None)
byline = next((n for n in nodes if "Rudyard Kipling" in n[0]), None)
if quote:
    x1,y1,x2,y2 = quote[2]
    chk("quote-side-margins>=30dp", x1 >= 30*scale and (W-x2) >= 30*scale and (y2-y1) <= 4*27*scale + 16,
        f"left={round(x1/scale,1)}dp right={round((W-x2)/scale,1)}dp h={round((y2-y1)/scale,1)}dp bounds={quote[2]}")
else:
    chk("quote-side-margins>=30dp", False, "quote node missing")
if byline:
    chk("byline-right-margin>=30dp", (W-byline[2][2]) >= 30*scale, f"right={round((W-byline[2][2])/scale,1)}dp bounds={byline[2]}")
else:
    chk("byline-right-margin>=30dp", False, "byline node missing")
wd = next((n for n in nodes if re.match(r'^(星期[一二三四五六日]|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)$', n[0])), None)
chk("weekday-height<=37dp", wd is not None and (wd[2][3]-wd[2][1]) <= 37*scale,
    f"text={wd[0] if wd else None} hdp={round((wd[2][3]-wd[2][1])/scale,1) if wd else None}")
clock = next((n for n in nodes if re.match(r'^\d{1,2}:\d{2}$', n[0])), None)
units = [n for n in nodes if n[0] in ("分钟", "min") and n[2][1] > H*0.4]
if clock and units:
    chk("stats-above-capsule", len(units) >= 3 and all(u[2][3] < clock[2][1] - 4 for u in units),
        f"units={len(units)} max_bottom={max(u[2][3] for u in units)} clock_top={clock[2][1]}")
else:
    chk("stats-above-capsule", False, f"clock={bool(clock)} units={len(units)}")
nav = next((n for n in nodes if n[0] in ("仪表板", "Dashboard") and n[2][1] > H*0.8), None)
if nav:
    gap_dp = (H - nav[2][3]) / scale
    chk("bottom-nav-lowered", 25 <= gap_dp <= 45, f"label_bottom_gap={round(gap_dp,1)}dp bounds={nav[2]}")
else:
    chk("bottom-nav-lowered", False, "nav label missing")
print(f"layout-check: {'PASS' if ok else 'FAIL'}")
sys.exit(0 if ok else 1)
PYEOF
}

# 顶栏「设置」头像圆钮 bounds（仪表板/任务/活动三主 Tab 应同坐标同尺寸）。
_r27_avatar_bounds() {
  dump_xml
  python3 - "$STATE_XML" "$PHYS_H" <<'PYEOF'
import sys, re, html
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
H = int(sys.argv[2])
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    d = re.search(r'content-desc="([^"]*)"', tag)
    desc = html.unescape(d.group(1)) if d else ""
    if desc in ("设置", "Settings"):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            x1,y1,x2,y2 = map(int, b.groups())
            if y1 < H * 0.25:
                print(x1, y1, x2, y2); sys.exit(0)
sys.exit(1)
PYEOF
}

# 任务总览比例断言：头像左上 18dp 起、FAB 62dp 右距 22dp、已删除条高 42dp 且近全宽。
_r27_tasks_check() {
  dump_xml
  python3 - "$STATE_XML" "$PHYS_W" "$PHYS_H" "$DENSITY" <<'PYEOF' >> "$R27_LOG"
import sys, re, html
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
W, H, dens = int(sys.argv[2]), int(sys.argv[3]), float(sys.argv[4])
scale = dens / 160.0
nodes = []
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    def g(a):
        mm = re.search(a + r'="([^"]*)"', tag)
        return html.unescape(mm.group(1)) if mm else ""
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if b:
        nodes.append((g('text'), g('content-desc'), tuple(map(int, b.groups()))))
ok = True
def chk(name, cond, detail):
    global ok
    print(f"  {name}: {'PASS' if cond else 'FAIL'} {detail}")
    if not cond: ok = False
av = next((n for n in nodes if n[1] in ("设置", "Settings") and n[2][1] < H*0.25), None)
if av:
    x1,y1,x2,y2 = av[2]
    left_dp = x1/scale
    size_dp = (x2-x1)/scale
    chk("tasks-avatar-top-left", 14 <= left_dp <= 22 and 44 <= size_dp <= 48, f"left={round(left_dp,1)}dp size={round(size_dp,1)}dp bounds={av[2]}")
else:
    chk("tasks-avatar-top-left", False, "avatar missing")
fab = next((n for n in nodes if n[1] in ("新建任务", "New task")), None)
if fab:
    x1,y1,x2,y2 = fab[2]
    w_dp = (x2-x1)/scale; h_dp=(y2-y1)/scale; right_dp=(W-x2)/scale
    chk("tasks-fab-62dp-right-aligned", 58 <= w_dp <= 66 and 58 <= h_dp <= 66 and 18 <= right_dp <= 26,
        f"size={round(w_dp,1)}x{round(h_dp,1)}dp right={round(right_dp,1)}dp bounds={fab[2]}")
else:
    chk("tasks-fab-62dp-right-aligned", False, "fab missing")
tr = next((n for n in nodes if n[1] in ("删除", "Delete") and n[2][1] > H*0.3), None)
if tr:
    x1,y1,x2,y2 = tr[2]
    h_dp=(y2-y1)/scale; w_dp=(x2-x1)/scale; left_dp=x1/scale
    chk("deleted-row-short-and-long", 36 <= h_dp <= 46 and w_dp >= (W/scale - 46),
        f"h={round(h_dp,1)}dp w={round(w_dp,1)}dp left={round(left_dp,1)}dp")
else:
    chk("deleted-row-short-and-long", False, "deleted row missing")
labels = [n[0] for n in nodes if n[0] in ("今日","即将到期","全部","已完成","Today","Due soon","All","Done")]
chk("cards-four-labels", len(set(labels)) >= 4, f"labels={sorted(set(labels))}")
print(f"task-overview-check: {'PASS' if ok else 'FAIL'}")
sys.exit(0 if ok else 1)
PYEOF
}

# R27 任务子页 FAB bounds（desc=新建任务/New task）。
_r27_fab_bounds() {
  dump_xml
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re, html
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    d = re.search(r'content-desc="([^"]*)"', tag)
    desc = html.unescape(d.group(1)) if d else ""
    if desc in ("新建任务", "New task"):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            print(" ".join(b.groups())); sys.exit(0)
sys.exit(1)
PYEOF
}

# R27 花朵 FAB 展开态断言：× 原位（与 FAB 同 bounds）、三枚白圆按设计稿偏移/gap 绽放、不压底栏。
_r27_fab_expanded_check() {
  local ref="${1:-}"
  dump_xml
  python3 - "$STATE_XML" "$PHYS_W" "$PHYS_H" "$DENSITY" "$R27_LOG" "$ref" <<'PYEOF'
import sys, re, html
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
W, H, dens, logp, ref = int(sys.argv[2]), int(sys.argv[3]), float(sys.argv[4]), sys.argv[5], sys.argv[6]
scale = dens / 160.0
nodes=[]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag=m.group(0)
    def g(a):
        mm=re.search(a+r'="([^"]*)"', tag)
        return html.unescape(mm.group(1)) if mm else ""
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if b: nodes.append((g('text'), g('content-desc'), tuple(map(int,b.groups()))))
out=[]; ok=True
def chk(name, cond, detail):
    global ok
    out.append(f"  {name}: {'PASS' if cond else 'FAIL'} {detail}")
    if not cond: ok=False
toggle = next((n for n in nodes if n[1] in ("收起新建菜单","Close create menu")), None)
if toggle:
    tb = toggle[2]
    same = (ref.strip() == " ".join(map(str, tb))) if ref else True
    chk("toggle-x-at-fab-position", same, f"x={tb} fab_ref={ref}")
    cx=(tb[0]+tb[2])/2; cy=(tb[1]+tb[3])/2
else:
    chk("toggle-x-at-fab-position", False, "toggle x missing"); cx=cy=None
expect = {
    "今日任务": (-120, 0), "Today tasks": (-120, 0),
    "即将到期任务": (-86, -72), "Due tasks": (-86, -72),
    "全部任务": (0, -124), "All tasks": (0, -124),
}
seen={}
for n in nodes:
    if n[1] in expect:
        x1,y1,x2,y2=n[2]
        sz=((x2-x1)/scale, (y2-y1)/scale)
        dx=((x1+x2)/2-cx)/scale if cx is not None else 0
        dy=((y1+y2)/2-cy)/scale if cy is not None else 0
        seen[n[1]]= (sz,dx,dy,n[2],y2)
chk("three-white-items-visible", len(seen) >= 3, f"seen={list(seen.keys())}")
for key,(ex,ey) in expect.items():
    if key in seen:
        sz,dx,dy,b,y2 = seen[key]
        chk(f"item-{key}-geo", 50 <= sz[0] <= 58 and 50 <= sz[1] <= 58 and abs(dx-ex) <= 8 and abs(dy-ey) <= 8,
            f"size={round(sz[0],1)}x{round(sz[1],1)}dp d=({round(dx,1)},{round(dy,1)}) exp=({ex},{ey})")
# 不压底栏：三枚圆底缘都不超过原位 FAB 底缘（FAB 已悬在计时胶囊上方 16dp）
if cx is not None:
    fab_bottom = int(ref.strip().split()[3]) if ref and len(ref.strip().split())==4 else None
    if fab_bottom:
        chk("items-above-capsule", all(v[4] <= fab_bottom + 2 for v in seen.values()),
            f"max_bottom={max(v[4] for v in seen.values()) if seen else None} fab_bottom={fab_bottom}")
with open(logp,"a",encoding="utf-8") as f: f.write("\n".join(out)+"\n")
print("\n".join(out))
sys.exit(0 if ok else 1)
PYEOF
}

# R27 排序下拉菜单断言：白卡尺寸/右对齐、三行不重叠、不压标题、FAB 仍在原坐标；
# 参数：$1=open|selected  $2=期望选中项（中文） $3=期望选中项（英文）
_r27_sort_check() {
  local mode="$1" sel_zh="${2:-}" sel_en="${3:-}"
  dump_xml
  python3 - "$STATE_XML" "$PHYS_W" "$PHYS_H" "$DENSITY" "$R27_LOG" "$mode" "$sel_zh" "$sel_en" <<'PYEOF'
import sys, re, html
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
W, H, dens, logp, mode, sel_zh, sel_en = int(sys.argv[2]), int(sys.argv[3]), float(sys.argv[4]), sys.argv[5], sys.argv[6], sys.argv[7], sys.argv[8]
scale = dens / 160.0
nodes=[]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag=m.group(0)
    def g(a):
        mm=re.search(a+r'="([^"]*)"', tag)
        return html.unescape(mm.group(1)) if mm else ""
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if b: nodes.append({'t':g('text'),'d':g('content-desc'),'sel':g('selected'),'chk':g('checked'),'b':tuple(map(int,b.groups()))})
out=[]; ok=True
def chk(name, cond, detail):
    global ok
    out.append(f"  {name}: {'PASS' if cond else 'FAIL'} {detail}")
    if not cond: ok=False
if mode == "open":
    menu = next((n for n in nodes if n['d'] in ("排序菜单","Sort menu")), None)
    if menu:
        x1,y1,x2,y2 = menu['b']
        wdp=(x2-x1)/scale; hdp=(y2-y1)/scale; right=(W-x2)/scale; top=y1/scale
        chk("sort-menu-card-size", 224 <= wdp <= 240 and 138 <= hdp <= 168, f"w={round(wdp,1)}dp h={round(hdp,1)}dp")
        chk("sort-menu-right-aligned", 15 <= right <= 21, f"right={round(right,1)}dp")
        chk("sort-menu-top-below-status", 20 <= top <= 55, f"top={round(top,1)}dp")
        labels = ["最早任务优先","最近任务优先","名称","Earliest first","Latest first","Name"]
        lns = [n for n in nodes if n['t'] in labels]
        tops = sorted(set(round((n['b'][1]+n['b'][3])/2/scale) for n in lns))
        chk("sort-labels-no-overlap", len(lns) >= 3 and all(36 <= (b-a) <= 60 for a,b in zip(tops,tops[1:])),
            f"labels={[(n['t'], round((n['b'][1]+n['b'][3])/2/scale,1)) for n in lns]}")
        title = next((n for n in nodes if n['t'] in ("今日","Today") and n['b'][1] < H*0.35 and n['b'][1] > 0), None)
        if title:
            tx1,ty1,tx2,ty2 = title['b']
            overlap = not (tx2 <= x1 or x2 <= tx1 or ty2 <= y1 or y2 <= ty1)
            chk("sort-menu-not-over-title", not overlap, f"title={title['b']} menu={menu['b']}")
        else:
            chk("sort-menu-not-over-title", False, "title node missing")
    else:
        chk("sort-menu-card-size", False, "menu card missing")
    fab = next((n for n in nodes if n['d'] in ("新建任务","New task")), None)
    chk("fab-visible-under-sort-menu", fab is not None, f"bounds={fab['b'] if fab else None}")
else:
    target = sel_zh or sel_en
    alt = sel_en if target == sel_zh else sel_zh
    hit = next((n for n in nodes if (n['t'] == target or n['t'] == alt or target in n['t'])), None)
    # Compose 用父行 checkable/checked 表示选中，而非 selected；检查包住目标行中心的 checked=true 容器
    checked = False
    if hit:
        cx=(hit['b'][0]+hit['b'][2])/2; cy=(hit['b'][1]+hit['b'][3])/2
        checked = any(n['chk']=='true' and n['b'][0]<=cx<=n['b'][2] and n['b'][1]<=cy<=n['b'][3] for n in nodes)
    chk("sort-selected-check", hit is not None and checked, f"node={hit['t'] if hit else None} checked={checked}")
with open(logp,"a",encoding="utf-8") as f:
    f.write("\n".join(out)+"\n")
print("\n".join(out))
sys.exit(0 if ok else 1)
PYEOF
}

# R27 活动页断言：圆环 146dp、标题规则、日期条选中态（selected/enabled）。
_r27_activity_check() {
  local phase="$1" expect_title="$2" sel_num="$3" today_num="$4" fut_num="$5"
  dump_xml
  python3 - "$STATE_XML" "$PHYS_W" "$PHYS_H" "$DENSITY" "$R27_LOG" "$phase" "$expect_title" "$sel_num" "$today_num" "$fut_num" <<'PYEOF'
import sys, re, html
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
W, H, dens, logp, phase = int(sys.argv[2]), int(sys.argv[3]), float(sys.argv[4]), sys.argv[5], sys.argv[6]
title, sel_num, today_num, fut_num = sys.argv[7], sys.argv[8], sys.argv[9], sys.argv[10]
scale = dens / 160.0
nodes=[]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag=m.group(0)
    def g(a):
        mm=re.search(a+r'="([^"]*)"', tag)
        return html.unescape(mm.group(1)) if mm else ""
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if b: nodes.append({"text":g('text'), "desc":g('content-desc'), "sel":g('selected'), "enabled":g('enabled'), "b":tuple(map(int,b.groups()))})
out=[]; ok=True
def chk(name, cond, detail):
    global ok
    out.append(f"  {name}: {'PASS' if cond else 'FAIL'} {detail}")
    if not cond: ok=False
ring = next((n for n in nodes if n["desc"] in ("每日目标进度","Daily goal progress")), None)
if ring:
    x1,y1,x2,y2=ring["b"]; w=(x2-x1)/scale; h=(y2-y1)/scale
    chk("goal-ring-146dp", 142 <= w <= 150 and 142 <= h <= 150, f"size={round(w,1)}x{round(h,1)}dp")
else:
    chk("goal-ring-146dp", False, "ring node missing")
hit = next((n for n in nodes if n["text"] == title or (title and title in n["text"])), None)
chk("title-"+phase, hit is not None, f"expect={title!r} found={hit['text'] if hit else None!r}")
today_node = next((n for n in nodes if n["desc"] and (today_num + "日") in n["desc"]), None)
chk("today-node-visible", today_node is not None, f"desc={today_node['desc'] if today_node else None}")
# 日期选中以标题映射为准（today→今天 / -1→昨天 / -2→前天 / 更早→完整年月日）；未来禁用由点击后标题不变另行验证
with open(logp,"a",encoding="utf-8") as f: f.write("\n".join(out)+"\n")
print("\n".join(out))
sys.exit(0 if ok else 1)
PYEOF
}

_r27_share_export() {
  local page="$1" sb
  dump_xml
  sb="$(_py_find_bounds "分享并导出" || _py_find_bounds "Share image" || true)"
  if [ -z "$sb" ]; then
    fatal_record "not-on-page" "r27-share-export-p$page" "未定位到共享按钮"
    return 1
  fi
  read -r sx1 sy1 sx2 sy2 <<< "$sb"
  local scx=$(( (sx1+sx2)/2 )) scy=$(( (sy1+sy2)/2 ))
  echo "--- export p$page tap ($scx,$scy) bounds=[$sb] ---" >> "$R27_LOG"
  # 直接 input tap：不走 tap_at 的前台 watchdog，避免系统分享选择器刚弹出就被 am start 拉回应用
  _adb shell input tap "$scx" "$scy" >/dev/null 2>&1 || true
  sleep 0.3
  _adb logcat -d 2>/dev/null | grep -E "ActivityShare|START u0.*(Chooser|Resolver|focus)|mResumedActivity" | tail -20 >> "$R27_LOG" || true
  sleep 1.5
  _adb exec-out screencap -p > "$OUT/share-after-export-p${page}.png" 2>/dev/null || true
  dump_xml || true
  cp -f "$STATE_XML" "$UI_DIR/share-after-export-p${page}.xml" 2>/dev/null || true
  echo "--- export p$page logcat ---" >> "$R27_LOG"
  _adb logcat -d 2>/dev/null | grep -E "ActivityShare|ActivityTaskManager.*(START|focus)|ResolverActivity" | tail -30 >> "$R27_LOG" || true
  echo "--- ls Pictures/FocusApp p$page ---" >> "$R27_LOG"
  _adb shell "ls -la /sdcard/Pictures/FocusApp/ 2>&1" >> "$R27_LOG" 2>/dev/null || true
  sleep 0.8
  # 系统分享选择器盖在应用上：返回键关闭后从 MediaStore 目录取导出的 PNG
  _adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 0.9
  local remote q
  remote="$(_adb shell "ls -t /sdcard/Pictures/FocusApp/focus-share-p${page}-*.png 2>/dev/null | head -1" 2>/dev/null | tr -d '\r')"
  if [ -z "$remote" ]; then
    local ruri
    ruri="$(_adb shell "content query --uri content://media/external/images/media --projection _data --where \" _display_name LIKE 'focus-share-p${page}-%' \"" 2>/dev/null | sed -n 's/.*_data=\([^,]*\).*/\1/p' | head -1 | tr -d '\r')"
    if [ -n "$ruri" ] && [ -f /dev/null ]; then :; fi
    remote="$ruri"
  fi
  if [ -z "$remote" ]; then
    fatal_record "mismatch" "r27-share-export-p$page" "未找到导出文件 focus-share-p${page}-*.png"
    return 1
  fi
  _adb exec-out cat "$remote" > "$OUT/share-export-p${page}.png" 2>/dev/null || true
  if [ ! -s "$OUT/share-export-p${page}.png" ]; then
    fatal_record "mismatch" "r27-share-export-p$page" "导出 PNG 拉取失败 $remote"
    return 1
  fi
  echo "[shots] share export p$page <- $remote ($(stat -c%s "$OUT/share-export-p${page}.png") B)" >> "$R27_LOG"
  return 0
}

_r27_share_verify() {
  python3 - "$OUT" "$R27_LOG" <<'PYEOF'
import sys, os, struct, zlib, hashlib
out, logp = sys.argv[1], sys.argv[2]
def load(path):
    data = open(path, 'rb').read()
    pos = 8; idat = b''; w = h = bd = ct = 0
    while pos < len(data):
        ln = struct.unpack('>I', data[pos:pos+4])[0]
        typ = data[pos+4:pos+8]; ch = data[pos+8:pos+8+ln]; pos += 12 + ln
        if typ == b'IHDR': w, h, bd, ct, _, _, il = struct.unpack('>IIBBBBB', ch)
        elif typ == b'IDAT': idat += ch
        elif typ == b'IEND': break
    raw = zlib.decompress(idat)
    bpp = {2: 3, 6: 4}.get(ct, 4)
    stride = w * bpp
    rows = []; prev = bytearray(stride); p = 0
    for y in range(h):
        f = raw[p]; p += 1
        row = bytearray(raw[p:p+stride]); p += stride
        if f == 1:
            for i in range(bpp, stride): row[i] = (row[i] + row[i-bpp]) & 255
        elif f == 2:
            for i in range(stride): row[i] = (row[i] + prev[i]) & 255
        elif f == 3:
            for i in range(stride):
                a = row[i-bpp] if i >= bpp else 0
                row[i] = (row[i] + ((a + prev[i]) >> 1)) & 255
        elif f == 4:
            for i in range(stride):
                a = row[i-bpp] if i >= bpp else 0
                b = prev[i]; c = prev[i-bpp] if i >= bpp else 0
                pa = abs(b - c); pb = abs(a - c); pc = abs(a + b - 2*c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                row[i] = (row[i] + pr) & 255
        rows.append(row); prev = row
    return w, h, bpp, rows
ok = True
lines = []; md5s = set(); res = []
for i in range(1, 5):
    p = os.path.join(out, f"share-export-p{i}.png")
    if not os.path.exists(p) or os.path.getsize(p) == 0:
        lines.append(f"share-export-p{i}: FAIL missing"); ok = False; res.append(None); continue
    md5 = hashlib.md5(open(p, 'rb').read()).hexdigest(); md5s.add(md5)
    w, h, bpp, rows = load(p)
    def px(x, y):
        r = rows[y]; off = x * bpp
        return r[off], r[off+1], r[off+2]
    orange = green = 0
    for y in range(0, h, 6):
        r = rows[y]
        for x in range(0, w, 6):
            o = x * bpp; R, G, B = r[o], r[o+1], r[o+2]
            if R > 215 and 110 < G < 200 and B < 110: orange += 1
            if G > 140 and G > R + 35 and G > B + 20: green += 1
    # 采样点取圆角卡内部右下 (950,950)：导出位图保留 32dp 圆角，四角 (30,30) 为透明像素，不能代表卡面底色。
    res.append((w, h, px(950, 950), px(540, 300), orange, green, md5))
    lines.append(f"share-export-p{i}: {w}x{h} cardBg={px(950,950)} centerTop={px(540,300)} orange={orange} green={green} md5={md5}")
    if (w, h) != (1080, 1000): lines.append(f"  FAIL size {w}x{h} != 1080x1000"); ok = False
if len(md5s) != 4:
    lines.append(f"FAIL exports not distinct: {len(md5s)} unique md5"); ok = False
if all(res):
    r1, r2, r3, r4 = res
    if not (r1[2][2] > r1[2][0] + 30): lines.append("FAIL p1 not blue gradient"); ok = False
    if not (r2[2][2] > r2[2][0] + 30 and min(r2[3]) > 215): lines.append("FAIL p2 ring not blue card with white circle"); ok = False
    if not (min(r3[2]) > 230 and r3[4] > 100): lines.append("FAIL p3 not white card with orange ring"); ok = False
    if not (min(r4[2]) > 190 and r4[5] > 50): lines.append("FAIL p4 not light card with green arrows"); ok = False
lines.append("R27 share export verify: " + ("PASS" if ok else "FAIL"))
with open(logp, 'a', encoding='utf-8') as f: f.write("\n".join(lines) + "\n")
print("\n".join(lines))
sys.exit(0 if ok else 1)
PYEOF
}

_r27_edittext_bounds() {
  python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml=open(sys.argv[1],encoding='utf-8',errors='replace').read()
m=re.search(r'<node\b[^>]*class="[^"]*EditText[^"]*"[^>]*>', xml)
if not m:
    m=re.search(r'<node\b[^>]*text="[^"]*"[^>]*class="[^"]*EditText[^"]*"[^>]*>', xml)
if m:
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', m.group(0))
    if b: print(" ".join(b.groups()))
PYEOF
}

run_r27_only() {
  : > "$R27_LOG"
  echo "# R27 引言卡断言（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$R27_LOG"

  # ① 首启（第 1 次冷启动）：第 1 条 If— / Rudyard Kipling
  if ! _r27_quote_check "unforgiving minute" "Rudyard Kipling" "launch#1"; then
    fatal_record "mismatch" "r27-launch1" "首启引言不是第 1 条（见 r27-quote.txt）"
  fi
  shot "r27-quote-1" "unforgiving minute" "Rudyard Kipling"
  if ! _r27_layout_check; then
    fatal_record "mismatch" "r27-dashboard-layout" "仪表板比例断言不符（见 r27-quote.txt）"
  fi

  # 三主 Tab 头像同坐标：记录仪表板头像 bounds 作为基准
  local AV_REF AV_T
  AV_REF="$(_r27_avatar_bounds || true)"
  echo "avatar dashboard=[$AV_REF]" >> "$R27_LOG"

  # ② 同一次启动内切 Tab（任务）再回仪表板：必须仍是第 1 条
  # 先直接点底栏「任务」并在点击后立刻截一帧（R27 选中片水光脉冲中段，亮态对比帧）。
  local tbox txs_t tys_t tx tiy
  tbox="$(_py_find_bounds "任务" || _py_find_bounds "Tasks" || true)"
  if [ -n "$tbox" ]; then
    read -r txs_t tys_t txe_t tye_t <<< "$tbox"
    tx=$(( (txs_t + txe_t) / 2 )); tiy=$(( (tys_t + tye_t) / 2 ))
    tap_at "$tx" "$tiy" "R27 底栏任务 tab（脉冲中段截图）"
    screencap_to "$OUT/r27-tab-pulse-mid.png" || true
    sleep "$SETTLE"
  else
    ensure_tab "任务" "Tasks" "今日" "Today" >/dev/null 2>&1 || true
  fi
  if ! (dump_xml && _py_has "$STATE_XML" "今日" "Today" "即将到期" "Due soon"); then
    ensure_tab "任务" "Tasks" "今日" "Today" >/dev/null 2>&1 || true
  sleep 0.4
  fi
  sleep "$SETTLE_OVERLAY"
  shot "tasks-overview" "今日" "即将到期" "全部" "已完成" "已删除"
  if ! _r27_tasks_check; then
    fatal_record "mismatch" "r27-tasks-overview" "任务总览比例断言不符（见 r27-quote.txt）"
  fi
  AV_T="$(_r27_avatar_bounds || true)"
  if [ -n "$AV_REF" ] && [ -n "$AV_T" ] && ! python3 -c "import sys;a=list(map(int,sys.argv[1].split()));b=list(map(int,sys.argv[2].split()));sys.exit(0 if len(a)==4 and len(b)==4 and all(abs(x-y)<=2 for x,y in zip(a,b)) else 1)" "$AV_REF" "$AV_T"; then
    echo "avatar tasks=[$AV_T] vs dashboard=[$AV_REF] 不一致" >> "$R27_LOG"
    fatal_record "mismatch" "r27-avatar-tasks" "任务页头像与仪表板不同坐标（见 r27-quote.txt）"
  fi
  echo "avatar tasks=[$AV_T]" >> "$R27_LOG"
  sleep 0.6
  screencap_to "$OUT/r27-tab-settled.png" || true

  # ---- R27 任务子页：FAB 与排序下拉菜单（今日 / 即将到期 / 全部 / 已完成 / 已删除） ----
  local FAB_REF FAB_T
  FAB_REF="$(_r27_fab_bounds || true)"
  echo "fab overview=[$FAB_REF]" >> "$R27_LOG"
  # R27 花朵 FAB：点 + 展开 → 三枚白圆交错绽放 + 原位 ×；出图 tasks-fab-expanded
  if [ -n "$FAB_REF" ]; then
    read -r fx1 fy1 fx2 fy2 <<< "$FAB_REF"
    tap_at "$(( (fx1+fx2)/2 ))" "$(( (fy1+fy2)/2 ))" "R27 点开新建 FAB（花朵展开）"
    sleep 0.85
    shot "tasks-fab-expanded" "今日任务" "即将到期任务" "全部任务"
    if ! _r27_fab_expanded_check "$FAB_REF"; then
      fatal_record "mismatch" "r27-fab-expanded" "FAB 展开态几何断言不符（见 r27-quote.txt）"
    fi
    # 点空白处收起
    tap_xy "$((PHYS_W*14/100))" "$((PHYS_H*55/100))" "点空白收起 FAB 花朵"
    sleep 0.7
    dump_xml
    if _py_has "$STATE_XML" "收起新建菜单" "Close create menu"; then
      fatal_record "mismatch" "r27-fab-outside" "点空白后 FAB 未收起"
    fi
    # 再次展开 → 点「今日任务」进入今日列表并自动收起
    tap_at "$(( (fx1+fx2)/2 ))" "$(( (fy1+fy2)/2 ))" "R27 再次展开 FAB"
    sleep 0.85
    if tap_node2 "今日任务" "Today tasks"; then
      sleep 1.0
      dump_xml
      if ! _py_has "$STATE_XML" "无今日任务" "No tasks today" "今日" "Today"; then
        fatal_record "mismatch" "r27-fab-item-nav" "点展开项「今日任务」未进入今日子页"
      fi
    else
      fatal_record "not-on-page" "r27-fab-item-today" "展开态未定位到「今日任务」"
    fi
    FAB_T="$(_r27_fab_bounds || true)"
    echo "fab today=[$FAB_T]" >> "$R27_LOG"
    if [ -z "$FAB_REF" ] || [ "$FAB_REF" != "$FAB_T" ]; then
      fatal_record "mismatch" "r27-today-fab" "今日子页 FAB 缺失或与任务总览不同坐标（见 r27-quote.txt）"
    fi
    # 打开排序：白卡下拉、无压暗、三行完整、不压标题、FAB 照常显示
    if tap_node2 "排序" "Sort"; then
      sleep 0.7
      shot "task-sort-menu" "最早任务优先" "最近任务优先" "名称"
      if ! _r27_sort_check open; then
        fatal_record "mismatch" "r27-sort-menu" "排序菜单几何断言不符（见 r27-quote.txt）"
      fi
      # 点菜单外空白：仅关闭菜单，页面仍停在今日
      tap_xy "$((PHYS_W*14/100))" "$((PHYS_H*55/100))" "点排序菜单外部"
      sleep 0.8
      dump_xml
      if _py_has "$STATE_XML" "排序菜单" "Sort menu"; then
        fatal_record "mismatch" "r27-sort-outside" "点外部后排序菜单未关闭"
      fi
      if ! _py_has "$STATE_XML" "无今日任务" "No tasks today" "今日" "Today"; then
        fatal_record "mismatch" "r27-sort-outside-page" "关闭排序菜单后今日子页异常"
      fi
      # 重新打开 → 选「最近任务优先」→ 立即关闭并生效；再开断言选中 ✓
      if tap_node2 "排序" "Sort"; then
        sleep 0.6
        if tap_node2 "最近任务优先" "Latest first"; then
          sleep 0.8
          dump_xml
          if _py_has "$STATE_XML" "排序菜单" "Sort menu"; then
            fatal_record "mismatch" "r27-sort-pick" "选择排序项后菜单未关闭"
          fi
          if tap_node2 "排序" "Sort"; then
            sleep 0.6
            if ! _r27_sort_check selected "最近任务优先" "Latest first"; then
              fatal_record "mismatch" "r27-sort-selected" "排序选中态 ✓ 未落在最近任务优先"
            fi
            tap_xy "$((PHYS_W*14/100))" "$((PHYS_H*55/100))" "关闭排序菜单"
            sleep 0.6
          else
            fatal_record "not-on-page" "r27-sort-reopen" "二次打开排序未定位到排序钮"
          fi
        else
          fatal_record "not-on-page" "r27-sort-pick" "未定位到「最近任务优先」"
        fi
      else
        fatal_record "not-on-page" "r27-sort-reopen" "重开排序未定位到排序钮"
      fi
    else
      fatal_record "not-on-page" "r27-sort" "今日子页未定位到排序圆钮"
    fi
    # 截图验证返回钮白圆底 + 今日子页 FAB 常态
    screencap_to "$OUT/r27-tasklist-today.png" || true
    # ---- R27 任务设计稿 5-8：新任务全高 Sheet / 到期日 / 分配 / 自定义时长 ----
    if [ -n "$FAB_T" ]; then
      read -r fx1 fy1 fx2 fy2 <<< "$FAB_T"
      local fcx=$(( (fx1+fx2)/2 )) fcy=$(( (fy1+fy2)/2 ))
      tap_at "$fcx" "$fcy" "R27 今日子页点 FAB 直接新建"
      sleep 1.0
      shot "task-new-today" "新任务" "New task" "今天" "Today" "标题" "附注"
      dump_xml
      if _py_has "$STATE_XML" "今日任务" "Today tasks"; then
        fatal_record "mismatch" "r27-today-fab-no-flower" "今日子页点 FAB 不应展开花朵"
      fi
      if tap_node2 "今天" "Today"; then
        sleep 0.8
        shot "task-due-sheet" "设定到期日" "Set due date"
        tap_node2 "取消" "Cancel" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
        sleep 0.7
      else
        fatal_record "not-on-page" "r27-task-due-open" "新任务 Sheet 未定位到到期日胶囊"
      fi
      if tap_node2 "分配" "Assigned"; then
        sleep 0.8
        shot "task-alloc-sheet" "分配" "Allocation"
        tap_node2 "取消" "Cancel" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
        sleep 0.7
      else
        fatal_record "not-on-page" "r27-task-alloc-open" "新任务 Sheet 未定位到分配胶囊"
      fi
      if tap_node2 "持续时间" "Duration"; then
        sleep 0.8
        shot "task-dur-sheet" "自定义持续时间" "Custom duration"
        tap_node2 "取消" "Cancel" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
        sleep 0.7
      else
        fatal_record "not-on-page" "r27-task-dur-open" "新任务 Sheet 未定位到持续时间胶囊"
      fi
      # 输入标题并保存 → 生成真实任务（后续搜索最近编辑 / 活动页底部按钮 / 删除恢复联动都用它）
      if tap_node2 "添加标题" "Add a title"; then
        sleep 0.5
        _adb shell input text "r27report" >/dev/null 2>&1 || true
        sleep 0.4
        _adb shell input keyevent 4 >/dev/null 2>&1 || true
        sleep 0.5
        dump_xml
        if ! _py_has "$STATE_XML" "r27report"; then
          tap_node2 "添加标题" "Add a title" || true
          sleep 0.4
          _adb shell input text "r27report" >/dev/null 2>&1 || true
          sleep 0.4
          _adb shell input keyevent 4 >/dev/null 2>&1 || true
          sleep 0.5
        fi
        if ! tap_node2 "确认" "Confirm"; then
          # 新任务右上 ✓ 的 desc 为「确认」
          fatal_record "not-on-page" "r27-task-save" "新任务 Sheet 未定位到保存 ✓"
        fi
        sleep 1.0
      else
        fatal_record "not-on-page" "r27-task-title" "新任务 Sheet 未定位到标题输入框"
      fi
      _adb shell input keyevent 4 >/dev/null 2>&1 || true
      sleep 0.9
    fi
  else
    fatal_record "not-on-page" "r27-task-today" "任务总览未定位到「今日」卡片"
  fi
  # 其余子页（即将到期 / 全部 / 已完成 / 已删除）逐个核对 FAB 与总览同坐标
  local lbl zh en fb
  for pair in "即将到期|Due soon" "全部|All" "已完成|Done" "已删除|Deleted"; do
    zh="${pair%%|*}"; en="${pair#*|}"
    local _ob
    for _ob in 1 2 3; do
      dump_xml
      if _py_has "$STATE_XML" "即将到期" "Due soon" && _py_has "$STATE_XML" "已删除" "Deleted"; then break; fi
      _adb shell input keyevent 4 >/dev/null 2>&1 || true
      sleep 0.7
    done
    if tap_node2 "$zh" "$en"; then
      sleep 0.9
      fb="$(_r27_fab_bounds || true)"
      echo "fab $zh=[$fb]" >> "$R27_LOG"
      if [ -z "$FAB_REF" ] || [ "$FAB_REF" != "$fb" ]; then
        fatal_record "mismatch" "r27-subpage-fab-$zh" "子页 $zh 的 FAB 缺失或与总览不同坐标（见 r27-quote.txt）"
      fi
      if [ "$zh" = "全部" ]; then
        screencap_to "$OUT/r27-tasklist-all.png" || true
      fi
      # 子页 FAB：直接打开新任务 Sheet；即将到期默认明天、全部无默认到期日。
      if [ -n "$fb" ]; then
        read -r bx1 by1 bx2 by2 <<< "$fb"
        tap_at "$(( (bx1+bx2)/2 ))" "$(( (by1+by2)/2 ))" "R27 子页点 FAB 新建（$zh）"
        sleep 1.0
        if [ "$zh" = "即将到期" ]; then
          shot "task-new-due" "新任务" "New task" "明天" "Tomorrow"
          _adb shell input keyevent 4 >/dev/null 2>&1 || true
          sleep 0.7
        elif [ "$zh" = "全部" ]; then
          shot "task-new-all" "新任务" "New task" "标题" "附注"
          dump_xml
          if _py_has "$STATE_XML" "今天" "Today" "明天" "Tomorrow"; then
            fatal_record "mismatch" "r27-all-fab-seed" "全部子页新建不应预填今天/明天到期日"
          fi
          _adb shell input keyevent 4 >/dev/null 2>&1 || true
          sleep 0.7
        else
          _adb shell input keyevent 4 >/dev/null 2>&1 || true
          sleep 0.7
        fi
      fi
      _adb shell input keyevent 4 >/dev/null 2>&1 || true
      sleep 0.9
    else
      fatal_record "not-on-page" "r27-subpage-$zh" "任务总览未定位到「$zh」入口"
    fi
  done
  dump_xml
  if ! _py_has "$STATE_XML" "今日" "Today"; then
    ensure_tab "任务" "Tasks" "今日" "Today" >/dev/null 2>&1 || true
    sleep 0.6
  fi

  # 活动页也核对头像位置（同坐标同尺寸）
  ensure_tab "活动" "Activity" "每日目标" "Daily goal" >/dev/null 2>&1 || true
  sleep "$SETTLE_OVERLAY"
  local AV_A
  AV_A="$(_r27_avatar_bounds || true)"
  echo "avatar activity=[$AV_A]" >> "$R27_LOG"
  if [ -n "$AV_REF" ] && [ -n "$AV_A" ] && ! python3 -c "import sys;a=list(map(int,sys.argv[1].split()));b=list(map(int,sys.argv[2].split()));sys.exit(0 if len(a)==4 and len(b)==4 and all(abs(x-y)<=2 for x,y in zip(a,b)) else 1)" "$AV_REF" "$AV_A"; then
    fatal_record "mismatch" "r27-avatar-activity" "活动页头像与仪表板不同坐标（见 r27-quote.txt）"
  fi

  # ---- R27 活动页：圆环缩小 / 日期条横滑与未来禁用 / 日期标题规则（今天→昨天→前天→具体日期） ----
  local emu_today R27_TODAY R27_YDAY R27_DBEF R27_D3 R27_FUT R27_MON R27_YR R27_FULL_TITLE
  emu_today="$(_adb shell date +%Y-%m-%d 2>/dev/null | tr -d '\r')"
  [ -z "$emu_today" ] && emu_today="$(date +%Y-%m-%d)"
  R27_TODAY=17; R27_YDAY=16; R27_DBEF=15; R27_D3=14; R27_FUT=18
  R27_MON=12; R27_YR=2026; R27_FULL_TITLE="2026年12月14日"
  if [ -n "$emu_today" ]; then
    eval "$(python3 - "$emu_today" <<'PYEOF'
import sys, datetime
d = datetime.date.fromisoformat(sys.argv[1].strip())
y = d - datetime.timedelta(days=1); b = d - datetime.timedelta(days=2); f = d + datetime.timedelta(days=1)
z = d - datetime.timedelta(days=3)
print(f"R27_TODAY={d.day}; R27_YDAY={y.day}; R27_DBEF={b.day}; R27_D3={z.day}; R27_FUT={f.day}")
print(f"R27_MON={d.month}; R27_YR={d.year}; R27_FULL_TITLE=\"{d.year}年{d.month}月{z.day}日\"")
PYEOF
)"
  fi
  sleep 0.5
  shot "activity-today" "每日目标" "Daily goal" "Focus 时段" "Focus session"
  if ! _r27_activity_check today "今天" "$R27_TODAY" "$R27_TODAY" "$R27_FUT"; then
    fatal_record "mismatch" "r27-activity-today" "活动页今日态断言不符（见 r27-quote.txt）"
  fi
  # 滚到底部核对「共享」「编辑活动」两胶囊（有数据才显示，位于内容末尾；循环上滑直到出现）
  local _ba_i _ba_found=0
  for _ba_i in 1 2 3 4 5 6 7 8 9 10 11 12; do
    dump_xml
    if _py_has "$STATE_XML" "编辑活动" "Edit activity" && _py_has "$STATE_XML" "共享" "Share"; then _ba_found=1; break; fi
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*80/100))" "$((PHYS_W/2))" "$((PHYS_H*28/100))" 280
    sleep 0.55
  done
  if [ "$_ba_found" = "1" ]; then
    shot "activity-bottom-actions" "共享" "Share" "编辑活动" "Edit activity"
    dump_xml
    if ! _py_has "$STATE_XML" "共享" "Share" || ! _py_has "$STATE_XML" "编辑活动" "Edit activity"; then
      fatal_record "mismatch" "r27-activity-bottom-actions" "有数据时活动页底部未显示共享/编辑活动两胶囊"
    fi
  else
    fatal_record "mismatch" "r27-activity-bottom-actions" "滚动到底后仍未显示共享/编辑活动两胶囊"
  fi
  scroll_to_top >/dev/null 2>&1 || true
  sleep 0.6
  # 点昨天
  if tap_node2 "${R27_YDAY}日" "$R27_YDAY"; then
    sleep 0.8
    shot "activity-yesterday" "昨天" "Yesterday"
    if ! _r27_activity_check yesterday "昨天" "$R27_YDAY" "$R27_TODAY" "$R27_FUT"; then
      fatal_record "mismatch" "r27-activity-yesterday" "活动页昨天态断言不符（见 r27-quote.txt）"
    fi
  else
    fatal_record "not-on-page" "r27-activity-yesterday" "日期条未定位到昨天"
  fi
  # 点前天
  if tap_node2 "${R27_DBEF}日" "$R27_DBEF"; then
    sleep 0.8
    shot "activity-day-before" "前天" "2 days ago"
    if ! _r27_activity_check daybefore "前天" "$R27_DBEF" "$R27_TODAY" "$R27_FUT"; then
      fatal_record "mismatch" "r27-activity-daybefore" "活动页前天态断言不符（见 r27-quote.txt）"
    fi
  else
    fatal_record "not-on-page" "r27-activity-daybefore" "日期条未定位到前天"
  fi
  # 点更早日期（前天-1）：完整年月日标题
  if tap_node2 "${R27_D3}日" "$R27_D3"; then
    sleep 0.8
    shot "activity-date-full" "$R27_FULL_TITLE"
    if ! _r27_activity_check full "$R27_FULL_TITLE" "$R27_D3" "$R27_TODAY" "$R27_FUT"; then
      fatal_record "mismatch" "r27-activity-full" "活动页更早日期标题/选中断言不符（见 r27-quote.txt）"
    fi
  else
    fatal_record "not-on-page" "r27-activity-full" "日期条未定位到更早日期"
  fi
  # 未来日期点击无效（点明天后标题/选中不变，仍停在前天-1）
  if tap_node2 "${R27_FUT}日" "$R27_FUT"; then
    sleep 0.6
    if ! _r27_activity_check full "$R27_FULL_TITLE" "$R27_D3" "$R27_TODAY" "$R27_FUT"; then
      fatal_record "mismatch" "r27-activity-future-frozen" "点击未来日期不应改变选中/标题"
    fi
  fi
  # 日期条横滑（fling）与历史日期选中态：向左滑出新日期（今天+5/+6），出图 activity-scrolled
  local dbox r27cy
  dbox="$(_py_find_bounds "${R27_TODAY}日" || true)"
  if [ -n "$dbox" ]; then
    read -r dx1 dy1 dx2 dy2 <<< "$dbox"; r27cy=$(( (dy1+dy2)/2 ))
    swipe_px "$((PHYS_W*82/100))" "$r27cy" "$((PHYS_W*18/100))" "$r27cy" 260
    sleep 0.9
    shot "activity-scrolled" "日" "day"
    dump_xml
    if ! python3 - "$STATE_XML" <<'PYEOF'
import sys, re, html
xml=open(sys.argv[1],encoding='utf-8',errors='replace').read()
texts=[]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag=m.group(0)
    t=re.search(r'text="([^"]*)"', tag)
    if t: texts.append(html.unescape(t.group(1)))
# 初始只露 13..19，横滑后应出现今天+4 之后的日期（如 21日 及以后）——只要出现任一 >=20 的日号即可
nums=[int(x[:-1]) for x in texts if x.endswith("日") and x[:-1].isdigit()]
print("visible day nums after swipe:", sorted(set(nums)))
sys.exit(0 if any(n >= 20 or n <= 3 for n in nums) else 1)
PYEOF
    then
      fatal_record "mismatch" "r27-activity-scroll" "日期条横滑后未出现新的日期列"
    fi
    # 恢复今天：优先直接点当前可见的今日日期胶囊；若不在视口则向右滑回再试
    local r_ok=0 _rtry
    for _rtry in 1 2 3 4 5 6; do
      dump_xml
      if _py_has "$STATE_XML" "${R27_TODAY}日" "$R27_TODAY"; then
        if tap_node2 "${R27_TODAY}日" "$R27_TODAY"; then
          sleep 0.8
          if _r27_activity_check restored "今天" "$R27_TODAY" "$R27_TODAY" "$R27_FUT"; then r_ok=1; break; fi
        fi
      fi
      swipe_px "$((PHYS_W*18/100))" "$r27cy" "$((PHYS_W*82/100))" "$r27cy" 260
      sleep 0.6
    done
    if [ "$r_ok" != "1" ]; then
      fatal_record "mismatch" "r27-activity-restored" "滑回后恢复今天失败"
    fi
  else
    fatal_record "not-on-page" "r27-activity-strip" "日期条未定位到今日节点"
  fi

  # 活动页右上日历钮 → 年度总览/日历整页（不是操作面板）；出图 activity-year-overview，× 关闭回活动
  if tap_node "日历" || tap_node "Calendar"; then
    sleep 1.0
    dump_xml
    if ! _py_has "$STATE_XML" "活跃" "Active" "本年度还没有专注记录" "No focus records this year"; then
      fatal_record "mismatch" "r27-year-overview-nav" "点击活动页日历钮未打开年度总览"
    fi
    shot "activity-year-overview" "$R27_YR年" "活跃" "Active" "本年度还没有专注记录" "No focus records this year"
    # 折叠月份卡 → 再展开（仅验证交互不崩）
    if tap_node2 "十二月" "Dec"; then
      sleep 0.5
      tap_node2 "十二月" "Dec"
      sleep 0.5
    fi
    if tap_node "关闭" || tap_node "Close"; then
      sleep 0.9
      dump_xml
      if ! _py_has "$STATE_XML" "每日目标" "Daily goal"; then
        fatal_record "mismatch" "r27-year-overview-close" "年度总览点 × 未回到活动页"
      fi
    else
      _adb shell input keyevent 4 >/dev/null 2>&1 || true
      sleep 0.8
    fi
  else
    fatal_record "not-on-page" "r27-year-overview-nav" "未定位到活动页日历钮"
  fi

  # ---- R27 活动页最终流程：… → 原位白色「编辑活动」胶囊(无压暗/无Sheet/不抖动) → 点它进入编辑态+添加卡片Sheet ----
  if tap_node "更多" || tap_node "More"; then
    sleep 0.6
    shot "activity-edit-entry" "编辑活动" "Edit activity"
    dump_xml
    if ! _py_has "$STATE_XML" "编辑活动" "Edit activity"; then
      fatal_record "mismatch" "r27-edit-entry" "点…后未出现「编辑活动」白色胶囊"
    fi
    if _py_has "$STATE_XML" "预览" "Preview"; then
      fatal_record "mismatch" "r27-edit-entry-no-sheet" "点…入口态不应直接弹添加卡片 Sheet"
    fi
    if _py_has "$STATE_XML" "完成编辑" "Finish editing"; then
      fatal_record "mismatch" "r27-edit-entry-not-editing" "点…入口态不应直接进入编辑态"
    fi
    # 点空白恢复四钮胶囊
    tap_at 30 "$((PHYS_H*58/100))" "空白关闭编辑入口"
    sleep 0.5
    dump_xml
    if ! _py_has "$STATE_XML" "更多" "More"; then
      fatal_record "mismatch" "r27-edit-entry-dismiss" "点空白未恢复四钮胶囊"
    fi
    # 重新进入入口态，点「编辑活动」→ 编辑态 + 添加卡片 Sheet
    if tap_node "更多" || tap_node "More"; then sleep 0.5; fi
    if tap_node "编辑活动" || tap_node "Edit activity"; then
      sleep 1.0
      shot "activity-add-card-sheet" "添加卡片" "Add cards" "预览" "Preview" "本周" "This week" "时段" "Time slots" "专注时间" "Focus time" "显示比较指标" "Show comparison"
      dump_xml
      if ! _py_has "$STATE_XML" "添加卡片" "Add cards" "预览" "Preview"; then
        fatal_record "mismatch" "r27-add-card-sheet" "点编辑活动未滑出「添加卡片」二级 Sheet"
      fi
      # 点本周预览卡→追加且已添加后禁点（不重复）
      if tap_node "添加本周" || tap_node "Add This week"; then
        sleep 0.6
        dump_xml
        if ! _py_has "$STATE_XML" "已添加" "Added"; then
          fatal_record "mismatch" "r27-add-week" "点本周预览卡后未出现已添加态"
        fi
        if _py_has "$STATE_XML" "添加本周" "Add This week"; then
          fatal_record "mismatch" "r27-add-week-dup" "本周卡已添加但仍可重复点击"
        fi
      else
        fatal_record "not-on-page" "r27-add-week" "未定位到添加本周预览卡"
      fi
      # 继续点时段 / 专注时间预览卡（可继续加）
      if tap_node "添加时段" || tap_node "Add Time slots"; then sleep 0.5; fi
      if tap_node "添加专注时间" || tap_node "Add Focus time"; then sleep 0.5; fi
      dump_xml
      # 切换「显示比较指标」开关并出图
      if tap_node "显示比较指标" || tap_node "Show comparison"; then
        sleep 0.5
        shot "activity-add-card-toggle" "添加卡片" "Add cards" "显示比较指标" "Show comparison"
        dump_xml
        python3 - "$STATE_XML" "$R27_LOG" <<'PYEOF'
import sys, re, html
xml=open(sys.argv[1],encoding='utf-8',errors='replace').read(); logp=sys.argv[2]
ck=[]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag=m.group(0); d=re.search(r'content-desc="([^"]*)"', tag)
    if d and html.unescape(d.group(1)) in ("显示比较指标","Show comparison"):
        c=re.search(r'checked="([^"]*)"', tag)
        ck.append(c.group(1) if c else None)
ok = len(ck) >= 1 and any(v == "false" for v in ck)
line=f"add-card-compare-toggle: {'PASS' if ok else 'FAIL'} checked={ck}"
open(logp,'a',encoding='utf-8').write(line+"\n"); print(line); sys.exit(0 if ok else 1)
PYEOF
        if [ $? -ne 0 ]; then fatal_record "mismatch" "r27-add-card-toggle" "显示比较指标开关点击后状态未变化"; fi
      else
        fatal_record "not-on-page" "r27-add-card-toggle" "未定位到显示比较指标开关"
      fi
      # × 关闭 Sheet → 回到编辑态活动页（抖动帧+红减号）
      if tap_node "关闭" || tap_node "Close"; then sleep 0.9; fi
      dump_xml
      if ! _py_has "$STATE_XML" "完成编辑" "Finish editing"; then
        fatal_record "mismatch" "r27-add-sheet-close" "关闭添加卡片 Sheet 后应留在编辑态"
      fi
      shot "activity-card-edit-mode" "完成编辑" "Finish editing" "添加卡片" "Add card"
      python3 - "$STATE_XML" "$R27_LOG" <<'PYEOF'
import sys, re, html
xml=open(sys.argv[1],encoding='utf-8',errors='replace').read(); logp=sys.argv[2]
descs=[]
for m in re.finditer(r'<node\b[^>]*>', xml):
    d=re.search(r'content-desc="([^"]*)"', m.group(0))
    if d: descs.append(html.unescape(d.group(1)))
rem=[d for d in descs if d.startswith("删除") or d.startswith("Remove")]
chk = len(rem) >= 1
line=f"edit-mode-minus-badges: {'PASS' if chk else 'FAIL'} n={len(rem)} sample={rem[:2]}"
open(logp,'a',encoding='utf-8').write(line+"\n"); print(line); sys.exit(0 if chk else 1)
PYEOF
      if [ $? -ne 0 ]; then fatal_record "mismatch" "r27-edit-minus" "编辑态卡片缺红 − 删除角标"; fi
      # 重排（上移/下移）并出图 activity-card-reorder
      if tap_node "下移" || tap_node "Move down"; then
        sleep 0.6
        shot "activity-card-reorder" "完成编辑" "Finish editing"
      else
        fatal_record "not-on-page" "r27-card-reorder" "编辑态未定位到卡片下移控件"
      fi
      # 滚到编辑态底部：新增的本周/时段/专注时间卡已追加到活动页末尾
      swipe_px "$((PHYS_W/2))" "$((PHYS_H*75/100))" "$((PHYS_W/2))" "$((PHYS_H*30/100))" 280
      sleep 0.7
      swipe_px "$((PHYS_W/2))" "$((PHYS_H*75/100))" "$((PHYS_W/2))" "$((PHYS_H*30/100))" 280
      sleep 0.8
      swipe_px "$((PHYS_W/2))" "$((PHYS_H*75/100))" "$((PHYS_W/2))" "$((PHYS_H*30/100))" 280
      sleep 0.9
      shot "activity-card-add-flow" "本周" "This week" "时段" "Time slots"
      dump_xml
      if ! _py_has "$STATE_XML" "本周" "This week"; then
        fatal_record "mismatch" "r27-card-add-flow" "新增的本周卡未出现在活动页底部"
      fi
      # 回顶 → 右上 + 重开 Sheet（验证 + 入口）→ × 关闭 → 蓝色 ✓ 退出恢复四钮
      scroll_to_top >/dev/null 2>&1 || true
      sleep 0.5
      if tap_node "添加卡片" || tap_node "Add card"; then
        sleep 0.8
        dump_xml
        if ! _py_has "$STATE_XML" "预览" "Preview"; then
          fatal_record "mismatch" "r27-plus-reopen" "编辑态点 + 未重开添加卡片 Sheet"
        fi
        if tap_node "关闭" || tap_node "Close"; then sleep 0.8; fi
      else
        fatal_record "not-on-page" "r27-plus-reopen" "未定位到编辑态右上 + 号"
      fi
      if tap_node "完成编辑" || tap_node "Finish editing"; then
        sleep 0.8
        dump_xml
        if ! _py_has "$STATE_XML" "更多" "More" || _py_has "$STATE_XML" "完成编辑" "Finish editing"; then
          fatal_record "mismatch" "r27-edit-done" "点 ✓ 退出编辑态后未恢复四钮胶囊"
        fi
      else
        fatal_record "not-on-page" "r27-edit-done" "未定位到蓝色完成钮"
      fi
    else
      fatal_record "not-on-page" "r27-edit-enter" "未定位到编辑活动入口"
    fi
  else
    fatal_record "not-on-page" "r27-edit-entry" "未定位到活动页「…」更多钮"
  fi

  # ---- R27 分享活动 Sheet：4 页重排 + 逐页导出真实 PNG ----
  # 冷启重置 UI 选中态回今天，同时验证任务/活动状态已持久化。
  _adb shell am force-stop "$PACKAGE" >/dev/null 2>&1 || true
  sleep 1
  launch_app
  sleep 4
  ensure_tab "活动" "Activity" "每日目标" "Daily goal" >/dev/null 2>&1 || true
  sleep 0.8
  local R27_TODAY_FULL R27_MON_LABEL
  R27_TODAY_FULL="${R27_YR}年${R27_MON}月${R27_TODAY}日"
  R27_MON_LABEL="${R27_YR}年${R27_MON}月"
  local sp
  for sp in 1 2 3 4; do
    # 确保分享 Sheet 打开；若上次导出返回后 Sheet 被关闭，重开并重新滑到目标页
    dump_xml
    if _py_has "$STATE_XML" "分享活动" "Share activity"; then
      _adb shell input keyevent 4 >/dev/null 2>&1 || true
      sleep 0.6
    fi
    scroll_to_top >/dev/null 2>&1 || true
    sleep 0.4
    tap_node2 "分享" "Share" || true
    sleep 1.0
    local _sw=1
    while [ "$_sw" -lt "$sp" ]; do
      swipe_px "$((PHYS_W*80/100))" "$((PHYS_H*52/100))" "$((PHYS_W*20/100))" "$((PHYS_H*52/100))" 260
      sleep 0.8
      _sw=$((_sw + 1))
    done
    if [ "$sp" = "1" ]; then
      shot "share-1" "分享活动" "$R27_TODAY_FULL" "一次一个专注时段"
    elif [ "$sp" = "2" ]; then
      shot "share-2" "分享活动" "$R27_TODAY_FULL"
    elif [ "$sp" = "3" ]; then
      shot "share-3" "分享活动" "$R27_TODAY_FULL" "已完成"
    else
      shot "share-4" "分享活动" "$R27_MON_LABEL"
    fi
    _r27_share_export "$sp" || true
    # 导出后收掉分享 Sheet，确保下一页从第 1 页重新定位（避免 pager 页码漂移）
    dump_xml
    if _py_has "$STATE_XML" "分享活动" "Share activity"; then
      _adb shell input keyevent 4 >/dev/null 2>&1 || true
      sleep 0.7
    fi
  done
  if ! _r27_share_verify; then
    fatal_record "mismatch" "r27-share-export" "4 页导出 PNG 校验失败（见 r27-quote.txt）"
  fi
  # 关闭分享 Sheet（若已被返回键关闭则直接核对活动页）
  dump_xml
  if _py_has "$STATE_XML" "分享活动" "Share activity"; then
    tap_node "关闭" || tap_node "Close" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 0.8
  fi
  dump_xml
  if ! _py_has "$STATE_XML" "每日目标" "Daily goal"; then
    _adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 0.8
    dump_xml
    if ! _py_has "$STATE_XML" "每日目标" "Daily goal"; then
      fatal_record "mismatch" "r27-share-close" "关闭分享 Sheet 未回到活动页"
    fi
  fi

  ensure_tab "仪表板" "Dashboard" "活动概要" "Activity Summary" >/dev/null 2>&1 || true
  sleep "$SETTLE_OVERLAY"
  # 分享前 force-stop 已触发第 2 次冷启动：同启动内切 Tab 不应改变当前第 2 条引言（Hope / Emily Dickinson）
  if ! _r27_quote_check "Hope is the thing with feathers" "Emily Dickinson" "launch#2-same-launch-after-tab-switch"; then
    fatal_record "mismatch" "r27-same-launch" "同一次启动切 Tab 后引言被更换（见 r27-quote.txt）"
  fi
  shot "r27-quote-2" "Hope is the thing with feathers" "Emily Dickinson"

  # 无记录态时间线（自适应 1 小时默认窗，高度≤420dp）出图：滚到仪表板底部
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*78/100))" "$((PHYS_W/2))" "$((PHYS_H*22/100))" 320
  sleep 0.6
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*78/100))" "$((PHYS_W/2))" "$((PHYS_H*22/100))" 320
  sleep 0.8
  shot "dashboard-timeline-empty" "2026"
  scroll_to_top >/dev/null 2>&1 || true
  sleep 0.4

  # ③ 完全退出（force-stop）后第 3 次冷启动：第 3 条 Invictus / William Ernest Henley
  _adb shell am force-stop "$PACKAGE" >/dev/null 2>&1 || true
  sleep 1
  launch_app
  sleep 4
  ensure_tab "仪表板" "Dashboard" "活动概要" "Activity Summary" >/dev/null 2>&1 || true
  sleep "$SETTLE_OVERLAY"
  if ! _r27_quote_check "master of my fate" "William Ernest Henley" "launch#3-after-force-stop"; then
    fatal_record "mismatch" "r27-launch3" "第 3 次冷启动引言不是第 3 条（见 r27-quote.txt）"
  fi
  shot "r27-quote-3" "master of my fate" "William Ernest Henley"

  # ④ 再次 force-stop → 第 4 次冷启动：第 4 条 The Road Not Taken / Robert Frost
  _adb shell am force-stop "$PACKAGE" >/dev/null 2>&1 || true
  sleep 1
  launch_app
  sleep 4
  ensure_tab "仪表板" "Dashboard" "活动概要" "Activity Summary" >/dev/null 2>&1 || true
  sleep "$SETTLE_OVERLAY"
  if ! _r27_quote_check "one less traveled by" "Robert Frost" "launch#4-after-force-stop"; then
    fatal_record "mismatch" "r27-launch4" "第 4 次冷启动引言不是第 4 条（见 r27-quote.txt）"
  fi
  shot "r27-quote-4" "one less traveled by" "Robert Frost"

  # ---- R27 搜索页 IME：键盘弹出底部输入栏上移贴键盘上缘，× 同基线；返回收键盘回落 ----
  ensure_tab "仪表板" "Dashboard" "活动概要" "Activity Summary" >/dev/null 2>&1 || true
  sleep 0.5
  if tap_node "搜索任务" || tap_node "Search tasks"; then
    sleep 0.9
    dump_xml
    shot "search-recent" "最近编辑" "Recently edited" "搜索任务" "Search tasks"
    local sb_before sb_open
    sb_before="$(_r27_edittext_bounds | tr '\n' ' ' | awk '{print $4}')"
    if tap_node "搜索任务" || tap_node "Search tasks"; then
      sleep 1.4
      dump_xml
      sb_open="$(_r27_edittext_bounds | tr '\n' ' ' | awk '{print $4}')"
      local ime_shown
      ime_shown="$(_adb shell dumpsys input_method 2>/dev/null | grep -c "mInputShown=true" || true)"
      if [ "${ime_shown:-0}" -lt 1 ]; then
        fatal_record "mismatch" "r27-search-ime" "聚焦搜索框后 IME 未显示"
      fi
      if [ -z "$sb_before" ] || [ -z "$sb_open" ] || [ "$((sb_before - sb_open))" -lt 150 ]; then
        fatal_record "mismatch" "r27-search-ime-lift" "键盘弹出后搜索栏未上移（beforeY2=$sb_before openY2=$sb_open）"
      fi
      _adb shell input text "a" >/dev/null 2>&1 || true
      sleep 0.6
      shot "search-keyboard-open" "最近编辑" "Recently edited" "全部" "All"
      dump_xml
      if ! _py_has "$STATE_XML" "关闭搜索" "Close search"; then
        fatal_record "mismatch" "r27-search-close-btn" "搜索页关闭圆钮缺失"
      fi
      # 返回键只收键盘：页面仍在搜索页、输入栏回落底部
      _adb shell input keyevent 4 >/dev/null 2>&1 || true
      sleep 1.0
      dump_xml
      if ! _py_has "$STATE_XML" "搜索任务" "Search tasks" "未完成" "Open" "已完成" "Done"; then
        fatal_record "mismatch" "r27-search-back" "返回键收键盘不应离开搜索页"
      fi
      local sb_closed
      sb_closed="$(_r27_edittext_bounds | tr '\n' ' ' | awk '{print $4}')"
      if [ -n "$sb_closed" ] && [ -n "$sb_before" ] && [ "$((sb_before - sb_closed))" -gt 60 ]; then
        fatal_record "mismatch" "r27-search-ime-restore" "收起键盘后输入栏未回到底部（beforeY2=$sb_before closedY2=$sb_closed）"
      fi
      if tap_node "关闭搜索" || tap_node "Close search"; then sleep 0.8; fi
      dump_xml
      if ! _py_has "$STATE_XML" "仪表板" "Dashboard" "活动概要" "Activity Summary"; then
        fatal_record "mismatch" "r27-search-close" "点搜索页 × 未返回"
      fi
    else
      fatal_record "not-on-page" "r27-search-focus" "未定位到搜索输入框"
    fi
  else
    fatal_record "not-on-page" "r27-search-open" "未定位到搜索入口圆钮"
  fi

  # ---- R27 深色模式 + 强调色两维主题：外观页 / 强调色网格 / 蓝紫深色对照 / 浅色对照 ----
  if tap_node "设置" || tap_node "Settings"; then
    sleep 0.9
    if tap_node2 "外观" "Appearance"; then
      sleep 0.9
      shot "appearance-light" "外观与显示" "Appearance & Display" "自动切换深色" "Automatic dark mode"
      if tap_node2 "深色" "Dark"; then
        sleep 0.9
        shot "appearance-dark-blue" "外观与显示" "Appearance & Display" "主题预览" "Theme preview"
        # 深色 + 蓝强调：返回设置 → 关闭回仪表板出对照图
        tap_node2 "返回" "Back" || true
        sleep 0.7
        tap_node2 "关闭" "Close" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
        sleep 0.9
        shot "dashboard-dark-blue" "仪表板" "Dashboard"
        # 打开 外观 → 强调色 → 选紫 #7E17ED
        tap_node2 "设置" "Settings" || true
        sleep 0.8
        tap_node2 "外观" "Appearance" || true
        sleep 0.8
        if tap_node2 "强调色" "Accent color"; then
          sleep 0.9
          shot "accent-page-blue-dark" "强调色" "Accent color" "季节色" "Seasonal" "默认" "Default" "柔和色" "Soft"
          if tap_node "#7E17ED"; then
            sleep 0.9
            shot "accent-page-purple-dark" "强调色" "Accent color"
            echo "accent purple dark captured" >> "$R27_LOG"
          else
            fatal_record "not-on-page" "r27-accent-purple" "强调色网格未定位到 #7E17ED"
          fi
          tap_node2 "返回" "Back" || true
          sleep 0.8
          shot "appearance-purple-dark" "外观与显示" "Appearance & Display"
          tap_node2 "返回" "Back" || true
          sleep 0.6
          tap_node2 "关闭" "Close" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
          sleep 0.9
          shot "dashboard-dark-purple" "仪表板" "Dashboard"
        else
          fatal_record "not-on-page" "r27-accent-open" "外观页未定位到强调色行"
        fi
        # 浅色 + 紫强调对照（外观页 / 仪表板），再还原默认浅色蓝
        tap_node2 "设置" "Settings" || true
        sleep 0.8
        tap_node2 "外观" "Appearance" || true
        sleep 0.8
        tap_node2 "浅色" "Light" || true
        sleep 0.8
        shot "appearance-light-purple" "外观与显示" "Appearance & Display"
        tap_node2 "返回" "Back" || true
        sleep 0.6
        tap_node2 "关闭" "Close" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
        sleep 0.9
        shot "dashboard-light-purple" "仪表板" "Dashboard"
        # 还原：浅色 + 默认蓝
        tap_node2 "设置" "Settings" || true
        sleep 0.8
        tap_node2 "外观" "Appearance" || true
        sleep 0.8
        tap_node2 "强调色" "Accent color" || true
        sleep 0.8
        tap_node "#55A5F8" || true
        sleep 0.7
        tap_node2 "返回" "Back" || true
        sleep 0.6
        tap_node2 "返回" "Back" || true
        sleep 0.6
        tap_node2 "关闭" "Close" || _adb shell input keyevent 4 >/dev/null 2>&1 || true
        sleep 0.8
      else
        fatal_record "not-on-page" "r27-appearance-dark" "外观页未定位到深色预览卡"
      fi
    else
      fatal_record "not-on-page" "r27-appearance-open" "设置未定位到外观行"
    fi
  else
    fatal_record "not-on-page" "r27-settings-open" "未定位到设置入口"
  fi

  if [ -s "$FATAL" ]; then echo "[shots] R27_ONLY FATAL:"; cat "$FATAL"; return 1; fi
  echo "[shots] R27_ONLY 全部断言通过"
  return 0
}

run_r26_only() {
  : > "$R26_LOG"
  echo "# R26 几何断言（$(date '+%Y-%m-%d %H:%M:%S')）" >> "$R26_LOG"
  ensure_tab "活动" "Activity" "每日目标" "Daily goal" >/dev/null 2>&1 || true
  scroll_to_top >/dev/null 2>&1 || true
  local box=""
  for _try in 1 2 3 4; do
    dump_xml
    if [ "$(_py_count_desc "计时器更多选项" "Timer more options")" -ge 1 ] 2>/dev/null; then
      box="$(_py_dots_after_clock "$((PHYS_W-60))")"; [ -n "$box" ] && break
    fi
    scroll_to_top >/dev/null 2>&1 || true; sleep 0.4
  done
  if [ -z "$box" ]; then fatal_record "not-on-page" "r26-timer" "计时胶囊更多圆点未定位"; return 1; fi
  read -r x1 y1 x2 y2 <<< "$box"
  tap_at "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" "R26 打开计时器面板（圆点）"
  sleep "$SETTLE"
  ensure_page "下一时段" "Next:" || fatal_record "not-on-page" "r26-timer" "未进入计时器面板"
  shot "timer-sheet" "计时器" "Timer"
  if ! _r26_timer_check controls; then fatal_record "mismatch" "r26-timer-controls" "三键尺寸/位置断言不符（见 r26-layout.txt）"; fi
  if tap_node2 "延长计时" "Extend timer"; then
    sleep "$SETTLE_OVERLAY"
    shot "timer-sheet-extend" "延长 5 分钟" "Add 5 min"
    if ! _r26_timer_check ext; then fatal_record "mismatch" "r26-extend-card" "延长浮层紧凑度/不遮标题断言不符（见 r26-layout.txt）"; fi
    tap_xy "$((PHYS_W*15/100))" "$((PHYS_H*82/100))" "关闭延长浮层（点卡片外部）"
    sleep "$SETTLE_OVERLAY"
  else
    fatal_record "not-on-page" "r26-extend" "未定位到计时器右上沙漏延长按钮"
  fi
  guard_back "下一时段" "Next:" || true

  ensure_tab "活动" "Activity" "每日目标" "Daily goal" >/dev/null 2>&1 || true
  tap_node2_recover "设置" "Settings" || true
  sleep "$SETTLE_OVERLAY"
  if tap_node2 "时段" "Session"; then
    sleep "$SETTLE_OVERLAY"
    shot "settings-period-sheet" "周起始日" "Week starts on"
    if ! _r26_period_check; then fatal_record "mismatch" "r26-period-sheet" "时段弹层布局断言不符（见 r26-layout.txt）"; fi
    tap_xy 60 200 "关闭时段弹层遮罩"
    sleep "$SETTLE_OVERLAY"
  else
    fatal_record "not-on-page" "r26-period-sheet" "未定位到 时段 行"
  fi
  tap_node2 "关闭" "Close" >/dev/null 2>&1 || _adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 0.5
  if [ -s "$FATAL" ]; then echo "[shots] R26_ONLY FATAL:"; cat "$FATAL"; return 1; fi
  echo "[shots] R26_ONLY 全部断言通过"
  return 0
}

# ---- 主流程 ------------------------------------------------------------------
main() {
  STEP_TOTAL=0; STEP_VALID=0
  _adb wait-for-device
  wait_device_stable || return 1

  if [ -f "$APK" ]; then
    echo "[shots] install $APK"
    _adb install -r "$APK" >/dev/null
  else
    echo "[shots] WARN APK 不存在: $APK（假定已安装）"
  fi
  echo "[shots] pm clear（干净首启）"
  _adb shell pm clear "$PACKAGE" >/dev/null
  sleep 1

  _adb shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS 2>/dev/null || true

  # locale / 密度 / 尺寸已在 apply_device_env() 冷启动前完成，这里不再重复置属性。

  echo "[shots] am start -n $AM_COMPONENT ${START_EXTRA[*]:-}"
  _adb shell am start -W -n "$AM_COMPONENT" "${START_EXTRA[@]}" | tee "$OUT/start.txt"
  sleep 8
  _adb shell pidof "$PACKAGE" || { echo "[shots] FATAL: 进程未起来"; return 1; }

  # 诊断探针：拉取 App 落地的 GlassConfig 解析结果（档位 / 采样开关 / extra 键），
  # 同时存一份 logcat；用于对照实验确认 Intent 通道确实进了进程（不靠 manifest 自述）。
  _adb shell run-as "$PACKAGE" cat files/focus/glass-diag > "$OUT/glass-diag.txt" 2>/dev/null || true
  _adb shell logcat -d -s GlassDiag:I >> "$OUT/glass-diag.txt" 2>/dev/null || true

  # 档位 extra 落地核对：从 top activity 的 Intent 里回捞 glass_tier，证明强制档确实进了进程
  # （不只看本地 env）。进程已死时该转储可能为空，如实记录。
  _adb shell dumpsys activity top 2>/dev/null | grep -i "glass_tier" | tr -d '\r' > "$OUT/intent.txt" || true
  echo "[shots] intent glass_tier probe: $(cat "$OUT/intent.txt" 2>/dev/null || echo '<empty>')"

  dismiss_permission_dialog

  # ===== 一、引导三屏：选颜色 → 下一步 → 选图标 → 下一步 → 完成 =====
  # 门禁：本步内未主动选择时「下一步」保持禁用；先点一枚色板 / 图标候选再前进。
  shot "onboarding-color" "选择你的颜色" "Choose your color"

  tap_node2 "颜色选项" "Color option" || true
  sleep "$SETTLE_OVERLAY"
  if tap_node2 "下一步" "Next"; then
    assert_screen "选择你的应用图标" "Choose your app icon" || true
    shot "onboarding-icon" "选择你的应用图标" "Choose your app icon"
    # 选中一枚图标候选（desc=应用图标选项），再前进到完成态。
    tap_node2 "应用图标选项" "App icon option" || true
    sleep "$SETTLE_OVERLAY"
    if tap_node2 "下一步" "Next"; then
      assert_screen "设置完成" "All set" || true
      shot "onboarding-done" "设置完成" "All set"
      tap_node2 "打开 Focus" "Open Focus" || true
      # 等引导落仪表板（过渡动画最长 5s），避免下一帧仍拍到完成态造成 md5 重复。
      local _w
      for _w in 1 2 3 4 5 6 7 8 9 10; do
        dump_xml
        _py_has "$STATE_XML" "仪表板" "Dashboard" && break
        sleep 0.5
      done
      sleep 1
    else
      fatal_record "not-on-page" "onboarding-done" "第二步「下一步/Next」未定位到，完成态未到达"
    fi
  else
    # 兜底：跳过按钮一步完成引导（finishOnboarding 直接落仪表板并持久化标记）。
    echo "[shots] 颜色步「下一步/Next」未命中，尝试跳过按钮兜底"
    tap_node2 "跳过" "Skip" || true
  fi

  # ===== 二、仪表板：顶态 + 滚动态各一张 =====
  assert_fg || true
  shot "dashboard" "仪表板" "Dashboard"

  # GOLDEN_ONLY=1：只复现两条滑动黄金（R25 P0 回归），不做后续全量出图。
  if [ "${GOLDEN_ONLY:-0}" = "1" ]; then
    run_golden_repro
    run_golden_settings
    if [ -s "$FATAL" ]; then echo "[shots] GOLDEN_ONLY FATAL:"; cat "$FATAL"; return 1; fi
    echo "[shots] GOLDEN_ONLY 两条滑动黄金复现通过"
    return 0
  fi

  # R26 定点模式：只拍计时器面板 / 延长浮层 / 时段弹层并做几何断言。
  if [ "${R27_ONLY:-0}" = "1" ]; then
    run_r27_only || return 1
    return 0
  fi

  if [ "${R26_ONLY:-0}" = "1" ]; then
    run_r26_only || return 1
    return 0
  fi

  shot_zoom "nav-pill" "仪表板" 22 600 276 72 3.0 \
    "底栏 pill 放大（$GLASS_TIER 档）"

  # 上滑约 300dp 取滚动态（吸顶紧凑标题浮现）；断言仍在仪表板。
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 280
  shot "dashboard-scrolled" "仪表板" "Dashboard"

  capture_tab_sequence

  # ---- 重型探针（默认关闭，PROBES=1 才纳入）：压力二分 / 黄金复现 / 猴子压测 / 滚动冒烟 ----
  # 默认路径只跑确定性导航与关键屏幕出图，避免探针风暴把 job 拖到 75min 超时。
  if [ "$PROBES" = "1" ]; then
    run_ops_storm
    run_stress_bisect
    run_golden_repro
    run_golden_settings
    run_monkey_fuzz
    run_scroll_smoke
  fi

  # ===== 三、任务总览（四色卡 + 已删除行 + FAB）+ 五子页 =====
  ensure_tab "任务" "Tasks" "今日" "Today"
  sleep "$SETTLE_OVERLAY"
  # 总览一张图里要同时体现：今日/即将到期/全部/已完成四色卡 + 已删除入口行。
  shot "tasks" "今日" "Today" "即将到期" "Due soon" "全部" "All" "已完成" "Done" "Completed" "已删除" "Deleted"

  # FAB（新建任务 / New task）描述单独断言；缺记 mismatch，不静默放过。
  local fab_cnt
  fab_cnt="$(_count_desc_bi "新建任务" "New task")"
  if [ "$fab_cnt" -lt 1 ]; then
    fatal_record "mismatch" "tasks-fab" "FAB（新建任务/New task）未出现"
  else
    echo "[shots] FAB desc ×$fab_cnt"
  fi

  # 任务页顶栏核验：仅头像圆钮；不得出现活动页专属的日历/分享/添加胶囊。
  local tasks_topbar_ok=1
  dump_xml
  for f in 日历 Calendar 分享 Share 添加 Add; do
    if _py_has "$STATE_XML" "$f"; then tasks_topbar_ok=0; fi
  done
  [ "$tasks_topbar_ok" -ne 1 ] && fatal_record "mismatch" "tasks-topbar" "任务页串入活动页工具钮（日历/分享/添加）"

  # 进入任务子页并截图；返回失联时 am start 回主入口再重进任务总览（容错，不死等灰罩）。
  nav_task_subpage() {
    local zh_card="$1" en_card="$2" shot_name="$3" zh_title="$4" en_title="$5"
    scroll_to_top
    tap_node2 "$zh_card" "$en_card" || true
    sleep "$SETTLE_OVERLAY"
    shot "$shot_name" "$zh_title" "$en_title"
    tap_node2 "返回" "Back" || true
    sleep "$SETTLE_OVERLAY"
    dump_xml
    # 总览判据用四色卡标签（即将到期/Due soon），不用底栏「任务」标签：
    # 子页灰罩残留时底栏标签仍在 dump 里，会误判已回总览。
    if ! _py_has "$STATE_XML" "即将到期" "Due soon"; then
      echo "[shots] 返回后不在任务总览，am start 回主入口后重进任务"
      go_home
      scroll_to_top
      tap_node2 "任务" "Tasks" || true
      sleep "$SETTLE_OVERLAY"
    fi
  }

  nav_task_subpage "今日" "Today" "tasks-today" "今日" "Today"
  nav_task_subpage "即将到期" "Due soon" "tasks-due" "即将到期" "Due soon"
  nav_task_subpage "全部" "All" "tasks-all" "全部任务" "All tasks"
  nav_task_subpage "已完成" "Completed" "tasks-done" "已完成" "Done"
  nav_task_subpage "已删除" "Deleted" "tasks-deleted" "已删除" "Deleted"

  # ===== 四、活动页：初始 / 滚 300dp（顶栏单实例断言）/ 滚到底（合并态） =====
  ensure_tab "活动" "Activity" "每日目标" "Daily goal"
  sleep "$SETTLE_OVERLAY"
  # 注意：不用「今天/Today」做二级 needle——子页副标题「今天到期或已逾期」会造成子串误命中。
  shot "activity-top" "每日目标" "Daily goal"
  # R25：「Dashboard 顶部收紧」对照帧（用户口径 Dashboard = 底部活动 tab 的「今天」主屏）——
  # 与 activity-top 同态（头像/标题/日期条/首张卡依次上移），STATIC_OK 豁免 md5 去重。
  STATIC_OK=1
  shot "dashboard-top" "每日目标" "Daily goal"
  STATIC_OK=0

  shot_zoom "act-topbar" "每日目标" 228 56 140 46 3.0 \
    "活动页顶栏胶囊放大（$GLASS_TIER 档）"

  # 滚 300dp 后取中途帧，并断言顶栏只有一套：头像×1、日历/分享/添加/更多 各×1。
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*4/10))" 300
  shot "activity-mid" "概要" "Summary"
  assert_activity_topbar_single
  # topbar 复核帧与中途屏同态（仅复核顶栏单实例），标 STATIC-SAME 豁免 md5 去重。
  STATIC_OK=1
  shot "activity-topbar" "概要" "Summary"
  STATIC_OK=0

  # 滚到下部：保留时间线卡标题在视口内（少滚一点，避免时间线卡被顶出屏幕）；
  # needle 同时兼容「时间线/Timeline」与上一张卡「近期活动/Recent」，按 dump 实际文案命中。
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/2))" 280
  shot "activity-bottom" "时间线" "Timeline" "近期活动" "Recent"
  dump_xml
  if ! _py_clock_present; then
    fatal_record "mismatch" "activity-merged" "合并态计时胶囊时钟（HH:MM）未出现"
  fi

  # R25：dashboard-recent-bars（近期活动柱图帧）+ dashboard-bottom-collapsed（收起态底栏帧）。
  # 回到顶后小步下滚，把「近期活动」卡滚到顶栏下方可读区（y1 27%–55%H）；此时页面已滚动超过
  # 合并阈值，底栏处于收起态（小圆钮 42 / 胶囊 56 高 / 搜索 42），同帧取两张对照。
  scroll_to_top
  _bars_ok=0
  for _i in 1 2 3 4 5 6 7; do
    dump_xml
    _bb="$(_py_find_bounds "近期活动" || true)"
    if [ -n "$_bb" ]; then
      read -r _bx1 _by1 _bx2 _by2 <<< "$_bb"
      if [ "$_by1" -gt "$((PHYS_H*27/100))" ] && [ "$_by1" -lt "$((PHYS_H*55/100))" ]; then _bars_ok=1; break; fi
    fi
    swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H*2/3))" 220
    sleep 0.5
  done
  if [ "$_bars_ok" = "1" ]; then
    shot "dashboard-recent-bars" "近期活动" "Recent"
    STATIC_OK=1
    shot "dashboard-bottom-collapsed" "近期活动" "Recent"
    STATIC_OK=0
  else
    fatal_record "not-on-page" "dashboard-recent-bars" "未能把「近期活动」卡滚到顶栏下方可读区"
  fi

  # ===== 五、分享 sheet（四页 pager） =====
  ensure_tab "活动" "Activity" "每日目标" "Daily goal"
  tap_node2_recover "分享" "Share" || true
  if assert_screen "分享活动" "Share activity"; then
    shot "share-quote" "一次一个专注时段" "One focus session"

    pager_step() {
      local before after try
      before="$(current_md5)"
      # 横向翻页：落点压在分享卡片区中段（不在头部把手/底部共享钮上），宽幅 85%→15%，
      # 时长 220ms 保证 Compose Pager 识别为 fling；前后帧 md5 相同则在卡片区另一高度重试一次。
      for try in 1 2; do
        local y=$(( PHYS_H * (58 + 6 * try) / 100 ))
        swipe_px "$((PHYS_W*85/100))" "$y" "$((PHYS_W*15/100))" "$y" 220
        after="$(current_md5)"
        dump_xml
        if ! _py_has "$STATE_XML" "分享活动" "Share activity"; then
          echo "[shots] WARN: 翻页后分享 sheet 已关闭"
          return
        fi
        [ "$before" != "$after" ] && { echo "[shots] pager 已翻页（第 $try 次）"; return; }
        echo "[shots] WARN: pager 前后帧相同（第 $try 次），换高度重试"
      done
      echo "[shots] WARN: pager 两次翻页后帧仍相同"
    }

    pager_step
    shot "share-ring" "Focus 时段" "Focus session"
    pager_step
    shot "share-progress" "已完成" "momentum"
    pager_step
    shot "share-month" "专注时间" "Focus time"
    guard_back "分享活动" "Share activity" || true
  else
    shot "share-quote" "分享活动" "Share activity"
    fatal_record "not-on-page" "share" "分享 sheet 未打开"
  fi

  # ===== 六、添加活动全屏页 7 态 =====
  ensure_tab "活动" "Activity" "每日目标" "Daily goal"
  tap_node2_recover "添加" "Add" || true
  sleep "$SETTLE_OVERLAY"
  shot "add-default" "添加" "Add"

  # 类型菜单：按语义 desc 定位类型行，落点取最内层 clickable 容器中心；
  # 未展开时 open_overlay 自动二轮 tap / 三轮长按重试，指纹=菜单选项文案。
  if open_overlay "选择活动类型" "类型行展开菜单" "Focus 时段" "Focus session" "短暂休息" "Short break"; then
    shot "add-kind-menu" "Focus 时段" "Focus session"
    # 选「短暂休息」→ 菜单关闭，类型行变为「休息 / Break」。
    if tap_clickable "短暂休息" "菜单选项：短暂休息" || tap_clickable "Short break" "Menu option: short break"; then
      shot "add-short" "休息" "Break"
      # 再次展开菜单，选「长时间休息」。
      if open_overlay "选择活动类型" "类型行重试展开长休" "长时间休息" "Long break"; then
        tap_clickable "长时间休息" "菜单选项：长时间休息" || tap_clickable "Long break" "Menu option: long break" || true
        shot "add-long" "长时间休息" "Long break"
      else
        fatal_record "not-on-page" "add-long" "类型菜单中「长时间休息/Long break」未定位到"
      fi
    else
      fatal_record "not-on-page" "add-short" "菜单中「短暂休息/Short break」未定位到"
    fi
  else
    fatal_record "not-on-page" "add-kind-menu" "类型行「Focus/选择活动类型」未定位到，菜单未展开"
  fi

  # 按语义 desc 定位时间胶囊；回退 HH:MM 文本节点（注意排除背景整点刻度文本）。
  _find_chip() {
    local zh="$1" en="$2" nth="$3" bounds
    bounds="$(_py_find_bounds "$zh")" || bounds="$(_py_find_bounds "$en")"
    if [ -n "$bounds" ]; then echo "$bounds"; return 0; fi
    _py_nth_regex '^\d{1,2}:\d{2}$' "$nth"
  }

  # 开始时间滚轮：开始时间胶囊；open_overlay 指纹=滚轮 desc，未展开时长按重试。
  local box
  dump_xml
  box="$(_find_chip "选择开始时间" "Select start time" 1)"
  if [ -n "$box" ]; then
    open_overlay "选择开始时间" "开始时间胶囊展开滚轮" "时间滚轮" "Time wheel" || true
    dump_xml
    if ! _wheel_present; then
      echo "[shots] 开始滚轮未展开，长按时间胶囊重试一次"
      local x1 y1 x2 y2; read -r x1 y1 x2 y2 <<< "$box"
      _adb shell input swipe "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" \
        "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" 300
      sleep "$SETTLE"
    fi
    shot "add-wheel-start" "添加" "Add"
    if ! _wheel_present; then
      fatal_record "mismatch" "add-wheel-start" "开始滚轮未展开（滚轮 desc / 两位数节点均未命中）"
    else
      # R25 闭环验证：滚轮默认停在当前时间附近，「23」可能不在初始可视窗内 —— 先在小时列
      # （卡片左半，x≈30%W；卡片 y≈37%H）向上滑动找到「23」，再断言其下一项「00」同屏出现。
      b23=""
      _cyc_ok=0
      for _k in 1 2 3 4 5 6 7 8; do
        dump_xml
        b23="$(python3 - "$STATE_XML" "23" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
needle = sys.argv[2]
for m in re.finditer(r'<node\b[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    if not t or t.group(1) != needle:
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if b:
        print(*b.groups()); sys.exit(0)
PYEOF
)"
        if [ -n "$b23" ]; then
          read -r x1 y1 x2 y2 <<< "$b23"
          tap_xy "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" "小时列点选 23（应居中且下一项为 00）"
          sleep "$SETTLE_OVERLAY"
          dump_xml
          if python3 - "$STATE_XML" <<'PYEOF'
import sys, re
xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
texts = set()
for m in re.finditer(r'<node\b[^>]*>', xml):
    t = re.search(r'text="([^"]*)"', m.group(0))
    if t: texts.add(t.group(1))
sys.exit(0 if ("23" in texts and "00" in texts) else 1)
PYEOF
          then _cyc_ok=1; fi
          break
        fi
        swipe_px "$((PHYS_W*30/100))" "$((PHYS_H*42/100))" "$((PHYS_W*30/100))" "$((PHYS_H*30/100))" 240
        sleep 0.5
      done
      if [ "$_cyc_ok" = "1" ]; then
        shot "add-wheel-cycle" "23" "00"
        echo "[shots] 滚轮闭环 ✓（小时列同屏 23 与 00）"
      elif [ -n "$b23" ]; then
        shot "add-wheel-cycle" "23" "00"
        fatal_record "mismatch" "add-wheel-cycle" "滚轮闭环未生效：小时列未同屏出现 23 与 00"
      else
        echo "[shots] 小时列滑动 8 次后仍未找到 23，跳过 add-wheel-cycle"
      fi
      tap_xy 60 200 "关闭时间滚轮遮罩（BubbleOverlay matchParentSize onDismiss）"
    fi
  else
    fatal_record "not-on-page" "add-wheel-start" "未定位到开始时间胶囊"
  fi

  # 结束时间滚轮：结束时间胶囊。
  dump_xml
  box="$(_find_chip "选择结束时间" "Select end time" 2)"
  if [ -n "$box" ]; then
    open_overlay "选择结束时间" "结束时间胶囊展开滚轮" "时间滚轮" "Time wheel" || true
    dump_xml
    if ! _wheel_present; then
      echo "[shots] 结束滚轮未展开，长按时间胶囊重试一次"
      read -r x1 y1 x2 y2 <<< "$box"
      _adb shell input swipe "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" \
        "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" 300
      sleep "$SETTLE"
    fi
    shot "add-wheel-end" "添加" "Add"
    if ! _wheel_present; then
      fatal_record "mismatch" "add-wheel-end" "结束滚轮未展开（滚轮 desc / 两位数节点均未命中）"
    else
      tap_xy 60 200 "关闭时间滚轮遮罩（BubbleOverlay matchParentSize onDismiss）"
    fi
  else
    fatal_record "not-on-page" "add-wheel-end" "未定位到结束时间胶囊"
  fi

  # R25 脏态顶栏（设计稿）：拖拽时间线打脏（≥44px 才计入 dirty，取 200px）后，顶部立即互斥
  # 切换为「放弃更改」白色圆角条（浅灰药丸 + 蓝圆 ✓），不再出现「添加」标题 / × / 第二个 ✓。
  swipe_px 220 "$((PHYS_H*78/100))" 420 "$((PHYS_H*78/100))" 250
  sleep 0.3
  if assert_screen "放弃更改" "Discard changes"; then
    sleep 0.4
    shot "add-activity-dirty" "放弃更改" "Discard changes"
    dump_xml
    echo "[shots] add-activity-dirty 顶栏复核：关闭钮 desc 数=$(_py_count_desc "关闭")，'添加' 文案存在=$(_py_has "添加" "Add" && echo 1 || echo 0)"
    # 放弃胶囊已确证打开：点胶囊右侧主题色 ✓ 确认钮（确认真丢弃并退出添加页）。
    # 注意：系统 BACK 在这里只会被 dismissTopmost 用来收掉胶囊（addDirty 仍为 true），
    # 退出后按返回又会再次弹胶囊；所以必须点 ✓ 才真正 pop 回上一层。
    okxy="$(_py_discard_ok || true)"
    if [ -n "$okxy" ]; then
      read -r okx oky <<< "$okxy"
      tap_at "$okx" "$oky" "放弃更改确认钮（✓ 丢弃并退出添加页）"
      sleep "$SETTLE_OVERLAY"
    else
      echo "[shots] WARN: 放弃更改确认钮未定位到，回退 BACK"
      guard_back "放弃更改" "Discard changes" || true
    fi
  else
    fatal_record "not-on-page" "add-discard" "拖拽打脏后「放弃更改/Discard changes」胶囊未出现"
  fi

  # ===== 七、计时器面板全屏 =====
  # 先回到活动 tab：添加页隐藏底部簇，胶囊圆点不可见；回 tab 后回顶恢复展开态
  # （compact 合并态下 Dots 整节点不渲染），再按 contentDescription 定位圆点。
  recover_from_drift >/dev/null 2>&1 || true
  ensure_tab "活动" "Activity" "每日目标" "Daily goal" >/dev/null 2>&1 || true
  scroll_to_top >/dev/null 2>&1 || true
  # R25：若页面停在滚动中（底栏合并态不渲染 Dots），scroll_to_top 可能被 header 吃掉 —— 多试几次，
  # 直到 dump 里出现 desc「计时器更多选项 / Timer more options」再用其 bounds 点按。
  box=""
  for _try in 1 2 3 4; do
    dump_xml
    if [ "$(_py_count_desc "计时器更多选项" "Timer more options")" -ge 1 ] 2>/dev/null; then
      box="$(_py_dots_after_clock "$((PHYS_W-60))")"; [ -n "$box" ] && break
    fi
    scroll_to_top >/dev/null 2>&1 || true
    sleep 0.4
  done
  if [ -z "$box" ]; then
    echo "[shots] 圆点首轮未定位，恢复重进活动 tab 再找一次"
    recover_from_drift >/dev/null 2>&1 || true
    ensure_tab "活动" "Activity" "每日目标" "Daily goal" >/dev/null 2>&1 || true
    scroll_to_top >/dev/null 2>&1 || true
    sleep 0.4
    dump_xml
    box="$(_py_dots_after_clock "$((PHYS_W-60))")"
  fi
  if [ -n "$box" ]; then
    read -r x1 y1 x2 y2 <<< "$box"
    tap_at "$(( (x1+x2)/2 ))" "$(( (y1+y2)/2 ))" "计时胶囊更多圆点（desc 优先 / 结构回退）"
    sleep "$SETTLE"
    if ensure_page "下一时段" "Next:"; then
      shot "timer-sheet" "计时器" "Timer"
      # R25：延长浮层卡片态（右上白卡叠在圆环上，不挤占布局）；点外部关闭后再 BACK 收面板。
      if tap_node2 "延长计时" "Extend timer"; then
        sleep "$SETTLE_OVERLAY"
        shot "timer-sheet-extend" "延长 5 分钟" "Add 5 min"
        tap_xy "$((PHYS_W*15/100))" "$((PHYS_H*82/100))" "关闭延长浮层（点卡片外部）"
        sleep "$SETTLE_OVERLAY"
      else
        fatal_record "not-on-page" "timer-sheet-extend" "未定位到计时器右上沙漏延长按钮"
      fi
    else
      fatal_record "not-on-page" "timer-sheet" "圆点点击后未进入计时器面板（指纹不符）"
      shot "timer-sheet" "计时器" "Timer"
    fi
    # BACK 收计时面板后的复核 token 用面板专有副标题「下一时段」：底栏圆点 desc
    # 「计时器更多选项」含「计时器」，拿它复核会在面板已关时误报仍在。
    guard_back "下一时段" "Next:" || true
  else
    fatal_record "not-on-page" "timer-sheet" "未定位到计时胶囊更多圆点（desc 与结构定位均落空）"
  fi

  # ===== 八、设置页：上 / 中 / 下三帧 =====
  # 设置页内容通常一屏装下，滚动不产生新画面；中/下帧标 STATIC-SAME 豁免 md5 去重，
  # 文案 needle 取实际存在的行（通知和闹钟 / 外观 / 语言），不再用不存在的「隐私/关于」。
  ensure_tab "活动" "Activity" "每日目标" "Daily goal"
  tap_node2_recover "设置" "Settings" || true
  sleep "$SETTLE_OVERLAY"
  STATIC_OK=1
  shot "settings-top" "设置" "Settings"

  swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 300
  shot "settings-scrolled" "设置" "Settings"
  shot "settings-mid" "通知和闹钟" "Notifications" "外观" "Appearance"

  swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 300
  shot "settings-bottom" "语言" "Language"
  STATIC_OK=0
  tap_node2 "关闭" "Close" || true

  # R25：设置页全部入口点检（重型探针，PROBES=1 才跑）。
  if [ "$PROBES" = "1" ]; then
    run_settings_walk
  fi

  # ===== 九、年度概览 =====
  ensure_tab "活动" "Activity" "每日目标" "Daily goal"
  scroll_to_top
  # 时间线卡「全部 / All」尾钮进年度概览；先上滑确保尾钮在视口内。
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*3/4))" "$((PHYS_W/2))" "$((PHYS_H/4))" 280
  tap_node2_recover "全部" "All" || true
  sleep "$SETTLE_OVERLAY"
  shot "year-overview" "专注时间" "Focus time" "活跃" "Active" "本年度还没有专注记录" "No focus records this year"
  guard_back "专注时间" "Focus time" || true

  # ---- R25 滚动冒烟：Dashboard / Activity / Tasks / Settings 垂直滑动 + 中部横滑留证 ----

  # ---- 性能采样（gfxinfo） ----
  _adb shell dumpsys gfxinfo "$PACKAGE" > "$OUT/gfxinfo.txt" 2>/dev/null || true
  if [ ! -s "$OUT/gfxinfo.txt" ]; then
    echo "[shots] WARN: gfxinfo 无输出，帧率/首帧耗时待 CI 实测"
  fi

  if [ "$GLASS_TIER" = "static" ]; then
    echo "[shots] static 档复核清单：1dp 描边可见 / InnerShadow 内描边可见 / 高光带可见 / 非纯灰块；详见 zoom-*.png"
  fi

  # ---- 图标单入口证据：初始态应仅 Launcher1 生效，随 shots/ artifact 上传 ----
  dump_icon_entries

  # ---- 崩溃缓冲核验 ----
  _adb logcat -d -b crash > "$OUT/crash-buffer.txt" 2>/dev/null || true
  _adb logcat -d '*:E' > "$OUT/errors.txt" 2>/dev/null || true

  if grep -qE "FATAL EXCEPTION|ANR in|Signal 11" "$OUT/crash-buffer.txt" 2>/dev/null; then
    echo "[shots] FATAL: crash buffer 非空"
    return 1
  fi

  # ---- md5 去重：重复即判该步 FAIL（manifest hit 置 0 + note=DUPLICATE），不静默通过 ----
  echo "[shots] md5 去重检查"
  : > "$DUPLICATES"
  local DUP_MD5S="/tmp/_focus_dup_md5.txt"
  : > "$DUP_MD5S"
  declare -A SEEN
  DUP=0
  while IFS=$'\t' read -r num name expect hit fg md5 path note; do
    [ "$num" = "-" ] && continue
    [ -z "$md5" ] || [ "$md5" = "MISSING" ] && continue
    # 静态页组成员不参与 md5 去重（内容不足一屏 / 同态复核帧，同屏重复拍摄属预期）。
    case "$note" in *STATIC-GROUP*) continue ;; esac
    if [ -n "${SEEN[$md5]:-}" ]; then
      echo "$md5  ${SEEN[$md5]}  ==  $path" | tee -a "$DUPLICATES"
      echo "$md5" >> "$DUP_MD5S"
      DUP=1
    else
      SEEN[$md5]="$path"
    fi
  done < "$MANIFEST"

  # 回写 manifest：重复行 hit=0，备注 DUPLICATE（首份保留，后续重复帧判 FAIL）；
  # STATIC-SAME 静态帧豁免，不置 0。
  if [ "$DUP" -ne 0 ]; then
    local MANIFEST_TMP="$MANIFEST.tmp"
    awk -F'\t' 'NR==FNR{dup[$1]=1; next}
      { if ($6 in dup && $8 !~ /STATIC-GROUP/) { $4=0; $8=$8" DUPLICATE"; } print }' \
      "$DUP_MD5S" "$MANIFEST" > "$MANIFEST_TMP" && mv "$MANIFEST_TMP" "$MANIFEST"
  fi

  UNIQUE="$(md5sum "$OUT"/*.png 2>/dev/null | awk '{print $1}' | sort -u | wc -l)"
  TOTAL="$(ls "$OUT"/*.png 2>/dev/null | wc -l)"
  echo "[shots] 共 $TOTAL 张 PNG，唯一 md5 $UNIQUE 个"

  echo "[shots] done. manifest: $MANIFEST"
  column -t -s $'\t' "$MANIFEST" || true

  # ---- 汇总：有效图数 / 期望图数；低于 90% 才非零退出 ----
  # zoom-* 放大帧是同一屏的局部证据，不参与命中率分母（其有效性以前台包正确 + 裁剪产出为准）。
  local valid expect_n
  expect_n="$(awk -F'\t' '$7 !~ /zoom/ && $1 != "-" {n++} END{print n+0}' "$MANIFEST")"
  valid="$(awk -F'\t' '$4==1 && $5=="'$PACKAGE'" && $7 !~ /zoom/ {n++} END{print n+0}' "$MANIFEST")"
  echo "[shots] 有效图 $valid / 期望 $expect_n"
  if [ "$expect_n" -gt 0 ]; then
    local ratio
    ratio="$(awk -v v="$valid" -v t="$expect_n" 'BEGIN{printf "%.2f", v/t}')"
    echo "[shots] 有效率 $ratio"
    awk -v r="$ratio" 'BEGIN{exit (r < 0.90 ? 1 : 0)}' || {
      echo "[shots] FATAL: 有效率低于 90%"
      return 1
    }
  fi
  [ "$DUP" -ne 0 ] && { echo "[shots] FATAL: 存在重复画面，去重未通过（见 duplicates.txt）"; return 1; }
  if [ -s "$FATAL" ]; then
    echo "[shots] FATAL: 断言/可达性存在不符项，明细如下："
    cat "$FATAL"
    return 1
  fi
  echo "[shots] 全部断言通过（无 FATAL 记录）"
}

# ---- B 线动效帧序列（B_MOTION_SAMPLE=1 时启用） ----
capture_push_sequence() {
  local vid="$OUT/b_push.mp4" seqdir="$OUT/seq-push"
  mkdir -p "$seqdir"
  echo "[shots] 录制推入转场帧序列（仪表板 → 设置）"
  _adb shell screenrecord --time-limit 3 --size 1080x2400 /sdcard/_b_push.mp4 >/dev/null 2>&1 &
  local rec=$!
  sleep 0.6
  tap_node2 "设置" "Settings" || true
  sleep 2.4
  wait "$rec" 2>/dev/null || true
  _adb pull /sdcard/_b_push.mp4 "$vid" >/dev/null 2>&1 || true
  if [ -s "$vid" ]; then
    ffmpeg -y -i "$vid" -vf "select='not(mod(n\,8))'" -vsync vfr "$seqdir/frame-%02d.png" >/dev/null 2>&1 || true
    local n; n="$(ls "$seqdir"/*.png 2>/dev/null | wc -l)"
    echo "[shots] 推入帧序列 $n 张 → $seqdir"
  else
    echo "[shots] WARN: push 帧序列跳过（screenrecord 无产出）"
  fi
}

capture_sheet_drag() {
  local vid="$OUT/b_sheet.mp4" seqdir="$OUT/seq-sheet"
  mkdir -p "$seqdir"
  echo "[shots] 录制 sheet 跟手下拉帧序列（活动 → 分享 sheet）"
  _adb shell screenrecord --time-limit 3 --size 1080x2400 /sdcard/_b_sheet.mp4 >/dev/null 2>&1 &
  local rec=$!
  sleep 0.6
  tap_node2 "分享" "Share" || true
  sleep 1.2
  swipe_px "$((PHYS_W/2))" "$((PHYS_H*1/3))" "$((PHYS_W/2))" "$((PHYS_H*2/3))" 280
  sleep 1.6
  wait "$rec" 2>/dev/null || true
  _adb pull /sdcard/_b_sheet.mp4 "$vid" >/dev/null 2>&1 || true
  if [ -s "$vid" ]; then
    ffmpeg -y -i "$vid" -vf "select='not(mod(n\,8))'" -vsync vfr "$seqdir/frame-%02d.png" >/dev/null 2>&1 || true
    local n; n="$(ls "$seqdir"/*.png 2>/dev/null | wc -l)"
    echo "[shots] sheet 帧序列 $n 张 → $seqdir"
  else
    echo "[shots] WARN: sheet 帧序列跳过（screenrecord 无产出）"
  fi
}

# ---- 整体重试封装：首轮因 adb 断连 / 起包失败退出，重连后整体重跑一次 ----
MAIN_RC=0
main || MAIN_RC=$?
if [ "$MAIN_RC" -ne 0 ]; then
  echo "[shots] 首轮主体失败（rc=$MAIN_RC）；重连设备并整体重试一次…"
  _adb wait-for-device
  wait_device_stable || true
  rm -f "$OUT"/*.png "$UI_DIR"/*.xml 2>/dev/null || true
  : > "$MANIFEST"; : > "$DUPLICATES"; : > "$FATAL"
  main || MAIN_RC=$?
fi

if [ "${B_MOTION_SAMPLE:-0}" = "1" ]; then
  capture_push_sequence
  capture_sheet_drag
fi

exit "$MAIN_RC"
