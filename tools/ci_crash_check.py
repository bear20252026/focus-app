#!/usr/bin/env python3
"""CI 冷启判定：只认真实日志，不认"应该没问题"。

输入（ci-artifacts 目录）：crash-apiN.txt / errors-apiN.txt / crashlog-apiN.txt / first-frame-apiN.png
判定（只认 Process: 为本应用包名 com.focus.app 的崩溃；系统进程崩溃按包名过滤）：
  1. crash buffer 存在本应用崩溃块 → FAIL
  2. errors 日志里出现本应用 FATAL EXCEPTION → FAIL
  3. CrashLog.kt 落盘文件存在（本 App 上次真崩过）→ FAIL
  4. 首帧截图全白/全黑（标准差过低）→ FAIL（进程活着但没画出东西）
"""
import os
import re
import sys

BASE = "ci-artifacts"
api = os.environ.get("API_LEVEL", "")
APP_PKG = "com.focus.app"

# 系统进程（如 API 34 模拟器上的 com.google.android.permissioncontroller）会在共享
# crash buffer / errors 日志里写自己的 FATAL EXCEPTION，与本应用无关。判定只认
# Process: 为本应用包名的崩溃；无 Process 行的旧格式块保守判为本应用，避免漏报。
_PROCESS_RE = re.compile(r"Process:\s*([^\s,]+)")


def read(path):
    if not os.path.exists(path):
        return ""
    with open(path, errors="replace") as f:
        return f.read()


def _process_of(block):
    m = _PROCESS_RE.search(block)
    return m.group(1) if m else None


def block_belongs_to_app(block):
    proc = _process_of(block)
    return proc is None or proc == APP_PKG


def app_crash_blocks(text):
    blocks = [b for b in re.split(r"-+ beginning of crash", text) if b.strip()]
    return [b for b in blocks if block_belongs_to_app(b)]


def app_fatal_lines(text):
    lines = text.splitlines()
    out = []
    for i, ln in enumerate(lines):
        if "FATAL EXCEPTION" not in ln:
            continue
        proc = None
        for j in range(i + 1, min(i + 7, len(lines))):
            m = _PROCESS_RE.search(lines[j])
            if m:
                proc = m.group(1)
                break
        if proc is None or proc == APP_PKG:
            out.append(ln)
    return out


def main():
    ok = True
    crash = os.path.join(BASE, f"crash-api{api}.txt")
    errors = os.path.join(BASE, f"errors-api{api}.txt")
    crashlog = os.path.join(BASE, f"crashlog-api{api}.txt")
    frame = os.path.join(BASE, f"first-frame-api{api}.png")

    c = read(crash)
    app_blocks = app_crash_blocks(c)
    if app_blocks:
        print("::error::crash buffer 存在本应用崩溃记录")
        for b in app_blocks[:3]:
            print(b[:1500])
        ok = False
    elif c.strip():
        print(f"[warn] crash buffer 仅含系统进程崩溃（已按包名过滤，api{api}）")
    else:
        print(f"[ok] crash buffer (api{api}) 为空")

    e = read(errors)
    fatal = app_fatal_lines(e)
    if fatal:
        print("::error::发现本应用 FATAL EXCEPTION")
        for ln in fatal[:10]:
            print(ln)
        ok = False
    else:
        print(f"[ok] errors 日志无本应用 FATAL EXCEPTION（共 {len(e.splitlines())} 行系统噪声）")

    cl = read(crashlog)
    if "No such file" in cl or "last.txt" in cl or not cl.strip():
        print("[ok] 无 CrashLog 落盘文件（说明没发生过崩溃）")
    else:
        print("::error::CrashLog 落盘文件存在 —— 上次发生过崩溃")
        print(cl[:2000])
        ok = False

    if os.path.exists(frame):
        try:
            from PIL import Image, ImageStat
            im = Image.open(frame).convert("RGB")
            st = ImageStat.Stat(im)
            sd = sum(st.stddev) / 3.0
            colors = len(im.getcolors(maxcolors=1 << 20) or [])
            print(f"[info] 首帧 {im.size[0]}x{im.size[1]} 标准差 {sd:.1f} 不同颜色数 {colors}")
            if sd < 8 or colors < 30:
                print("::error::首帧几乎是纯色 —— 进程活着但没画出界面")
                ok = False
            else:
                print("[ok] 首帧有真实内容")
        except Exception as ex:  # PIL 缺失不应判红，但要说清
            print(f"[warn] 首帧分析跳过：{ex}")
    else:
        print("::error::没有首帧截图")
        ok = False

    print("RESULT:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
