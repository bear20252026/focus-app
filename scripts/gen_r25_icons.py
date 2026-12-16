#!/usr/bin/env python3
"""
R25 B 线：重绘引导页第 2 / 3 枚应用图标（squircle 圆润方卡），并同步桌面 launcher 图标。

背景与问题（真机截图 + 实测）：
  - 第 1 枚 ic_onb_1 / ic_launcher_1* 是「完整圆润方卡 + 蓝圆白字标」，四角外透明、
    圆角与排版都合格，本脚本**一个像素都不动**；其 alpha 蒙版作为第 2 / 3 枚的几何基准。
  - 第 2 枚旧版：alpha 全不透明、灰线 #EDEFF2 直角边框 + 内嵌小方块，白卡上贴小方块显留空。
  - 第 3 枚旧版：alpha 全不透明、直角蓝方块，内部台灯图形偏小。

重绘口径：
  - 第 2 枚：白色圆润方卡（圆角半径与第 1 枚一致，四角外透明；无灰描边、无内嵌白框、
    无内边距留空），中央主蓝 #55A5F8 系「FOCUS」字标，大而居中、饱满。
  - 第 3 枚：主蓝渐变（#55A5F8 → 向黑混 0.18 的 accentDark）圆润方卡（同半径、四角外透明），
    中央白色台灯图形（path 与 drawable/ic_lamp.xml 的 Ico.Lamp 同口径），放大铺满、居中。

产出（第 1 枚全部不写）：
  - drawable-nodpi/ic_onb_2.png、ic_onb_3.png（192×192，尺寸与旧版一致）
  - mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_2.png、ic_launcher_2_round.png、
    ic_launcher_3.png、ic_launcher_3_round.png（48/72/96/144/192）
      * 方形位图：蒙版沿用第 1 枚的 squircle 几何（按密度等比缩放）。
      * round 位图：圆形掩码与 squircle 蒙版相交（沿用旧版 2/3 round 的圆形规格）。

纯 PIL / cairosvg，可复跑；本机不做 gradle 编译。

用法：
  python3 scripts/gen_r25_icons.py            # 生成资源 + 自检 + 对照图
  python3 scripts/gen_r25_icons.py --check   # 只跑自检，不写资源
"""
from __future__ import annotations

import io
import subprocess
import sys
from pathlib import Path

import cairosvg
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
FONT_DIR = RES / "font"
EVIDENCE = ROOT / "docs" / "evidence"

# ---- 颜色（与 core/Tokens.kt Palette.of 首色主题一致） ----
ACCENT = (0x55, 0xA5, 0xF8)


