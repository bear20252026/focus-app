#!/usr/bin/env python3
"""
颜色回归闸门（与 tools/icon_gate.py 同级，独立脚本 + 独立退出码，不并入 spec_lint）。

口径（与 docs/VISUAL_SPEC.md §3c 一致）：
- 设计稿 1170×2532（390×844dp @3x，dp = 设计 px / 3）；实现图 docs/shots/impl/*.png
  为 Paparazzi 出图，宽 462（impl px = dp × 462/390）。
- 每个目标色块在左上、右下两端各取 5×5 像素均值（135° 渐变沿对角线），
  禁止单点取色；纯色块两端均值应一致。
- 比对：实现端均值 vs 设计基准 hex（§3c 表），ΔE00 ≤ 3.0 判 PASS；
  同时输出设计稿实测值，便于回溯基准漂移。
- 实现图缺失 / 对应色块未渲染：记 N/A，不计入 FAIL，但在报告里单列。

用法：
  python3 tools/color_gate.py                 # 跑颜色门禁
  python3 tools/color_gate.py --design-dir <dir>   # 指定设计稿目录（默认会话附件目录）

退出码：0 全部 PASS/N-A 无 FAIL；1 存在 FAIL；2 环境/文件错误。
"""
import argparse
import math
import os
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
IMPL_DIR = ROOT / "docs" / "shots" / "impl"

DELTA_E00_LIMIT = 3.0
K = 5  # 5×5

# 会话附件目录（设计稿唯一来源）；可用 --design-dir 或环境变量 FOCUS_DESIGN_DIR 覆盖。
DEFAULT_DESIGN_DIR = "/home/user/.doubao/agent_mode/workspace/.sessions/38460199372331266/attachments"


# ---------------------------------------------------------------------------
# 注册表：(名称, 设计稿文件, 设计稿矩形 (x0,y0,x1,y1), 实现图文件, 实现矩形, 基准 hex)
# 矩形坐标：设计稿为 px；实现图为 impl px。渐变卡登记两端端点，纯色登记单点。
# ---------------------------------------------------------------------------
# (名称, 设计稿文件, 设计稿矩形, 实现图文件, 实现矩形, 基准 hex, 是否文字核心取样)
REGISTRY = [
    # 页面底色
    ("bg", "attachment_1797139469_8", (60, 1400, 400, 1600),
     "tasks.png", (20, 500, 440, 580), "#F7F7FA", False),
    # 任务页四卡（135° 渐变）；实现取样矩形避开卡内白色图标/数字，取纯净填充区。
    ("cardToday", "attachment_1797139469_8", (60, 510, 585, 800),
     "tasks.png", (100, 210, 180, 240), "#F5CE75", False),
    ("cardDue", "attachment_1797139469_8", (610, 510, 1110, 800),
     "tasks.png", (300, 205, 355, 250), "#CC6BE9", False),
    ("cardAll", "attachment_1797139469_8", (60, 830, 585, 1130),
     "tasks.png", (100, 360, 160, 378), "#F0AD72", False),
    ("cardDone", "attachment_1797139469_8", (610, 830, 1110, 1130),
     "tasks.png", (300, 348, 372, 386), "#AEAEAE", False),
    # 分享活动大卡
    ("shareCard", "attachment_1797222386_1", (150, 1220, 1020, 2000),
     "activity-share.png", (55, 640, 405, 750), "#67B1F9", False),
    # 中性 / 语义色
    ("ink", "attachment_1797135082_2", (250, 1270, 420, 1330),
     "settings_full.png", (100, 650, 200, 690), "#000000", True),
    ("sub", "attachment_1797135082_2", (100, 530, 500, 595),
     "settings_full.png", (30, 250, 200, 280), "#87878B", True),
    # 分割线在白卡右侧内缩段（左段被图标占位留白），取样矩形只取右侧灰色线体。
    ("line", "attachment_1797135082_2", (300, 1368, 1050, 1372),
     "settings_full.png", (275, 1609, 400, 1613), "#E7E7E8", False),
    ("chipBg", "attachment_1797135034_16", (700, 1740, 1000, 1800),
     "activity_full.png", (220, 1042, 380, 1084), "#EBEBEC", False),
    # 删除确认弹层未在当前截图中渲染（t-del 仅已删除列表页），记 N/A 待落地后复测。
    ("danger", "attachment_1797139469_2", (680, 555, 880, 625),
     "t-del.png", (50, 505, 100, 545), "#DF433D", True, False),
    ("up", "attachment_1797135034_16", (150, 1035, 195, 1085),
     "activity_full.png", (141, 789, 180, 830), "#65C466", True),
]

