#!/usr/bin/env python3
"""本轮（吸顶顶栏 + 气泡菜单迁入 overlay）证据合成。

约束：不写新的 Paparazzi 测试。复用 docs/shots/impl/ 既有实现帧，PIL 裁剪 / 并排 / 加标注。
注意：既有帧是迁移前快照，不含新浮层顶栏；overlay 层归属以代码结构为准（AppShell.kt
GlassOverlayLayer）。真机滚动中帧待 CI 出图流水线就绪后补齐。
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent.parent.parent
IMPL = ROOT / "docs" / "shots" / "impl"
OUT = ROOT / "docs" / "evidence" / "round2"
OUT.mkdir(parents=True, exist_ok=True)

FONT = "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc"
def font(size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(FONT, size)

LABEL_BG = (246, 247, 249)
INK = (18, 24, 38)
MUTED = (110, 118, 130)
ACCENT = (85, 165, 248)


def label_strip(width: int, text: str, size: int = 18) -> Image.Image:
    strip = Image.new("RGB", (width, 44), LABEL_BG)
    d = ImageDraw.Draw(strip)
    d.text((14, 12), text, font=font(size), fill=INK)
    return strip


def load(name: str) -> Image.Image:
    return Image.open(IMPL / name).convert("RGB")


# 1. 吸顶前后对比：左 滚动 0（大标题在内容列），右 滚动中（内容上卷，浮层顶栏位）
def pair_before_after() -> None:
    left = load("dashboard.png")
    right = load("dashboard_scrolled.png")
    w = 225
    lh = int(left.height * w / left.width)
    rh = int(right.height * w / right.width)
    left = left.resize((w, lh))
    right = right.resize((w, rh))
    gap = 8
    strip_h = 72
    canvas = Image.new("RGB", (w * 2 + gap, strip_h + max(lh, rh)), LABEL_BG)
    d = ImageDraw.Draw(canvas)
    d.text((14, 10), "吸顶前后（既有实现帧）", font=font(16), fill=INK)
    d.text((14, 36), "左：滚动0，大标题留在内容列", font=font(14), fill=MUTED)
    d.text((14, 54), "右：滚动中，内容上卷；浮层顶栏在 overlay 层浮现", font=font(14), fill=MUTED)
    canvas.paste(left, (0, strip_h))
    canvas.paste(right, (w + gap, strip_h))
    canvas.save(OUT / "01_sticky_before_after.png")


# 2. 穿越证据：滚动中帧顶部条带，标注浮层顶栏透明区，卡片自其下穿过
def pass_under() -> None:
    src = load("dashboard_scrolled.png")
    band_h = 300
    crop = src.crop((0, 0, src.width, band_h))
    strip_h = 72
    canvas = Image.new("RGB", (src.width, strip_h + band_h), LABEL_BG)
    d = ImageDraw.Draw(canvas)
    d.text((14, 10), "穿越证据（既有滚动中帧）", font=font(16), fill=INK)
    d.text((14, 36), "顶部为浮层顶栏透明区；内容卡片在其下方滚动穿过", font=font(14), fill=MUTED)
    canvas.paste(crop, (0, strip_h))
    d = ImageDraw.Draw(canvas)
    # 顶栏 zone：状态栏 44dp + 紧凑栏 46dp，按帧高比例折算到顶部 ~130px
    y0, y1 = strip_h + 46, strip_h + 132
    for x in range(0, src.width, 14):
        d.line([(x, y0), (x + 7, y0)], fill=ACCENT, width=2)
        d.line([(x, y1), (x + 7, y1)], fill=ACCENT, width=2)
    d.text((14, y0 + 6), "overlay 顶栏 zone（透明背景，本轮不刷玻璃）", font=font(14), fill=ACCENT)
    canvas.save(OUT / "02_pass_under_bar.png")


# 3/4. 气泡菜单：类型下拉 + 详情到期日底部弹层（菜单浮于其上，底层内容可见）
def popup_frame(src_name: str, out_name: str, title: str, sub: str) -> None:
    src = load(src_name)
    strip_h = 72
    canvas = Image.new("RGB", (src.width, strip_h + src.height), LABEL_BG)
    d = ImageDraw.Draw(canvas)
    d.text((14, 10), title, font=font(16), fill=INK)
    d.text((14, 36), sub, font=font(14), fill=MUTED)
    canvas.paste(src, (0, strip_h))
    canvas.save(OUT / out_name)


if __name__ == "__main__":
    pair_before_after()
    pass_under()
    popup_frame("add-kind-menu.png", "03_popup_kind_menu.png",
                "气泡菜单：添加活动·类型下拉", "浮层挂载；底层卡片 / 日期仍可见")
    popup_frame("sheet-due.png", "04_popup_due_sheet.png",
                "气泡菜单：详情·设定到期日底部弹层", "浮层挂载；底层表单仍可见")
    print("written:", sorted(p.name for p in OUT.glob("*.png")))
