#!/usr/bin/env python3
"""
渲染原型 const I 的 41 个 SVG 为 6 列接触表，供与 Compose 侧 icons-impl.png 并排比对。
输出：docs/shots/diff/icons-proto.png
用法：python3 tools/proto_icons.py
"""
import re
from pathlib import Path

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
HTML_SRC = ROOT.parent / "focus-app.html"
OUT = ROOT / "docs" / "shots" / "diff" / "icons-proto.png"
OUT.parent.mkdir(parents=True, exist_ok=True)

# 顺序与 app/src/test/java/com/focus/app/shot/Shots_Foundation.kt 的 entries 一致。
# (原型 const I 键, Kotlin 名称)
ORDER = [
    ("user", "User"), ("grid", "Grid"), ("bars", "Bars"), ("lamp", "Lamp"),
    ("coffee", "Coffee"), ("calendar", "Calendar"), ("share", "Share"), ("plus", "Plus"),
    ("dots", "Dots"), ("tray", "Tray"), ("caldots", "CalDots"), ("checkcircle", "CheckCircle"),
    ("check", "Check"), ("trash", "Trash"), ("trashfill", "TrashFill"), ("chevL", "Prev"),
    ("chev", "Next"), ("play", "Play"), ("pause", "Pause"), ("search", "Search"),
    ("x", "X"), ("xcircle", "XCircle"), ("home", "Home"), ("tasks", "Tasks"),
    ("sort", "Sort"), ("pie", "Pie"), ("clock", "Clock"), ("book", "Book"),
    ("hourglass", "Hourglass"), ("bell", "Bell"), ("speaker", "Speaker"), ("sun", "Sun"),
    ("realtime", "Realtime"), ("alarm", "Alarm"), ("lock", "Lock"), ("access", "Access"),
    ("heart", "Heart"), ("star", "Star"), ("cloud", "Cloud"), ("bulb", "Bulb"),
    ("inbox", "Inbox"),
]


def extract_icons():
    text = HTML_SRC.read_text(encoding="utf-8")
    block = re.search(r"const I = \{(.*?)\};", text, re.S).group(1)
    found = dict(re.findall(r"(\w+):'(<svg.*?</svg>)'", block, re.S))
    missing = [k for k, _ in ORDER if k not in found]
    if missing:
        raise SystemExit(f"原型缺少图标: {missing}")
    return found


def build_html(icons):
    cells = []
    for key, name in ORDER:
        svg = icons[key]
        cells.append(
            f'<div class="cell"><div class="ico">{svg}</div><div class="lbl">{name}</div></div>'
        )
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>
        body {{ background:#fff; margin:0; padding:14px; font-family:sans-serif; }}
        .grid {{ display:grid; grid-template-columns:repeat(6, 1fr); gap:10px 6px; }}
        .cell {{ display:flex; flex-direction:column; align-items:center; }}
        .ico {{ width:48px; height:48px; display:flex; align-items:center; justify-content:center; color:#111214; }}
        .ico svg {{ width:48px; height:48px; }}
        .lbl {{ font-size:9px; color:#111214; margin-top:4px; }}
    </style></head><body><div class="grid">{''.join(cells)}</div></body></html>"""


def main():
    icons = extract_icons()
    html = build_html(icons)
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path="/usr/local/bin/chromium", headless=True)
        page = browser.new_page(viewport={"width": 760, "height": 1200}, device_scale_factor=2)
        page.set_content(html)
        page.screenshot(path=str(OUT), full_page=True)
        browser.close()
    print("OK", OUT)


if __name__ == "__main__":
    main()
