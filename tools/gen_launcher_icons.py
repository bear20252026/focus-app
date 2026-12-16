#!/usr/bin/env python3
"""
生成三套真实 launcher 图标资源（可复跑）。

三套形态（与引导页 IconStep 预览同一图形）：
  1. 渐变底（accent→accentDark）+ 白色 "FOCUS" 字标
  2. 白底 + accent 色 "FOCUS" 字标
  3. 渐变底 + 白色台灯标（path 与 ui/common/Glyphs.kt 的 Ico.Lamp 一致）

产出：
  - app/src/main/res/mipmap-<mdpi|hdpi|xhdpi|xxhdpi|xxxhdpi>/
      ic_launcher_{1,2,3}.png            旧版全幅方形位图
      ic_launcher_{1,2,3}_round.png      旧版圆形掩码位图
      ic_launcher_{1,2,3}_fg.png          自适应图标前景层（透明底）
  - app/src/main/res/mipmap-anydpi-v26/
      ic_launcher_{1,2,3}.xml            adaptive-icon（foreground/background 分层）
      ic_launcher_{1,2,3}_round.xml       round 版 adaptive-icon
  - app/src/main/res/drawable/
      ic_bg_gradient.xml / ic_bg_white.xml 背景层
  - docs/shots/diff/launcher-icons.png   三形态接触表（48dp / 192px 两列）

颜色口径与 core/Tokens.kt 的 Palette.of 一致：
  accent 取主题表首色 #55A5F8；accentDark = 向黑混 0.18；onAccent 为白。
灯形 path 只读引用 Glyphs.kt（本脚本不改动该文件）。

用法：
  python3 tools/gen_launcher_icons.py
"""
from __future__ import annotations

import io
import re
from pathlib import Path

import cairosvg
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
FONT_DIR = RES / "font"
DIFF = ROOT / "docs" / "shots" / "diff"

# ---- 颜色（与 Palette.of 同一套推导，首色主题） ----
ACCENT = (0x55, 0xA5, 0xF8)


