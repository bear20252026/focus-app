#!/usr/bin/env python3
"""生成三套 Adaptive Launcher 图标（R30 G 线）。

产物：
  - drawable/ic_launcher_bg_{1,2,3}.xml   背景满幅纯色矢量
  - drawable/ic_launcher_fg_{1,2,3}.xml   前景矢量标记
  - drawable/ic_launcher_mono_{1,2,3}.xml 单色（白）剪影，供主题化图标
  - mipmap-anydpi-v26/ic_launcher_{1,2,3}.xml / _round  adaptive-icon 三层引用

三套设计：
  1. timer-ring / aperture（计时圆环）
  2. editorial monogram（F 字标）
  3. desk-lamp / light-beam（台灯 + 光束，避免被读成麦克风）

API<26 仍复用各密度桶内的整图位图 PNG 兜底；本脚本不再依赖 cairosvg / 静态 TTF。
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DRAW = ROOT / "app" / "src" / "main" / "res" / "drawable"
MIPMAP_ANY = ROOT / "app" / "src" / "main" / "res" / "mipmap-anydpi-v26"

# 108×108 自适应画布，安全区中心 66dp。
BG = {
    1: "#27324A",  # 深板蓝
    2: "#F2F2F7",  # 浅底
    3: "#1C1C1E",  # 暗卡
}

BG_VECTOR = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0 0h108v108H0z" android:fillColor="{bg}"/>
</vector>
"""

ADAPTIVE = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_bg_{n}"/>
    <foreground android:drawable="@drawable/ic_launcher_fg_{n}"/>
    <monochrome android:drawable="@drawable/ic_launcher_mono_{n}"/>
</adaptive-icon>
"""

# 三套前景 / 单色剪影几何（path 字符串照提交产物对齐）。
FG_PATHS = {
    1: [
        ('stroke', 'M27 54 a27 27 0 1 0 54 0 a27 27 0 1 0 -54 0 Z', '#FFFFFFFF', 7),
        ('stroke', 'M54 54 L54 39', '#FFFFFFFF', 6),
        ('stroke', 'M54 54 L64 59', '#FFFFFFFF', 6),
        ('fill', 'M51 54 a3 3 0 1 0 6 0 a3 3 0 1 0 -6 0 Z', '#FFFFFFFF', None),
    ],
    2: [
        ('fill', 'M43 33 L53 33 L53 75 L43 75 Z', '#1C1C1E', None),
        ('fill', 'M43 33 L69 33 L69 43 L43 43 Z', '#1C1C1E', None),
        ('fill', 'M43 53 L61 53 L61 61 L43 61 Z', '#1C1C1E', None),
    ],
    3: [
        ('fill', 'M44 50 L64 50 L68 70 L40 70 Z', '#55A5F8', None),
        ('fill', 'M38 34 L70 34 L64 50 L44 50 Z', '#FFFFFFFF', None),
        ('stroke', 'M54 50 L54 74', '#FFFFFFFF', 6),
        ('stroke', 'M42 74 L66 74', '#FFFFFFFF', 6),
    ],
}

# 单色剪影：前景去彩色（台灯光束并入白），供主题化 launcher。
MONO_PATHS = {
    1: FG_PATHS[1],
    2: FG_PATHS[2],
    3: [
        ('fill', 'M38 34 L70 34 L64 50 L44 50 Z', '#FFFFFFFF', None),
        ('stroke', 'M54 50 L54 74', '#FFFFFFFF', 6),
        ('stroke', 'M42 74 L66 74', '#FFFFFFFF', 6),
    ],
}


def vector_xml(paths):
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="108dp" android:height="108dp"',
        '    android:viewportWidth="108" android:viewportHeight="108">',
    ]
    for kind, d, color, width in paths:
        if kind == 'fill':
            lines.append(f'    <path android:pathData="{d}" android:fillColor="{color}"/>')
        else:
            lines.append(
                f'    <path android:pathData="{d}" android:strokeColor="{color}" '
                f'android:strokeWidth="{width}" android:strokeLineCap="round" '
                f'android:strokeLineJoin="round"/>'
            )
    lines.append('</vector>')
    return "\n".join(lines) + "\n"


def main():
    DRAW.mkdir(parents=True, exist_ok=True)
    MIPMAP_ANY.mkdir(parents=True, exist_ok=True)
    for n in (1, 2, 3):
        (DRAW / f"ic_launcher_bg_{n}.xml").write_text(
            BG_VECTOR.format(bg=BG[n]), encoding="utf-8")
        (DRAW / f"ic_launcher_fg_{n}.xml").write_text(
            vector_xml(FG_PATHS[n]), encoding="utf-8")
        (DRAW / f"ic_launcher_mono_{n}.xml").write_text(
            vector_xml(MONO_PATHS[n]), encoding="utf-8")
        for stem in (f"ic_launcher_{n}", f"ic_launcher_{n}_round"):
            (MIPMAP_ANY / f"{stem}.xml").write_text(
                ADAPTIVE.format(n=n), encoding="utf-8")
    print("generated 3 adaptive launcher icon sets ->", MIPMAP_ANY)


if __name__ == "__main__":
    main()