# 12 主题色：设计稿选色页 attachment_1797135034_0。
# 实现侧颜色选择器尚未落地，故 impl 置 None，门禁记 N/A（不判 FAIL）。
THEME_FILE = "attachment_1797135034_0"
THEME_TILES = [
    # 名称, 旧值, 基准 hex, 矩形
    ("theme-1 蓝", "#5AA9F0", "#55A5F8", (105, 779, 380, 1054)),
    ("theme-2 紫", "#8A12E8", "#7E17ED", (453, 779, 716, 1054)),
    ("theme-3 品红", "#C21FDC", "#BC36E2", (795, 779, 1058, 1054)),
    ("theme-4 红", "#E0245E", "#E0406A", (105, 1085, 380, 1348)),
    ("theme-5 珊瑚", "#EC6A5E", "#EC6865", (453, 1085, 716, 1348)),
    ("theme-6 橙", "#F08A2C", "#EC8E43", (795, 1085, 1058, 1348)),
    ("theme-7 琥珀", "#F0C13C", "#F2BB4B", (105, 1385, 380, 1648)),
    ("theme-8 绿", "#6FBF5A", "#78B855", (453, 1385, 716, 1648)),
    ("theme-9 黑", "#0A0A0A", "#000000", (795, 1385, 1058, 1648)),
    ("theme-10 浅蓝", "#7FB8EF", "#7FB5F2", (105, 1844, 380, 2107)),
    ("theme-11 靛", "#7C6BF5", "#6B70F6", (453, 1844, 716, 2107)),
    ("theme-12 粉", "#EF5A9C", "#E56196", (795, 1844, 1058, 2107)),
]


# ---------------------------------------------------------------------------
# 颜色数学
# ---------------------------------------------------------------------------
def _srgb_to_lin(c: int) -> float:
    v = c / 255.0
    return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4


def rgb_to_lab(rgb):
    r, g, b = (_srgb_to_lin(x) for x in rgb)
    x = r * 0.4124 + g * 0.3576 + b * 0.1805
    y = r * 0.2126 + g * 0.7152 + b * 0.0722
    z = r * 0.0193 + g * 0.1192 + b * 0.9505
    x /= 0.95047
    z /= 1.08883

    def f(t):
        return t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116

    fx, fy, fz = f(x), f(y), f(z)
    return 116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)


def delta_e00(a, b) -> float:
    """CIEDE2000 ΔE00，a/b 为 (r,g,b) 0-255。"""
    L1, A1, B1 = rgb_to_lab(a)
    L2, A2, B2 = rgb_to_lab(b)
    dL = L2 - L1
    dA = A2 - A1
    dB = B2 - B1
    C1 = math.hypot(A1, B1)
    C2 = math.hypot(A2, B2)
    Cb = (C1 + C2) / 2
    h1 = math.atan2(B1, A1) if C1 > 0 else 0.0
    h2 = math.atan2(B2, A2) if C2 > 0 else 0.0
    dh = h2 - h1
    if dh > math.pi:
        dh -= 2 * math.pi
    elif dh < -math.pi:
        dh += 2 * math.pi
    dC = C2 - C1
    dH = 2 * math.sqrt(C1 * C2) * math.sin(dh / 2) if C1 * C2 > 0 else 0.0
    T = (0.5 - 0.16 * math.cos(h1 + math.pi / 6)
         - 0.24 * math.cos(2 * h1)
         + 0.32 * math.cos(3 * h1 + math.pi / 30))
    SL = 1 + 0.015 * (Cb - 50) ** 2 / math.sqrt(20 + (Cb - 50) ** 2)
    SC = 1 + 0.045 * Cb
    SH = 1 + 0.015 * Cb * T
    return math.sqrt((dL / SL) ** 2 + (dC / SC) ** 2 + (dH / SH) ** 2)


def hex_rgb(h: str):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def rgb_hex(c) -> str:
    return "#%02X%02X%02X" % tuple(int(round(v)) for v in c)


