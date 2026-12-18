#!/usr/bin/env python3
"""CI 低版本冒烟的 best-effort UI 导航探针（R29 P0-01 / P1-01）。

仅在 crash-check 模拟器脚本里调用：转储 uiautomator 层级，按中文 / 英文文案或 content-desc
匹配节点并点按其中心。所有匹配失败都以非零退出 + 告警文本返回，由调用方 `|| true` 兜底，
不把脚本打断——导航是取证增强，崩溃 / 存活判定仍以 logcat 与 pidof 为准。

用法：
  python3 tools/ci_ui_nav.py tap <中文> <英文>
      匹配 text 或 content-desc 包含 中文 / 英文 的第一个节点，点按中心。
  python3 tools/ci_ui_nav.py tap-play
      点按底部左侧计时胶囊的播放钮（开始 / 暂停计时）。无标签节点，按底部可点击节点启发定位。
  python3 tools/ci_ui_nav.py dismiss-onboarding
      存在引导「跳过 / Skip」时点按，进入主界面。
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

UI_PATH = "/sdcard/_focus_ui_nav.xml"


def adb(*args: str) -> str:
    out = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=30)
    return out.stdout + out.stderr


def dump_xml() -> str:
    adb("shell", "uiautomator", "dump", UI_PATH)
    out = subprocess.run(["adb", "exec-out", "cat", UI_PATH], capture_output=True, timeout=30)
    return out.stdout.decode("utf-8", errors="replace")


def parse_nodes(xml: str):
    nodes = []
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return nodes
    for node in root.iter("node"):
        b = node.attrib.get("bounds", "")
        m = re.search(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        nodes.append(
            dict(
                text=node.attrib.get("text", ""),
                desc=node.attrib.get("content-desc", ""),
                click=node.attrib.get("clickable") == "true",
                x1=x1, y1=y1, x2=x2, y2=y2,
            )
        )
    return nodes


def center(n):
    return (n["x1"] + n["x2"]) // 2, (n["y1"] + n["y2"]) // 2


def tap(x: int, y: int) -> None:
    adb("shell", "input", "tap", str(x), str(y))
    print(f"[ci-ui] tap ({x},{y})")


def find_by_label(nodes, cn: str, en: str):
    for n in nodes:
        if (cn and cn in n["text"]) or (en and en in n["desc"]) or \
           (en and en in n["text"]) or (cn and cn in n["desc"]):
            return n
    return None


def cmd_tap(cn: str, en: str) -> int:
    nodes = parse_nodes(dump_xml())
    n = find_by_label(nodes, cn, en)
    if n is None:
        print(f"[ci-ui] 未找到节点：{cn}/{en}（跳过点按）")
        return 1
    x, y = center(n)
    tap(x, y)
    return 0


def cmd_dismiss_onboarding() -> int:
    return cmd_tap("跳过", "Skip")


def cmd_tap_play() -> int:
    nodes = parse_nodes(dump_xml())
    if not nodes:
        print("[ci-ui] 层级为空，无法定位播放钮（跳过）")
        return 1
    max_y = max(n["y2"] for n in nodes)
    max_x = max(n["x2"] for n in nodes)
    # 胶囊在屏幕底部左侧；播放钮是底部 30% 高度内、左半屏的可点击节点，取其中心。
    candidates = [
        n for n in nodes
        if n["click"] and n["y1"] > max_y * 0.6 and n["x2"] < max_x * 0.6
    ]
    if candidates:
        n = min(candidates, key=lambda c: c["y1"])
        x, y = center(n)
        tap(x, y)
        return 0
    print("[ci-ui] 未定位到胶囊播放钮（跳过）")
    return 1


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    cmd = sys.argv[1]
    if cmd == "tap":
        return cmd_tap(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else "")
    if cmd == "dismiss-onboarding":
        return cmd_dismiss_onboarding()
    if cmd == "tap-play":
        return cmd_tap_play()
    print(f"[ci-ui] 未知命令：{cmd}")
    return 2


if __name__ == "__main__":
    sys.exit(main())