def mix_black(rgb: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return tuple(round(v * (1 - t)) for v in rgb)  # type: ignore[return-value]


ACCENT_DARK = mix_black(ACCENT, 0.18)
WHITE = (255, 255, 255)
CARD_WHITE = (255, 255, 255)

ONB_SIZE = 192
DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

WORDMARK = "FOCUS"
# 字标 / 台灯在画布内的目标占比（相对边长）
WORDMARK_FIT = 0.64
LAMP_FIT = 0.70
TRACKING_EM = 0.04

# ---- 台灯 path（与 app/src/main/res/drawable/ic_lamp.xml 逐字一致） ----
LAMP_PARTS = [
    "M13.7 3.9a3 3 0 0 1 4.2 0l2.2 2.2a3 3 0 0 1 0 4.2l-2.3 2.3-6.4-6.4z",
    "M10.6 7.6 6.2 12a1 1 0 0 0 0 1.4l .7 .7 -1.4 1.4 1.4 1.4 1.4 -1.4 .7 .7a1 1 0 0 0 1.4 0l 4.4 -4.4z",
    "M9 20 H15 Q16 20 16 21 V21 Q16 22 15 22 H9 Q8 22 8 21 V21 Q8 20 9 20 Z",
    "M11.2 17 H12.8 Q13.4 17 13.4 17.6 V19.6 Q13.4 20.2 12.8 20.2 H11.2 Q10.6 20.2 10.6 19.6 V17.6 Q10.6 17 11.2 17 Z",
]


def hx(c: tuple[int, int, int]) -> str:
    return "#%02X%02X%02X" % c


# ---- 第 1 枚的 alpha 蒙版（几何基准；只读，不改第 1 枚） ----
def reference_mask() -> Image.Image:
    ref = Image.open(RES / "drawable-nodpi" / "ic_onb_1.png").convert("RGBA")
    return ref.split()[3]


REF_MASK = reference_mask()


def squircle_mask(size: int) -> Image.Image:
    """把第 1 枚的圆角方卡蒙版等比缩放到目标边长（保留抗锯齿 alpha）。"""
    return REF_MASK.resize((size, size), Image.LANCZOS)


def gradient(size: int) -> Image.Image:
    """对角线渐变（TL→BR），与 Compose Brush.linearGradient 默认方向一致。"""
    img = Image.new("RGB", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            t = (x + y) / (2 * (size - 1))
            px[x, y] = tuple(
                round(ACCENT[i] + (ACCENT_DARK[i] - ACCENT[i]) * t) for i in range(3)
            )
    return img.convert("RGBA")


def _fit_font(text: str, target_w: int, tracking_em: float) -> ImageFont.FreeTypeFont:
    path = FONT_DIR / "noto_sans_sc_black.ttf"
    lo, hi = 8, 400
    best = lo
    while lo <= hi:
        mid = (lo + hi) // 2
        f = ImageFont.truetype(str(path), mid)
        widths = [f.getbbox(ch)[2] for ch in text]
        track = tracking_em * mid
        w = sum(widths) + track * (len(text) - 1)
        if w <= target_w:
            best = mid
            lo = mid + 1
        else:
            hi = mid - 1
    return ImageFont.truetype(str(path), best)


def render_wordmark(canvas: int, fg: tuple[int, int, int]) -> Image.Image:
    """透明画布上居中绘制带字距的 FOCUS 字标。"""
    out = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    target_w = int(canvas * WORDMARK_FIT)
    font = _fit_font(WORDMARK, target_w, TRACKING_EM)
    track = TRACKING_EM * font.size
    widths = [font.getbbox(ch)[2] for ch in WORDMARK]
    total = sum(widths) + track * (len(WORDMARK) - 1)
    bbox = font.getbbox(WORDMARK)
    text_h = bbox[3] - bbox[1]
    x = (canvas - total) / 2
    y = (canvas - text_h) / 2 - bbox[1]
    d = ImageDraw.Draw(out)
    for ch, w in zip(WORDMARK, widths):
        d.text((x, y), ch, font=font, fill=fg + (255,))
        x += w + track
    return out


def render_lamp(canvas: int, tint: tuple[int, int, int]) -> Image.Image:
    """透明画布上绘制白色台灯（24 视口），裁掉视口留白后按 LAMP_FIT 放大居中。"""
    parts = "".join(
        f'<path d="{d}" fill="{hx(tint)}" fill-opacity="1"/>' for d in LAMP_PARTS
    )
    svg = (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" '
        f'width="{canvas * 4}" height="{canvas * 4}">{parts}</svg>'
    )
    png = cairosvg.svg2png(bytestring=svg.encode("utf-8"),
                           output_width=canvas * 4, output_height=canvas * 4)
    raw = Image.open(io.BytesIO(png)).convert("RGBA")
    bbox = raw.getbbox()
    glyph = raw.crop(bbox)
    fit = canvas * LAMP_FIT
    scale = min(fit / glyph.width, fit / glyph.height)
    gw, gh = max(1, round(glyph.width * scale)), max(1, round(glyph.height * scale))
    glyph = glyph.resize((gw, gh), Image.LANCZOS)
    out = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    out.paste(glyph, ((canvas - gw) // 2, (canvas - gh) // 2), glyph)
    return out


def compose(kind: int, size: int, round_mask: bool) -> Image.Image:
    """kind: 2 = 白卡 + 蓝字标；3 = 蓝渐变卡 + 白台灯。"""
    if kind == 3:
        bg = gradient(size)
        fg = render_lamp(size, WHITE)
    else:
        bg = Image.new("RGBA", (size, size), CARD_WHITE + (255,))
        fg = render_wordmark(size, ACCENT)
    bg.alpha_composite(fg, (0, 0))

    mask = squircle_mask(size)
    if round_mask:
        circle = Image.new("L", (size, size), 0)
        ImageDraw.Draw(circle).ellipse((0, 0, size - 1, size - 1), fill=255)
        mask = Image.fromarray(
            np.minimum(np.asarray(mask), np.asarray(circle)), mode="L"
        )

    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(bg, (0, 0), mask)
    return out


def write_outputs() -> None:
    # 引导页预览位图（192×192）
    (RES / "drawable-nodpi").mkdir(parents=True, exist_ok=True)
    compose(2, ONB_SIZE, False).save(RES / "drawable-nodpi" / "ic_onb_2.png")
    compose(3, ONB_SIZE, False).save(RES / "drawable-nodpi" / "ic_onb_3.png")

    # 桌面 launcher：5 个密度桶，方形 / round 各一套
    for density, size in DENSITIES.items():
        bucket = RES / f"mipmap-{density}"
        bucket.mkdir(parents=True, exist_ok=True)
        compose(2, size, False).save(bucket / "ic_launcher_2.png")
        compose(2, size, True).save(bucket / "ic_launcher_2_round.png")
        compose(3, size, False).save(bucket / "ic_launcher_3.png")
        compose(3, size, True).save(bucket / "ic_launcher_3_round.png")


# ---- 自检 ----
def _alpha_stats(im: Image.Image) -> dict:
    a = np.asarray(im.convert("RGBA"))[..., 3]
    H, W = a.shape
    ys, xs = np.where(a > 10)
    if len(xs) == 0:
        return {"size": (W, H), "coverage": 0.0, "bbox": None, "lead_top": W, "lead_left": H}
    bbox = (int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1)
    top_row = int(np.where(a[0] > 10)[0].min()) if (a[0] > 10).any() else W
    left_col = int(np.where(a[:, 0] > 10)[0].min()) if (a[:, 0] > 10).any() else H
    return {
        "size": (W, H),
        "coverage": round(float((a > 10).mean()) * 100, 2),
        "bbox": bbox,
        "bbox_w_pct": round((bbox[2] - bbox[0]) / W * 100, 1),
        "bbox_h_pct": round((bbox[3] - bbox[1]) / H * 100, 1),
        "lead_top": top_row,
        "lead_left": left_col,
    }


def _edge_profile(im: Image.Image, rows: list[int]) -> dict[int, int]:
    """指定顶行的首个透明→不透明边界（首不透明 x），用于比对三枚圆角一致。"""
    a = np.asarray(im.convert("RGBA"))[..., 3]
    out = {}
    for y in rows:
        if y < a.shape[0]:
            xs = np.where(a[y] > 10)[0]
            out[y] = int(xs.min()) if len(xs) else a.shape[1]
    return out


def self_check() -> int:
    onb = {
        "ic_onb_1 (基准, 未改)": RES / "drawable-nodpi" / "ic_onb_1.png",
        "ic_onb_2 (重绘)": RES / "drawable-nodpi" / "ic_onb_2.png",
        "ic_onb_3 (重绘)": RES / "drawable-nodpi" / "ic_onb_3.png",
    }
    rows = [0, 1, 2, 3, 4, 8, 16, 24, 32, 48]
    profiles: dict[str, dict[int, int]] = {}
    stats: dict[str, dict] = {}
    all_ok = True
    for label, p in onb.items():
        im = Image.open(p)
        st = _alpha_stats(im)
        stats[label] = st
        prof = _edge_profile(im, rows)
        profiles[label] = prof
        print(f"\n{label}  {p.name}")
        print(f"  尺寸 {st['size']}  可见像素覆盖 {st['coverage']}%  bbox {st['bbox']} "
              f"({st['bbox_w_pct']}% × {st['bbox_h_pct']}%)")
        print(f"  顶行首不透明 x={st['lead_top']}  左列首不透明 y={st['lead_left']}")
        print(f"  边缘剖面: {prof}")

    ref = stats["ic_onb_1 (基准, 未改)"]

    # 圆角一致性：第 2/3 枚与第 1 枚在同一行的首不透明 x 相差 ≤1px
    ref_prof = profiles["ic_onb_1 (基准, 未改)"]
    for label in ("ic_onb_2 (重绘)", "ic_onb_3 (重绘)"):
        for y, x_ref in ref_prof.items():
            x_new = profiles[label][y]
            if abs(x_new - x_ref) > 1:
                all_ok = False
                print(f"  ✗ {label} 行 {y} 边界 {x_new} 与基准 {x_ref} 偏差 >1px")

    # 铺满度：第 2/3 枚的 bbox 占比 / 可见像素覆盖与基准第 1 枚相差 ≤1%（同一方卡几何，
    # 不允许内部留白把卡面缩成小方块；基准自身边缘抗锯齿外的 2px 透明边沿用样沿用）。
    for label in ("ic_onb_2 (重绘)", "ic_onb_3 (重绘)"):
        st = stats[label]
        for key in ("bbox_w_pct", "bbox_h_pct", "coverage"):
            if abs(st[key] - ref[key]) > 1.0:
                all_ok = False
                print(f"  ✗ {label} {key} {st[key]} 与基准 {ref[key]} 偏差 >1%")

    # launcher 资源存在性与尺寸
    for density, size in DENSITIES.items():
        for stem in ("ic_launcher_2", "ic_launcher_2_round", "ic_launcher_3", "ic_launcher_3_round"):
            p = RES / f"mipmap-{density}" / f"{stem}.png"
            if not p.exists():
                all_ok = False
                print(f"  ✗ 缺失 {p}")
                continue
            if Image.open(p).size != (size, size):
                all_ok = False
                print(f"  ✗ 尺寸不符 {p}: {Image.open(p).size} != {(size, size)}")

    print("\n自检结论：", "全部通过 ✔" if all_ok else "存在不达标项 ✗")
    return 0 if all_ok else 1


def make_evidence_sheet() -> None:
    """重绘前 / 后三枚并排对照图（前 = 从 git 读旧版，后 = 当前资源）。"""
    EVIDENCE.mkdir(parents=True, exist_ok=True)
    labels = ["① 基准", "② 白底字标", "③ 蓝渐变台灯"]
    old: list[Image.Image] = []
    for stem in ("ic_onb_1", "ic_onb_2", "ic_onb_3"):
        blob = subprocess.check_output(
            ["git", "show", f"HEAD:app/src/main/res/drawable-nodpi/{stem}.png"])
        old.append(Image.open(io.BytesIO(blob)).convert("RGBA"))
    new = [Image.open(RES / "drawable-nodpi" / f"{s}.png").convert("RGBA")
           for s in ("ic_onb_1", "ic_onb_2", "ic_onb_3")]

    cell = 192
    pad, gap, header, caption = 20, 24, 36, 26
    W = pad * 2 + cell * 3 + gap * 2
    H = header + (cell + caption) * 2 + pad
    sheet = Image.new("RGB", (W, H), (246, 247, 249))
    d = ImageDraw.Draw(sheet)
    try:
        f_head = ImageFont.truetype(str(FONT_DIR / "noto_sans_sc_medium.ttf"), 17)
        f_cap = ImageFont.truetype(str(FONT_DIR / "noto_sans_sc_regular.ttf"), 14)
    except OSError:
        f_head = f_cap = ImageFont.load_default()

    for c, label in enumerate(labels):
        cx = pad + c * (cell + gap)
        d.text((cx + (cell - d.textlength(label, font=f_head)) / 2, 8), label,
               fill=(30, 34, 40), font=f_head)

    def paste_row(imgs: list[Image.Image], y: int, cap: str) -> None:
        for c, im in enumerate(imgs):
            cx = pad + c * (cell + gap)
            bg = Image.new("RGBA", (cell, cell), (230, 231, 234, 255))
            bg.alpha_composite(im.resize((cell, cell), Image.LANCZOS))
            sheet.paste(bg.convert("RGB"), (cx, y))
        d.text((pad, y + cell + 4), cap, fill=(90, 95, 102), font=f_cap)

    paste_row(old, header, "重绘前（旧版）")
    paste_row(new, header + cell + caption, "重绘后（新版）")
    out = EVIDENCE / "r25_icons_before_after.png"
    sheet.save(out)
    print(f"对照图 -> {out}")


def main() -> None:
    if "--check" not in sys.argv:
        write_outputs()
    code = self_check()
    if "--check" not in sys.argv:
        make_evidence_sheet()
    sys.exit(code)


if __name__ == "__main__":
    main()
