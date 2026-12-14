#!/usr/bin/env python3
"""设计稿 vs 实现 的**局部放大**并排图（不是整屏缩略）。

两边按同一个 dp 坐标裁同一块，再统一放大到同一高度并排；左侧标「设计稿」，右侧「实现」。

用法:
  python3 tools/crop_pair.py \
      --design /path/design.png --impl /path/impl.png \
      --dp 16,400,358,90 --out docs/shots/diff/task-del-row.png [--zoom 3.0]

说明:
  - 两个图都按「宽 = 390dp」推比例尺（design 1170 → 3.0 px/dp；impl 462 → 1.185 px/dp）。
  - 高度不同（impl 整页长图更高）不影响横向比例尺。
"""
import argparse
from PIL import Image, ImageDraw

BG = (246, 247, 249)
LABEL_H = 34


def crop_dp(img: Image.Image, dp, css_width=390.0):
    x, y, w, h = dp
    s = img.width / css_width
    box = (int(round(x * s)), int(round(y * s)),
           int(round((x + w) * s)), int(round((y + h) * s)))
    box = (max(0, box[0]), max(0, box[1]), min(img.width, box[2]), min(img.height, box[3]))
    return img.crop(box)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--design", required=True)
    ap.add_argument("--impl", required=True)
    ap.add_argument("--dp", required=True, help="x,y,w,h in dp")
    ap.add_argument("--out", required=True)
    ap.add_argument("--zoom", type=float, default=3.0, help="输出放大倍数（相对 dp）")
    ap.add_argument("--design-width", type=float, default=390.0, help="设计稿画布宽（dp）")
    ap.add_argument("--impl-width", type=float, default=390.0, help="实现图对应画布宽（dp）")
    a = ap.parse_args()

    dp = tuple(float(v) for v in a.dp.split(","))
    left = crop_dp(Image.open(a.design).convert("RGB"), dp, a.design_width)
    right = crop_dp(Image.open(a.impl).convert("RGB"), dp, a.impl_width)

    target_h = int(round(dp[3] * a.zoom))
    def fit(im):
        w = max(1, int(round(im.width * target_h / im.height)))
        return im.resize((w, target_h), Image.LANCZOS)

    left, right = fit(left), fit(right)
    pad, gap = 14, 18
    W = pad * 2 + left.width + gap + right.width
    H = LABEL_H + target_h + pad
    out = Image.new("RGB", (W, H), BG)
    out.paste(left, (pad, LABEL_H))
    out.paste(right, (pad + left.width + gap, LABEL_H))

    d = ImageDraw.Draw(out)
    d.text((pad, 10), "DESIGN", fill=(20, 20, 20))
    d.text((pad + left.width + gap, 10), "IMPL", fill=(20, 20, 20))
    out.save(a.out)
    print(f"OK {a.out} {out.width}x{out.height} (dp {dp})")


if __name__ == "__main__":
    main()
