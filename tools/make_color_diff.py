#!/usr/bin/env python3
"""生成「设计稿 vs 实现」颜色并排对比图（docs/shots/diff/color/）。

- cards_design_vs_impl.png：任务页四卡，左设计稿基准、右实现截图。
- palette_12.png：12 主题色色板（取自设计稿选色页，实现侧颜色选择器尚未落地）。

只做裁切 / 缩放 / 并排，不改任何布局、间距、字号、圆角。
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
DESIGN_DIR = Path(
    "/home/user/.doubao/agent_mode/workspace/.sessions/38460199372331266/attachments"
)
IMPL_DIR = ROOT / "docs" / "shots" / "impl"
OUT_DIR = ROOT / "docs" / "shots" / "diff" / "color"

BG = (247, 247, 250)
INK = (17, 18, 20)

# 任务页四卡：设计稿整组包围盒 / 实现整组包围盒（impl px）。
DESIGN_CARDS = (55, 470, 1115, 1120)
IMPL_CARDS = (23, 190, 438, 465)

# 12 主题色选色页 attachment_1797135034_0，与 color_gate.py THEME_TILES 一致。
THEME_FILE = "attachment_1797135034_0"
THEME_TILES = [
    ("theme-1 蓝", "#55A5F8", (105, 779, 380, 1054)),
    ("theme-2 紫", "#7E17ED", (453, 779, 716, 1054)),
    ("theme-3 品红", "#BC36E2", (795, 779, 1058, 1054)),
    ("theme-4 红", "#E0406A", (105, 1085, 380, 1348)),
    ("theme-5 珊瑚", "#EC6865", (453, 1085, 716, 1348)),
    ("theme-6 橙", "#EC8E43", (795, 1085, 1058, 1348)),
    ("theme-7 琥珀", "#F2BB4B", (105, 1385, 380, 1648)),
    ("theme-8 绿", "#78B855", (453, 1385, 716, 1648)),
    ("theme-9 黑", "#000000", (795, 1385, 1058, 1648)),
    ("theme-10 浅蓝", "#7FB5F2", (105, 1844, 380, 2107)),
    ("theme-11 靛", "#6B70F6", (453, 1844, 716, 2107)),
    ("theme-12 粉", "#E56196", (795, 1844, 1058, 2107)),
]


def load(path: Path) -> Image.Image:
    return Image.open(path).convert("RGB")


def fit(im: Image.Image, height: int) -> Image.Image:
    w = round(im.width * height / im.height)
    return im.resize((w, height), Image.LANCZOS)


def font(size: int) -> ImageFont.ImageFont:
    for path in (
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
    ):
        try:
            return ImageFont.truetype(path, size, index=0)
        except OSError:
            continue
    return ImageFont.load_default()


def make_cards():
    design = load(DESIGN_DIR / "attachment_1797139469_8").crop(DESIGN_CARDS)
    impl = load(IMPL_DIR / "tasks.png").crop(IMPL_CARDS)

    H = 640
    d = fit(design, H)
    i = fit(impl, H)
    pad = 40
    label_h = 56
    W = pad * 2 + d.width + 40 + i.width
    canvas = Image.new("RGB", (W, H + label_h + pad), BG)
    dr = ImageDraw.Draw(canvas)

    dr.text((pad, 16), "设计稿（颜色基准）", font=font(30), fill=INK)
    dr.text((pad + d.width + 40, 16), "实现（Paparazzi 截图）", font=font(30), fill=INK)

    canvas.paste(d, (pad, label_h))
    canvas.paste(i, (pad + d.width + 40, label_h))

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out = OUT_DIR / "cards_design_vs_impl.png"
    canvas.save(out)
    print(f"[diff] {out}")


def make_palette():
    sw, sh = 320, 190
    cols, rows = 3, 4
    pad = 40
    label_h = 64
    W = pad * 2 + cols * sw + (cols - 1) * 24
    H = pad * 2 + rows * (sh + label_h)
    canvas = Image.new("RGB", (W, H), BG)
    dr = ImageDraw.Draw(canvas)

    theme = load(DESIGN_DIR / THEME_FILE)
    for idx, (name, hexv, rect) in enumerate(THEME_TILES):
        col = idx % cols
        row = idx // cols
        x = pad + col * (sw + 24)
        y = pad + row * (sh + label_h)
        tile = theme.crop(rect).resize((sw, sh), Image.LANCZOS)
        canvas.paste(tile, (x, y))
        dr.text((x, y + sh + 12), f"{name}  {hexv}", font=font(26), fill=INK)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out = OUT_DIR / "palette_12.png"
    canvas.save(out)
    print(f"[diff] {out}")


if __name__ == "__main__":
    make_cards()
    make_palette()
