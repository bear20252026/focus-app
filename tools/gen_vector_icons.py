#!/usr/bin/env python3
"""把 Glyphs.kt 的 42 个自绘图标几何生成 res/drawable ic_*.xml Vector Drawable。

几何（pathData / 线宽 / 圆角帽接 / 透明度）逐条照抄 Glyphs.parts；颜色分三类：
  - None        运行时随调用方 tint（XML 内放占位黑，渲染层用 ColorFilter.tint 上色）
  - "white"     固定 #FFFFFFFF
  - "check"     固定 Tok.iconCheck #FFADADAD
  - "trash"     固定 Tok.trashFill #FFEE7B7B

混合图标（Tasks / Book）拆成两层：主层（动态 tint）+ `_fx` 固定层叠加。
本脚本只产出 XML 与映射清单；Kotlin 侧的 resId 映射见 Glyphs.kt。
"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DRAW = ROOT / "app" / "src" / "main" / "res" / "drawable"

PLACEHOLDER = "#FF000000"
COLORS = {
    None: PLACEHOLDER,
    "white": "#FFFFFFFF",
    "check": "#FFADADAD",
    "trash": "#FFEE7B7B",
}


def num(v: float) -> str:
    """照 Kotlin Float toString：3.0 -> '3'，4.6 -> '4.6'。"""
    s = f"{v:.10g}"
    return s


def circ(cx: float, cy: float, r: float) -> str:
    return (f"M{num(cx - r)} {num(cy)} a{num(r)} {num(r)} 0 1 0 {num(2 * r)} 0 "
            f"a{num(r)} {num(r)} 0 1 0 {num(-2 * r)} 0 Z")


def rrect(x: float, y: float, w: float, h: float, rx: float) -> str:
    r = min(rx, w / 2, h / 2)
    return (
        f"M{num(x + r)} {num(y)} H{num(x + w - r)} Q{num(x + w)} {num(y)} {num(x + w)} {num(y + r)} "
        f"V{num(y + h - r)} Q{num(x + w)} {num(y + h)} {num(x + w - r)} {num(y + h)} H{num(x + r)} "
        f"Q{num(x)} {num(y + h)} {num(x)} {num(y + h - r)} V{num(y + r)} "
        f"Q{num(x)} {num(y)} {num(x + r)} {num(y)} Z"
    )


# 部件：("fill", d, alpha, color) | ("stroke", d, width, alpha, color)
# d 可以是字面串，也可以是 ("circ", cx, cy, r) / ("rrect", x, y, w, h, rx)
def D(s):
    return ("raw", s)


def C(cx, cy, r):
    return ("circ", cx, cy, r)


def R(x, y, w, h, rx):
    return ("rrect", x, y, w, h, rx)


def dstr(d):
    if d[0] == "raw":
        return d[1]
    if d[0] == "circ":
        return circ(*d[1:])
    return rrect(*d[1:])


ICONS = {
    "User": [
        ("fill", C(12, 8, 4), 1.0, None),
        ("fill", D("M4 20c0-3.6 3.6-6 8-6s8 2.4 8 6v1H4z"), 1.0, None),
    ],
    "Grid": [
        ("fill", R(3, 3, 8, 8, 2), 1.0, None),
        ("fill", R(13, 3, 8, 8, 2), 0.45, None),
        ("fill", R(3, 13, 8, 8, 2), 0.45, None),
        ("fill", R(13, 13, 8, 8, 2), 1.0, None),
    ],
    "Bars": [
        ("fill", R(3, 13, 4.6, 8, 1.6), 1.0, None),
        ("fill", R(9.7, 9, 4.6, 12, 1.6), 1.0, None),
        ("fill", R(16.4, 4, 4.6, 17, 1.6), 1.0, None),
    ],
    "Lamp": [
        ("fill", D("M13.7 3.9a3 3 0 0 1 4.2 0l2.2 2.2a3 3 0 0 1 0 4.2l-2.3 2.3-6.4-6.4z"), 1.0, None),
        ("fill", D("M10.6 7.6 6.2 12a1 1 0 0 0 0 1.4l .7 .7 -1.4 1.4 1.4 1.4 1.4 -1.4 .7 .7a1 1 0 0 0 1.4 0l 4.4 -4.4z"), 0.75, None),
        ("fill", R(8, 20, 8, 2, 1), 1.0, None),
        ("fill", R(10.6, 17, 2.8, 3.2, 0.6), 0.6, None),
    ],
    "Coffee": [
        ("fill", D("M3 8h12v6.5A4.5 4.5 0 0 1 10.5 19h-3A4.5 4.5 0 0 1 3 14.5z"), 1.0, None),
        ("fill", D("M16 9h2.2a2.8 2.8 0 0 1 0 5.6H16V9z"), 0.6, None),
        ("fill", D("M6 21h10v1.4H6zM8 5.4c .9 -.9 .9 -1.6 0 -2.4l 1 -1c1.5 1.4 1.5 3 0 4.4zM12.4 5.4c .9 -.9 .9 -1.6 0 -2.4l 1 -1c1.5 1.4 1.5 3 0 4.4z"), 0.75, None),
    ],
    "Calendar": [
        ("stroke", R(3, 5, 18, 16, 4), 2.0, 1.0, None),
        ("stroke", D("M8 3v4M16 3v4M3 10h18"), 2.0, 1.0, None),
    ],
    "Share": [
        ("stroke", D("M12 15V3M8 7l4-4 4 4"), 2.0, 1.0, None),
        ("stroke", D("M5 13v6a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-6"), 2.0, 1.0, None),
    ],
    "Plus": [("stroke", D("M12 5v14M5 12h14"), 2.4, 1.0, None)],
    "Dots": [
        ("fill", C(5, 12, 1.8), 1.0, None),
        ("fill", C(12, 12, 1.8), 1.0, None),
        ("fill", C(19, 12, 1.8), 1.0, None),
    ],
    "Tray": [
        ("fill", D("M5 13.3 H10.1 A2.25 2.25 0 0 0 13.9 13.3 H19 V17.5 Q19 20.2 16.3 20.2 H7.7 Q5 20.2 5 17.5 Z"), 1.0, None),
        ("stroke", D("M9.1 9 L14.9 9 L19 13.3 L5 13.3 Z"), 1.7, 1.0, None),
        ("fill", R(7.8, 10.3, 6.4, 0.95, 0.45), 1.0, None),
        ("fill", R(7.4, 11.9, 7.2, 0.95, 0.45), 1.0, None),
    ],
    "CalDots": [
        ("stroke", R(3.6, 5.4, 16.8, 15, 4.4), 1.9, 1.0, None),
        ("fill", C(10.7, 9.7, 1.05), 1.0, None),
        ("fill", C(13.3, 9.7, 1.05), 1.0, None),
        ("fill", C(16.1, 9.7, 1.05), 1.0, None),
        ("fill", C(7.9, 12.5, 1.05), 1.0, None),
        ("fill", C(10.7, 12.5, 1.05), 1.0, None),
        ("fill", C(13.3, 12.5, 1.05), 1.0, None),
        ("fill", C(16.1, 12.5, 1.05), 1.0, None),
        ("fill", C(7.9, 15.3, 1.05), 1.0, None),
        ("fill", C(10.7, 15.3, 1.05), 1.0, None),
        ("fill", C(13.3, 15.3, 1.05), 1.0, None),
    ],
    "CheckCircle": [
        ("fill", C(12, 12, 9.4), 1.0, "white"),
        ("stroke", D("M7.8 12.2l2.9 2.9 5.5-5.8"), 2.4, 1.0, "check"),
    ],
    "Check": [("stroke", D("M4 12.5l5.5 5.5L20 6.5"), 3.0, 1.0, None)],
    "Trash": [
        ("stroke", D("M4 7h16M9 7V5h6v2M6.5 7l1 12.2h9L17.5 7"), 2.0, 1.0, None),
        ("stroke", D("M10 11v5M14 11v5"), 2.0, 1.0, None),
    ],
    "TrashFill": [
        ("fill", D("M4 7h16v1.4H4zM9 4h6a1 1 0 0 1 1 1v2H8V5a1 1 0 0 1 1-1z"), 1.0, "trash"),
        ("fill", D("M6.4 9.4h11.2l-1 10.1a1.6 1.6 0 0 1-1.6 1.5H9a1.6 1.6 0 0 1-1.6-1.5z"), 1.0, "trash"),
    ],
    "Prev": [("stroke", D("M15 5l-7 7 7 7"), 2.4, 1.0, None)],
    "Next": [("stroke", D("M9 5l7 7-7 7"), 2.4, 1.0, None)],
    "Play": [("fill", D("M7 4.5v15l13-7.5z"), 1.0, None)],
    "Pause": [
        ("fill", R(6, 4, 4.4, 16, 1.4), 1.0, None),
        ("fill", R(13.6, 4, 4.4, 16, 1.4), 1.0, None),
    ],
    "Search": [
        ("stroke", C(11, 11, 7), 2.2, 1.0, None),
        ("stroke", D("M16.5 16.5l4 4"), 2.2, 1.0, None),
    ],
    "X": [("stroke", D("M6 6l12 12M18 6 6 18"), 2.4, 1.0, None)],
    "XCircle": [("stroke", D("M6 6l12 12M18 6 6 18"), 2.0, 1.0, None)],
    "Home": [("fill", D("M4 10.6 12 4l8 6.6V20a1 1 0 0 1-1 1h-4.6v-6h-4.8v6H5a1 1 0 0 1-1-1z"), 1.0, None)],
    # Tasks：主层动态（圆 + 三条横线），固定层白色对勾叠加。
    "Tasks": {
        "main": [
            ("fill", C(7, 7.2, 4.5), 1.0, None),
            ("stroke", D("M13.2 6.4h6.4"), 1.8, 1.0, None),
            ("stroke", D("M13.2 11.8h6.4"), 1.8, 1.0, None),
            ("stroke", D("M3.5 16.8h17"), 1.8, 1.0, None),
            ("stroke", D("M3.5 21.2h17"), 1.8, 1.0, None),
        ],
        "fx": [
            ("stroke", D("M4.6 7.4l1.7 1.7 3.1-3.3"), 1.6, 1.0, "white"),
        ],
    },
    "Sort": [("stroke", D("M8 4v16M8 4 5 7M8 4l3 3M16 20V4M16 20l3-3M16 20l-3-3"), 2.0, 1.0, None)],
    "Pie": [
        ("fill", D("M12 2a10 10 0 1 0 10 10h-9.4z"), 1.0, None),
        ("fill", D("M13.6 2.2V11H22a10 10 0 0 0-8.4-8.8z"), 0.55, None),
    ],
    "Clock": [
        ("stroke", C(12, 12, 9), 2.2, 1.0, None),
        ("stroke", D("M12 7.5V12l3.2 2"), 2.2, 1.0, None),
    ],
    # Book：主层动态（左右书页），固定层白色页线叠加。
    "Book": {
        "main": [
            ("fill", D("M3 6.5A2.5 2.5 0 0 1 5.5 4H11v16H5.5A2.5 2.5 0 0 1 3 17.5z"), 1.0, None),
            ("fill", D("M21 6.5A2.5 2.5 0 0 0 18.5 4H13v16h5.5a2.5 2.5 0 0 0 2.5-2.5z"), 0.45, None),
        ],
        "fx": [
            ("stroke", D("M5.6 6.4h4M5.6 9.4h4M14.4 6.4h4M14.4 9.4h4"), 1.1, 0.9, "white"),
        ],
    },
    "Hourglass": [("stroke", D("M7 3h10M7 21h10M8 3v3.6c 0 1.4 .7 2.4 2 3.4l 4 4c 1.3 1 2 2 2 3.4V21M16 3v3.6c0 1.4-.7 2.4-2 3.4l-4 4c-1.3 1-2 2-2 3.4V21"), 2.0, 1.0, None)],
    "Bell": [
        ("fill", D("M12 3a6 6 0 0 0-6 6v4l-2 4h16l-2-4V9a6 6 0 0 0-6-6z"), 1.0, None),
        ("fill", D("M9.6 19a2.6 2.6 0 0 0 4.8 0z"), 1.0, None),
    ],
    "Speaker": [
        ("fill", D("M4 9.5h3.4L13 5v14L7.4 14.5H4z"), 1.0, None),
        ("stroke", D("M16.4 8.4a5 5 0 0 1 0 7.2M19 5.8a9 9 0 0 1 0 12.4"), 2.0, 1.0, None),
    ],
    "Sun": [
        ("fill", C(12, 12, 4.6), 1.0, None),
        ("stroke", D("M12 2v2.4M12 19.6V22M2 12h2.4M19.6 12H22M4.9 4.9l1.7 1.7M17.4 17.4l1.7 1.7M19.1 4.9l-1.7 1.7M6.6 17.4l-1.7 1.7"), 1.8, 1.0, None),
    ],
    "Realtime": [
        ("fill", D("M12 3a9 9 0 1 0 9 9h-2.2A6.8 6.8 0 1 1 12 5.2z"), 1.0, None),
        ("stroke", D("M12 8v5h4"), 2.0, 1.0, None),
    ],
    "Alarm": [
        ("stroke", C(12, 13, 7), 2.0, 1.0, None),
        ("stroke", D("M12 10v3.4l2.2 1.4M5 3.6 2.6 6M19 3.6 21.4 6"), 2.0, 1.0, None),
    ],
    "Lock": [
        ("fill", R(4, 10, 16, 11, 3), 1.0, None),
        ("stroke", D("M8 10V7.5a4 4 0 0 1 8 0V10"), 2.0, 1.0, None),
    ],
    "Access": [
        ("fill", C(12, 4.6, 2.4), 1.0, None),
        ("fill", D("M4 9.6h16v2.2H4zM10.9 9.6h2.2v6l3 5.4h-2.6L11 16.6 8.5 21H5.9l3.8-6.2z"), 1.0, None),
    ],
    "Heart": [("fill", D("M12 21s-8-5-8-10.5A4.5 4.5 0 0 1 12 7a4.5 4.5 0 0 1 8 3.5C20 16 12 21 12 21z"), 1.0, None)],
    "Star": [("fill", D("M12 3l 2.8 5.8 6.2 .9 -4.5 4.4 1 6.3L12 17.5 6.5 20.4l 1 -6.3L3 9.7l 6.2 -.9z"), 1.0, None)],
    "Cloud": [("fill", D("M7 18h10.5a3.5 3.5 0 0 0 .3-7 5.5 5.5 0 0 0-10.6-1A4 4 0 0 0 7 18z"), 1.0, None)],
    "Bulb": [
        ("fill", D("M9 15.5a6.5 6.5 0 1 1 6 0V18H9z"), 1.0, None),
        ("fill", D("M9.5 20h5v1.4h-5z"), 1.0, None),
    ],
    "Inbox": [
        ("fill", D("M4 8a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v6h-4.4l-1.3 2h-4.6l-1.3-2H4z"), 0.55, None),
        ("fill", D("M4 14h4.6l1.3 2h4.2l1.3-2H20v3a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3z"), 1.0, None),
    ],
    "Mic": [
        ("fill", R(9, 2.5, 6, 11, 3), 1.0, None),
        ("stroke", D("M5.5 11.5a6.5 6.5 0 0 0 13 0"), 2.0, 1.0, None),
        ("stroke", D("M12 18v3.5"), 2.0, 1.0, None),
    ],
}

SNAKE = {
    "User": "user", "Grid": "grid", "Bars": "bars", "Lamp": "lamp", "Coffee": "coffee",
    "Calendar": "calendar", "Share": "share", "Plus": "plus", "Dots": "dots", "Tray": "tray",
    "CalDots": "cal_dots", "CheckCircle": "check_circle", "Check": "check", "Trash": "trash",
    "TrashFill": "trash_fill", "Prev": "prev", "Next": "next", "Play": "play", "Pause": "pause",
    "Search": "search", "X": "x", "XCircle": "x_circle", "Home": "home", "Tasks": "tasks",
    "Sort": "sort", "Pie": "pie", "Clock": "clock", "Book": "book", "Hourglass": "hourglass",
    "Bell": "bell", "Speaker": "speaker", "Sun": "sun", "Realtime": "realtime", "Alarm": "alarm",
    "Lock": "lock", "Access": "access", "Heart": "heart", "Star": "star", "Cloud": "cloud",
    "Bulb": "bulb", "Inbox": "inbox", "Mic": "mic",
}


def part_xml(part, indent="        "):
    kind = part[0]
    if kind == "fill":
        _, d, alpha, color = part
        attrs = [f'android:pathData="{dstr(d)}"', f'android:fillColor="{COLORS[color]}"']
        if alpha != 1.0:
            attrs.append(f'android:fillAlpha="{alpha:g}"')
        return f'{indent}<path {" ".join(attrs)}/>'
    _, d, width, alpha, color = part
    attrs = [
        f'android:pathData="{dstr(d)}"',
        f'android:strokeColor="{COLORS[color]}"',
        f'android:strokeWidth="{num(width)}"',
        'android:strokeLineCap="round"',
        'android:strokeLineJoin="round"',
    ]
    if alpha != 1.0:
        attrs.append(f'android:strokeAlpha="{alpha:g}"')
    return f'{indent}<path {" ".join(attrs)}/>'


VECTOR_HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n'
               '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
               '    android:width="24dp" android:height="24dp"\n'
               '    android:viewportWidth="24" android:viewportHeight="24">\n')
VECTOR_TAIL = "</vector>\n"


def write_vector(name, parts, suffix=""):
    fname = f"ic_{SNAKE[name]}{suffix}.xml"
    body = "\n".join(part_xml(p) for p in parts)
    (DRAW / fname).write_text(VECTOR_HEAD + body + "\n" + VECTOR_TAIL, encoding="utf-8")
    return fname


def main():
    DRAW.mkdir(parents=True, exist_ok=True)
    mapping = {}
    for name, spec in ICONS.items():
        if isinstance(spec, dict):
            main_f = write_vector(name, spec["main"])
            fx_f = write_vector(name, spec["fx"], suffix="_fx")
            mapping[name] = {"layers": [main_f, fx_f], "kind": "mixed"}
        else:
            fixed = all(p[-1] is not None for p in spec)
            f = write_vector(name, spec)
            mapping[name] = {"layers": [f], "kind": "fixed" if fixed else "dynamic"}
    (ROOT / "tools" / "icon_vector_map.json").write_text(
        json.dumps(mapping, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"generated {len(mapping)} icons -> {DRAW}")


if __name__ == "__main__":
    main()
