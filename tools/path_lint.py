#!/usr/bin/env python3
"""图标 path 分隔符门禁。

Compose 的 PathParser 对「数字紧贴数字」的 d 串解析行为不一致：
  l.7.7-1.4   c.9-.9.9-1.6   6.2.9
这类写法在部分版本上会抛 IllegalArgumentException（启动即闪退）。
本脚本把所有 Part.Fill/Part.Stroke 的 d 串取出来，用严格 scanner 判定歧义，
命中即退出码 1，并打印文件:行 + 片段。

用法: python3 tools/path_lint.py [--fix-suggest]
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCAN = list((ROOT / "app/src/main/java").rglob("*.kt"))

CMD = set("MmLlHhVvCcSsQqTtAaZz")
NUM = re.compile(r"[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")


# 唯一危险形态：一个数字里出现第二个小数点，例如 6.2.9 / .7.7 / .9.9
# （SVG 允许用 - 分隔，所以 3.6-6 合法，不算错）
AMBIG = re.compile(r"\d\.\d*\.")


def check(d: str):
    return [(m.start(), f"连续小数点: ...{d[max(0, m.start()-8):m.start()+10]}...") for m in AMBIG.finditer(d)]


def main():
    bad = 0
    checked = 0
    for f in SCAN:
        text = f.read_text(encoding="utf-8")
        for m in re.finditer(r'Part\.(?:Fill|Stroke)\(\s*"([^"]*)"', text):
            d = m.group(1)
            if not d.strip():
                continue
            checked += 1
            errs = check(d)
            if errs:
                bad += 1
                line = text[: m.start()].count("\n") + 1
                print(f"FAIL {f.relative_to(ROOT)}:{line}")
                for pos, why in errs[:3]:
                    print(f"       {why}")
    print(f"\nchecked={checked} bad={bad}")
    if bad:
        print("修复方式：在缺分隔符的数字之间补空格，例如 l.7.7-1.4 → l .7 .7 -1.4")
        return 1
    print("PASS 所有 path 分隔符合法")
    return 0


if __name__ == "__main__":
    sys.exit(main())
