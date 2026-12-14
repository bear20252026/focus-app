#!/usr/bin/env python3
"""改造前（手拼 path）vs 改造后（Vector Drawable）图标逐格对照 + 差异高亮。

输入：
  - 改前接触表：.tmp-vec/baseline/icons-impl-old.png（改造前 Paparazzi 出图快照）
  - 改后接触表：docs/shots/impl/icons-impl.png（本次 ShotsIcons 重跑产出）

产出：
  - docs/shots/diff/icons-contact-vector.png：6 列网格，每格左旧右新，异或墨迹标红
  - docs/shots/diff/icons-zoom-vector.png：Star / Tray / CheckCircle 三倍局部放大对照
  - 逐格错配率打印到 stdout，供 ICON_VECTOR.md 引用。
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OLD = ROOT / ".tmp-vec" / "baseline" / "icons-impl-old.png"
NEW = ROOT / "docs" / "shots" / "impl" / "icons-impl.png"
DIFF = ROOT / "docs" / "shots" / "diff"
COLS = 6
N = 41
ZOOM = 3
ZOOM_ICONS = ["Star", "Tray", "CheckCircle"]

NAMES = [
    "User", "Grid", "Bars", "Lamp", "Coffee", "Calendar", "Share", "Plus", "Dots",
    "Tray", "CalDots", "CheckCircle", "Check", "Trash", "TrashFill", "Prev", "Next",
    "Play", "Pause", "Search", "X", "XCircle", "Home", "Tasks", "Sort", "Pie",
    "Clock", "Book", "Hourglass", "Bell", "Speaker", "Sun", "Realtime", "Alarm",
    "Lock", "Access", "Heart", "Star", "Cloud", "Bulb", "Inbox",
]


def ink_mask(im: Image.Image) -> np.ndarray:
    a = np.asarray(im.convert("RGB")).astype(int)
    return (a.sum(2) < 720)


def slice_cells(img: Image.Image, cols: int, n: int):
    mask = ink_mask(img)
    ys, xs = np.where(mask)
    if len(xs) == 0:
        return [img.crop((0, 0, 1, 1)) for _ in range(n)]
    gx0, gy0, gx1, gy1 = xs.min(), ys.min(), xs.max() + 1, ys.max() + 1
    rows = (n + cols - 1) // cols
    cw, ch = (gx1 - gx0) / cols, (gy1 - gy0) / rows
    cells = []
    for i in range(n):
        r, c = divmod(i, cols)
        x0 = round(gx0 + c * cw)
        x1 = round(gx0 + (c + 1) * cw)
        y0 = round(gy0 + r * ch)
        y1 = round(gy0 + r * ch + ch * 0.72)
        cells.append(img.crop((x0, y0, x1, y1)))
    return cells


def main():
    if not OLD.exists():
        print(f"[diff] 缺少改前快照 {OLD}（请先保留改造前 icons-impl.png）", file=sys.stderr)
        return 2
    old = Image.open(OLD).convert("RGB")
    new = Image.open(NEW).convert("RGB")
    oc, nc = slice_cells(old, COLS, N), slice_cells(new, COLS, N)

    # 统一每格尺寸（旧/新同尺寸，兜底取最大）
    cw = max(c.width for c in nc)
    ch = max(c.height for c in nc)
    pad, gap, label_h = 10, 8, 16
    grid_w = COLS * (2 * cw + gap) + pad * 2
    rows = (N + COLS - 1) // COLS
    grid_h = rows * (ch + label_h + gap) + pad
    canvas = Image.new("RGB", (grid_w, grid_h), (246, 247, 249))
    dr = ImageDraw.Draw(canvas)

    mismatch = {}
    for i, name in enumerate(NAMES):
        o, n = oc[i].resize((cw, ch)), nc[i].resize((cw, ch))
        mo, mn = ink_mask(o), ink_mask(n)
        xor = np.logical_xor(mo, mn)
        mismatch[name] = xor.sum() / (cw * ch)
        # 右半（新）把异或墨迹标红
        n_arr = np.asarray(n).copy()
        n_arr[xor] = [255, 60, 60]
        n_marked = Image.fromarray(n_arr)
        r, c = divmod(i, COLS)
        x = pad + c * (2 * cw + gap)
        y = pad + r * (ch + label_h + gap)
        canvas.paste(o, (x, y))
        canvas.paste(n_marked, (x + cw, y))
        dr.text((x, y + ch + 2), name, fill=(20, 20, 20))

    DIFF.mkdir(parents=True, exist_ok=True)
    out = DIFF / "icons-contact-vector.png"
    canvas.save(out)
    print(f"[diff] 写出 {out}")

    # 三倍放大对照：旧 | 新
    zoom_rows = []
    for name in ZOOM_ICONS:
        i = NAMES.index(name)
        o, n = oc[i], nc[i]
        w, h = o.size
        o3 = o.resize((w * ZOOM, h * ZOOM), Image.LANCZOS)
        n3 = n.resize((w * ZOOM, h * ZOOM), Image.LANCZOS)
        zoom_rows.append((name, o3, n3))

    zw = pad * 2 + max(o.width for _, o, _ in zoom_rows) * 2 + gap
    zh = label_h + len(zoom_rows) * (max(o.height for _, o, _ in zoom_rows) + pad) + pad
    zc = Image.new("RGB", (zw, zh), (246, 247, 249))
    zd = ImageDraw.Draw(zc)
    y = pad
    for name, o3, n3 in zoom_rows:
        zd.text((pad, y - 2), f"{name} - OLD(hand-path) / NEW(vector drawable) @{ZOOM}x", fill=(20, 20, 20))
        zc.paste(o3, (pad, y + label_h))
        zc.paste(n3, (pad + o3.width + gap, y + label_h))
        y += label_h + o3.height + pad
    zout = DIFF / "icons-zoom-vector.png"
    zc.save(zout)
    print(f"[diff] 写出 {zout}")

    print("-" * 60)
    for name in NAMES:
        print(f"{name:12s} 错配率={mismatch[name]:.4f}")
    worst = max(mismatch.items(), key=lambda kv: kv[1])
    print(f"[diff] 最大单格错配：{worst[0]} {worst[1]:.4f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