def mix_black(hex_rgb: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return tuple(round(v + (0 - v) * t) for v in hex_rgb)  # type: ignore[return-value]


ACCENT_DARK = mix_black(ACCENT, 0.18)
WHITE = (255, 255, 255)


def hx(c: tuple[int, int, int]) -> str:
    return "#%02X%02X%02X" % c


# ---- 密度 → 启动器图标边长 px（48dp 基准） ----
DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

# 自适应图标：108dp 画布，安全区 72dp（中心 54dp）。
ADAPTIVE_DP = 108
SAFE_DP = 72

WORDMARK = "FOCUS"

# ---- Lamp 部件：d 与 alpha 逐字照 Glyphs.kt("Lamp")，不在此重设计 ----
def _rrect(x: float, y: float, w: float, h: float, rx: float) -> str:
    r = min(rx, w / 2, h / 2)
    return (
        f"M{x + r} {y} H{x + w - r} Q{x + w} {y} {x + w} {y + r} V{y + h - r} "
        f"Q{x + w} {y + h} {x + w - r} {y + h} H{x + r} Q{x} {y + h} {x} {y + h - r} "
        f"V{y + r} Q{x} {y} {x + r} {y} Z"
    )


# 设计稿 R17：台灯整体纯白实心（手臂/支杆不再降透明度）。
LAMP_PARTS: list[tuple[str, float]] = [
    ("M13.7 3.9a3 3 0 0 1 4.2 0l2.2 2.2a3 3 0 0 1 0 4.2l-2.3 2.3-6.4-6.4z", 1.0),
    ("M10.6 7.6 6.2 12a1 1 0 0 0 0 1.4l.7.7-1.4 1.4 1.4 1.4 1.4-1.4.7.7a1 1 0 0 0 1.4 0l4.4-4.4z", 1.0),
    (_rrect(8.0, 20.0, 8.0, 2.0, 1.0), 1.0),
    (_rrect(10.6, 17.0, 2.8, 3.2, 0.6), 1.0),
]

# 三套定义：背景类型 / 前景类型 / 前景色
VARIANTS = [
    {"bg": "gradient", "fg": "text", "fg_color": WHITE},
    {"bg": "white", "fg": "text", "fg_color": ACCENT},
    {"bg": "gradient", "fg": "lamp", "fg_color": WHITE},
]


def gradient(size: int) -> Image.Image:
    """对角线渐变（TL→BR），与 Compose Brush.linearGradient 默认方向一致。"""
    img = Image.new("RGB", (size, size))
    px = img.load()
    dark = ACCENT_DARK
    for y in range(size):
        for x in range(size):
            t = (x + y) / (2 * (size - 1))
            px[x, y] = tuple(round(ACCENT[i] + (dark[i] - ACCENT[i]) * t) for i in range(3))
    return img


def _fit_font(text: str, target_w: int, tracking_em: float = 0.04) -> ImageFont.FreeTypeFont:
    """按目标宽度二分字号；tracking 按 em 比例。"""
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


def render_wordmark(canvas: int, fg_color: tuple[int, int, int]) -> Image.Image:
    """透明画布上居中绘制带字距的 FOCUS 字标，内容限制在安全区宽度内。"""
    out = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    safe_px = canvas * SAFE_DP / ADAPTIVE_DP
    target_w = safe_px * 0.70
    font = _fit_font(WORDMARK, int(target_w))
    track = 0.04 * font.size
    widths = [font.getbbox(ch)[2] for ch in WORDMARK]
    total = sum(widths) + track * (len(WORDMARK) - 1)
    bbox = font.getbbox(WORDMARK)
    text_h = bbox[3] - bbox[1]
    x = (canvas - total) / 2
    y = (canvas - text_h) / 2 - bbox[1]
    d = ImageDraw.Draw(out)
    for ch, w in zip(WORDMARK, widths):
        d.text((x, y), ch, font=font, fill=fg_color)
        x += w + track
    return out


def render_lamp(canvas: int, tint: tuple[int, int, int]) -> Image.Image:
    """透明画布上按 24 视口绘制白色灯形标；path 与 Ico.Lamp 一致。

    先按视口栅格化，再按 alpha 包围盒裁掉视口留白，缩回安全框内居中。
    """
    parts = "".join(
        f'<path d="{d}" fill="{hx(tint)}" fill-opacity="{alpha}"/>' for d, alpha in LAMP_PARTS
    )
    svg = (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" '
        f'width="{canvas}" height="{canvas}">{parts}</svg>'
    )
    png = cairosvg.svg2png(bytestring=svg.encode("utf-8"), output_width=canvas, output_height=canvas)
    raw = Image.open(io.BytesIO(png)).convert("RGBA")
    bbox = raw.getbbox()
    glyph = raw.crop(bbox)
    safe = canvas * SAFE_DP / ADAPTIVE_DP
    fit = safe * 0.55
    scale = min(fit / glyph.width, fit / glyph.height)
    gw, gh = round(glyph.width * scale), round(glyph.height * scale)
    glyph = glyph.resize((gw, gh), Image.LANCZOS)
    out = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    out.paste(glyph, ((canvas - gw) // 2, (canvas - gh) // 2), glyph)
    return out


def foreground(layer: int, canvas: int) -> Image.Image:
    v = VARIANTS[layer]
    if v["fg"] == "text":
        return render_wordmark(canvas, v["fg_color"])
    return render_lamp(canvas, v["fg_color"])


def composite(layer: int, size: int, round_mask: bool) -> Image.Image:
    """旧版位图：背景铺满方形（round 版再套圆形透明掩码），前景落入安全区。"""
    v = VARIANTS[layer]
    bg = gradient(size) if v["bg"] == "gradient" else Image.new("RGB", (size, size), WHITE)
    fg = foreground(layer, size)
    bg.paste(fg, ((size - size) // 2, 0), fg)
    if v["bg"] == "white" and not round_mask:
        # 白底图标在浅色桌面上需要一条浅描边，口径同 Tok.stroke。
        d = ImageDraw.Draw(bg)
        d.rectangle((0, 0, size - 1, size - 1), outline=(0xED, 0xEF, 0xF2), width=max(1, size // 48))
    if round_mask:
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, size - 1, size - 1), fill=255)
        out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        out.paste(bg, (0, 0), mask)
        return out
    return bg.convert("RGBA")


def write_adaptive_xml(layer: int, name: str) -> None:
    v = VARIANTS[layer]
    bg_ref = "@drawable/ic_bg_gradient" if v["bg"] == "gradient" else "@drawable/ic_bg_white"
    xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        f'    <background android:drawable="{bg_ref}"/>\n'
        f'    <foreground android:drawable="@mipmap/ic_launcher_{layer + 1}_fg"/>\n'
        '</adaptive-icon>\n'
    )
    (RES / "mipmap-anydpi-v26").mkdir(parents=True, exist_ok=True)
    (RES / "mipmap-anydpi-v26" / f"{name}.xml").write_text(xml, encoding="utf-8")


def write_background_drawables() -> None:
    (RES / "drawable").mkdir(parents=True, exist_ok=True)
    (RES / "drawable" / "ic_bg_gradient.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n'
        f'    <gradient android:type="linear" android:angle="315" '
        f'android:startColor="{hx(ACCENT)}" android:endColor="{hx(ACCENT_DARK)}"/>\n'
        '</shape>\n',
        encoding="utf-8",
    )
    (RES / "drawable" / "ic_bg_white.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n'
        f'    <solid android:color="{hx(WHITE)}"/>\n'
        '</shape>\n',
        encoding="utf-8",
    )


def contact_sheet() -> None:
    """三形态接触表：上排 48dp（mdpi 边长），下排 192px（xxxhdpi 边长），并排标注。"""
    DIFF.mkdir(parents=True, exist_ok=True)
    labels = ["① 渐变底 · 白字标", "② 白底 · accent 字标", "③ 渐变底 · 白灯形标"]
    small, big = 48, 192
    pad, col_w = 24, 250
    header_h, caption_h = 34, 26
    row1_h = small + caption_h
    row2_h = big + caption_h
    canvas_w = pad * 2 + col_w * 3
    canvas_h = header_h + row1_h + row2_h + pad
    sheet = Image.new("RGB", (canvas_w, canvas_h), (246, 247, 249))
    d = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.truetype(str(FONT_DIR / "noto_sans_sc_medium.ttf"), 17)
        font_s = ImageFont.truetype(str(FONT_DIR / "noto_sans_sc_regular.ttf"), 14)
    except OSError:
        font = font_s = ImageFont.load_default()

    for i, label in enumerate(labels):
        cx = pad + col_w * i
        tw = d.textlength(label, font=font)
        d.text((cx + (col_w - tw) / 2, 8), label, fill=(30, 34, 40), font=font)

    y1 = header_h
    for i in range(3):
        cx = pad + col_w * i + (col_w - small) // 2
        small_img = composite(i, small, round_mask=False)
        sheet.paste(small_img, (cx, y1), small_img)
        d.text((pad + col_w * i + (col_w - d.textlength("48dp · mdpi", font=font_s)) / 2,
                y1 + small + 4), "48dp · mdpi", fill=(90, 95, 102), font=font_s)

    y2 = header_h + row1_h
    d.text((pad, y2 + 4), "192px · xxxhdpi", fill=(90, 95, 102), font=font_s)
    for i in range(3):
        cx = pad + col_w * i + (col_w - big) // 2
        big_img = composite(i, big, round_mask=False)
        sheet.paste(big_img, (cx, y2 + caption_h - 6), big_img)

    sheet.save(DIFF / "launcher-icons.png")
    print(f"OK contact sheet -> {DIFF / 'launcher-icons.png'}")


def main() -> None:
    write_background_drawables()
    for layer, _v in enumerate(VARIANTS):
        for density, size in DENSITIES.items():
            mip = RES / f"mipmap-{density}"
            mip.mkdir(parents=True, exist_ok=True)
            # 旧版方形 / 圆形位图
            composite(layer, size, round_mask=False).save(mip / f"ic_launcher_{layer + 1}.png")
            composite(layer, size, round_mask=True).save(mip / f"ic_launcher_{layer + 1}_round.png")
            # 自适应前景层：108dp 画布 → 按密度换算边长
            fg_size = round(size * ADAPTIVE_DP / 48)
            foreground(layer, fg_size).save(mip / f"ic_launcher_{layer + 1}_fg.png")
        write_adaptive_xml(layer, f"ic_launcher_{layer + 1}")
        write_adaptive_xml(layer, f"ic_launcher_{layer + 1}_round")
    contact_sheet()
    print("OK launcher icons generated:", [f"ic_launcher_{i + 1}" for i in range(3)])


if __name__ == "__main__":
    main()