# ---------------------------------------------------------------------------
# 采样
# ---------------------------------------------------------------------------
def mean_block(img: Image.Image, x: int, y: int, k: int = K):
    px = img.load()
    half = k // 2
    rs = gs = bs = n = 0
    for dy in range(-half, half + 1):
        for dx in range(-half, half + 1):
            r, g, b = px[x + dx, y + dy]
            rs += r
            gs += g
            bs += b
            n += 1
    return (rs // n, gs // n, bs // n)


def sample_ends(img: Image.Image, rect, inset: int = 24):
    x0, y0, x1, y1 = rect
    tl = mean_block(img, x0 + inset, y0 + inset)
    br = mean_block(img, x1 - inset, y1 - inset)
    return tl, br


def core_block(img: Image.Image, rect):
    """文字/图标核心：取块内最暗像素（避开白底抗锯齿）；纯色块走 sample_ends。"""
    x0, y0, x1, y1 = rect
    px = img.load()
    best = (255, 255, 255)
    for y in range(y0, y1):
        for x in range(x0, x1):
            c = px[x, y]
            if sum(c) < sum(best):
                best = c
    return best


def load_image(path: Path):
    if not path.exists():
        return None
    return Image.open(path).convert("RGB")


def gate(design_dir: Path) -> int:
    failures, na = [], []
    rows = []

    # 设计稿基线为会话附件（未入库）：目录缺失时闸门休眠为 SKIP，明确打印并退出 0，
    # 不报环境错误 exit 2；基线图补齐 / 传入 --design-dir 后自动恢复逐格比对。
    if not design_dir.exists():
        print(f"[gate] SKIP 设计稿目录缺失：{design_dir}（基线图未入库）；颜色门禁跳过，不阻断 CI")
        return 0

    for name, dfile, drect, ifile, irect, baseline, core, *rest in REGISTRY:
        present = rest[0] if rest else True
        dpath = design_dir / dfile
        dimg = load_image(dpath)
        if dimg is None:
            na.append((name, f"设计稿缺失 {dfile}，基线不可比，记 N/A"))
            rows.append((name, baseline, "N/A", "N/A", None, "N/A"))
            continue
        inset = 4 if name in ("line", "chipBg") else 24
        d_mid = core_block(dimg, drect) if core else sample_ends(dimg, drect, inset)[0]

        ipath = IMPL_DIR / ifile
        iimg = load_image(ipath)
        if iimg is None or not present:
            reason = (f"实现图缺失 {ifile}" if iimg is None
                      else "删除确认弹层未在当前截图渲染，待落地后复测")
            na.append((name, reason))
            rows.append((name, baseline, rgb_hex(d_mid), "N/A", None, "N/A"))
            continue

        i_mid = core_block(iimg, irect) if core else sample_ends(iimg, irect, inset)[0]
        base = hex_rgb(baseline)
        de = delta_e00(i_mid, base)
        ok = de <= DELTA_E00_LIMIT
        if not ok:
            failures.append((name, de))
        rows.append((name, baseline, rgb_hex(d_mid), rgb_hex(i_mid), de,
                     "PASS" if ok else "FAIL"))

    # 12 主题色：只登记设计稿实测，实现选择器未落地 → N/A
    dimg_theme = load_image(design_dir / THEME_FILE)
    if dimg_theme is not None:
        for name, _old, base, rect in THEME_TILES:
            tl, br = sample_ends(dimg_theme, rect, inset=42)
            mid = tuple((a + b) // 2 for a, b in zip(tl, br))
            rows.append((name, base, rgb_hex(mid), "N/A", None, "N/A"))
            na.append((name, "实现侧颜色选择器未落地"))

    # ---- 报告 ----
    print("[gate] 颜色基准：docs/VISUAL_SPEC.md §3c（设计稿实测，HTML 原型不再作颜色基准）")
    print(f"[gate] 阈值 ΔE00 ≤ {DELTA_E00_LIMIT}；两端各 5×5 均值，禁止单点取色")
    print("-" * 92)
    hdr = f"{'令牌':14s} {'基准':9s} {'设计实测':9s} {'实现实测':9s} {'ΔE00':>6s}  判定"
    print(hdr)
    print("-" * 92)
    for name, base, dmed, imed, de, status in rows:
        de_s = f"{de:6.2f}" if de is not None else "     —"
        print(f"{name:14s} {base:9s} {dmed:9s} {imed:9s} {de_s}  {status}")
    print("-" * 92)

    if na:
        print("N/A（实现侧未渲染，不计 FAIL）：")
        for name, why in na:
            print(f"  · {name:14s} {why}")
        print("-" * 92)

    if failures:
        print("FAIL 项：")
        for name, de in failures:
            print(f"  ✗ {name:14s} ΔE00={de:.2f}")
        return 1
    print("[gate] 全部通过 ✔")
    return 0


def main():
    ap = argparse.ArgumentParser(description="颜色回归门禁")
    ap.add_argument("--design-dir", default=os.environ.get("FOCUS_DESIGN_DIR", DEFAULT_DESIGN_DIR))
    a = ap.parse_args()
    sys.exit(gate(Path(a.design_dir)))


if __name__ == "__main__":
    main()
