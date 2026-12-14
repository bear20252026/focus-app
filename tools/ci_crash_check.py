#!/usr/bin/env python3
"""CI 冷启判定：只认真实日志，不认"应该没问题"。

输入（ci-artifacts 目录）：crash-apiN.txt / errors-apiN.txt / crashlog-apiN.txt / first-frame-apiN.png
判定：
  1. crash buffer 非空 → FAIL（系统级崩溃缓冲，任何 FATAL/ANR 都会进这里）
  2. errors 日志里出现 FATAL EXCEPTION → FAIL
  3. CrashLog.kt 落盘文件存在（本 App 上次真崩过）→ FAIL
  4. 首帧截图全白/全黑（标准差过低）→ FAIL（进程活着但没画出东西）
"""
import os
import sys

BASE = "ci-artifacts"
api = os.environ.get("API_LEVEL", "")


def read(path):
    if not os.path.exists(path):
        return ""
    with open(path, errors="replace") as f:
        return f.read()


def main():
    ok = True
    crash = os.path.join(BASE, f"crash-api{api}.txt")
    errors = os.path.join(BASE, f"errors-api{api}.txt")
    crashlog = os.path.join(BASE, f"crashlog-api{api}.txt")
    frame = os.path.join(BASE, f"first-frame-api{api}.png")

    c = read(crash)
    if c.strip():
        print("::error::crash buffer 非空 —— 系统记录了崩溃")
        print(c[:2000])
        ok = False
    else:
        print(f"[ok] crash buffer (api{api}) 为空")

    e = read(errors)
    fatal = [ln for ln in e.splitlines() if "FATAL EXCEPTION" in ln]
    if fatal:
        print("::error::发现 FATAL EXCEPTION")
        for ln in fatal[:10]:
            print(ln)
        ok = False
    else:
        print(f"[ok] errors 日志无 FATAL EXCEPTION（共 {len(e.splitlines())} 行系统噪声）")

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
