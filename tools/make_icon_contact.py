#!/usr/bin/env python3
"""把原型侧与 Compose 侧图标接触表并排拼成 docs/shots/diff/icons-contact.png。"""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
DIFF = ROOT / "docs" / "shots" / "diff"
IMPL = ROOT / "docs" / "shots" / "impl" / "icons-impl.png"
PROTO = DIFF / "icons-proto.png"
OUT = DIFF / "icons-contact.png"


def main():
    if not PROTO.exists():
        raise SystemExit(f"缺少原型图: {PROTO}（先跑 python3 tools/proto_icons.py）")
    if not IMPL.exists():
        raise SystemExit(f"缺少实现图: {IMPL}（先跑 tools/shot.sh --tests com.focus.app.shot.ShotsFoundation）")
    a, b = Image.open(PROTO).convert("RGB"), Image.open(IMPL).convert("RGB")
    h = max(a.height, b.height)
    if a.height != h:
        a = a.resize((int(a.width * h / a.height), h))
    if b.height != h:
        b = b.resize((int(b.width * h / b.height), h))
    gap, top = 24, 40
    canvas = Image.new("RGB", (a.width + b.width + gap * 3, h + top + 24), (231, 233, 237))
    canvas.paste(a, (gap, top))
    canvas.paste(b, (gap * 2 + a.width, top))
    d = ImageDraw.Draw(canvas)
    d.text((gap, 14), "PROTOTYPE (const I)", fill=(30, 34, 40))
    d.text((gap * 2 + a.width, 14), "IMPLEMENTATION (Ico.*)", fill=(30, 34, 40))
    canvas.save(OUT)
    print("OK", OUT, f"{a.width}x{a.height} vs {b.width}x{b.height}")


if __name__ == "__main__":
    main()
