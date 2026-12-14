#!/usr/bin/env python3
"""把原型图与实现图并排拼成一张对照图（左原型 / 右实现），便于人眼与模型直接验收。

- 默认配对 `<name>.png`（首屏单帧）；`--full` 配对 `<name>_full.png`（整页长图）。
- 两侧按高度等比缩放（不拉伸变形）；高度不一致时短边底部补背景色，不裁切。
"""
import os
import sys
from PIL import Image, ImageDraw


def build(name, proto_dir="docs/shots/proto", impl_dir="docs/shots/impl",
          out_dir="docs/shots/diff", full=False):
    suffix = "_full" if full else ""
    p = os.path.join(proto_dir, name + suffix + ".png")
    i = os.path.join(impl_dir, name + suffix + ".png")
    if not os.path.exists(i):
        print(f"MISS {name}: proto={os.path.exists(p)} impl=False")
        return None
    b = Image.open(i).convert("RGB")
    if os.path.exists(p):
        a = Image.open(p).convert("RGB")
    else:
        # 原型缺屏（如活动扩展子页）：左侧留占位灰板，标注 NO PROTOTYPE。
        a = Image.new("RGB", (b.width, b.height), (231, 233, 237))
        ImageDraw.Draw(a).text((24, 16), "NO PROTOTYPE", fill=(30, 34, 40))
    h = max(a.height, b.height)
    # 按高度等比缩放：宽度随高度比例收缩，绝不拉伸变形。
    if a.height != h:
        a = a.resize((int(a.width * h / a.height), h))
    if b.height != h:
        b = b.resize((int(b.width * h / b.height), h))
    gap, top = 24, 46
    canvas = Image.new("RGB", (a.width + b.width + gap * 3, h + top + 24), (231, 233, 237))
    canvas.paste(a, (gap, top))
    canvas.paste(b, (gap * 2 + a.width, top))
    d = ImageDraw.Draw(canvas)
    d.text((gap, 16), "PROTOTYPE", fill=(30, 34, 40))
    d.text((gap * 2 + a.width, 16), "IMPLEMENTATION", fill=(30, 34, 40))
    os.makedirs(out_dir, exist_ok=True)
    out = os.path.join(out_dir, name + suffix + ".png")
    canvas.save(out)
    print("OK", out, f"{a.width}x{a.height} vs {b.width}x{b.height}")
    return out


if __name__ == "__main__":
    args = sys.argv[1:]
    full = "--full" in args
    args = [a for a in args if a != "--full"]
    if args:
        names = args
    else:
        ext = "_full.png" if full else ".png"
        names = [f[:-len(ext)] for f in sorted(os.listdir("docs/shots/proto")) if f.endswith(ext)]
    for n in names:
        build(n, full=full)
