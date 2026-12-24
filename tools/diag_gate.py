#!/usr/bin/env python3
"""诊断取证结果的硬判定门禁（替代原先恒绿的人工看 summary）。

供 tools/diag_*.sh 末尾调用：读取各脚本产出的日志 / pid / UI XML，返回 0（通过）或 1（失败）。
崩溃判定复用 ci_crash_check 的包名过滤（系统权限弹窗进程的崩溃不算到本应用头上）。
"""
from pathlib import Path
import os
import re
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from ci_crash_check import app_crash_blocks, app_fatal_lines  # noqa: E402

APP_PKG = "com.focus.app"
DASH_TITLE_RE = re.compile(r'text="(仪表板|Dashboard)"')
ONB_NODE_RE = re.compile(r'(颜色选项|Color option|应用图标选项|App icon option)')
# crash buffer 断线时 adb 会只输出 "- waiting for device -" 这类状态行，不能算作崩溃块。
CRASH_MARKER_RE = re.compile(r"(FATAL EXCEPTION|Process:|Fatal signal|backtrace:|Abort message|Cmd line:)")
ANR_RE = re.compile(r"\bANR in\b.*" + re.escape(APP_PKG))


def _real_app_crashes(text: str) -> list[str]:
    return [b for b in app_crash_blocks(text) if CRASH_MARKER_RE.search(b)]


def _app_anr_lines(text: str) -> list[str]:
    return [ln for ln in text.splitlines() if ANR_RE.search(ln)]


def _read(out: Path, name: str) -> str:
    p = out / name
    return p.read_text(encoding="utf-8", errors="replace") if p.is_file() else ""


def _pid_nonempty(out: Path, name: str) -> bool:
    return bool(_read(out, name).strip())


def _check_no_app_fatal(out: Path, patterns: tuple[str, ...], reasons: list[str]) -> None:
    for pat in patterns:
        for p in sorted(out.glob(pat)):
            text = p.read_text(encoding="utf-8", errors="replace")
            fatals = app_fatal_lines(text) if p.name.startswith("logcat") else []
            anrs = _app_anr_lines(text) if p.name.startswith("logcat") else []
            crashes = _real_app_crashes(text) if p.name.startswith("crash") else []
            if fatals or crashes:
                reasons.append(f"{p.name} 含本应用崩溃/FATAL（{len(fatals) + len(crashes)} 处）")
            if anrs:
                reasons.append(f"{p.name} 含本应用 ANR 无响应记录（{len(anrs)} 处）")


def check_startup(out: Path) -> list[str]:
    reasons: list[str] = []
    if "Success" not in _read(out, "install.txt"):
        reasons.append("install.txt 未出现 Success")
    if "com.focus.app" not in _read(out, "resolve.txt"):
        reasons.append("resolve.txt 未解析到 com.focus.app 桌面入口")
    if "FATAL_FOUND=0" not in _read(out, "summary.txt"):
        reasons.append("summary.txt 缺失或 FATAL_FOUND != 0")
    for name in ("pid1.txt", "pid1_after_allow.txt", "pid2.txt", "pid3.txt"):
        if not _pid_nonempty(out, name):
            reasons.append(f"{name} 为空（对应启动阶段进程未存活）")
    _check_no_app_fatal(
        out,
        ("logcat1*.txt", "logcat2*.txt", "logcat3*.txt", "crash*.txt"),
        reasons,
    )
    return reasons


def check_upgrade(out: Path) -> list[str]:
    reasons: list[str] = []
    for name in ("install_old.txt", "install_new_over_old.txt"):
        if "Success" not in _read(out, name):
            reasons.append(f"{name} 未出现 Success")
    for name in ("old_pid.txt", "new_pid.txt"):
        if not _pid_nonempty(out, name):
            reasons.append(f"{name} 为空（覆盖安装前后进程未存活）")
    if "FATAL_FOUND=0" not in _read(out, "summary.txt"):
        reasons.append("summary.txt 缺失或 FATAL_FOUND != 0")
    if "com.focus.app" not in _read(out, "act_new.txt"):
        reasons.append("act_new.txt 中未找到 com.focus.app Activity 记录")
    _check_no_app_fatal(out, ("logcat_new*.txt", "crash_new*.txt"), reasons)
    return reasons


def check_scenarios(out: Path) -> list[str]:
    reasons: list[str] = []
    if "Success" not in _read(out, "install.txt"):
        reasons.append("install.txt 未出现 Success")
    states = _read(out, "states.txt")
    if "STEP_FAILED" in states:
        reasons.append(f"关键 UI 步骤未找到节点：{[l for l in states.splitlines() if 'STEP_FAILED' in l]}")
    for name in ("pid_after_finish.txt", "pid_relaunch_after_finish.txt", "pid_corrupt.txt"):
        if not _pid_nonempty(out, name):
            reasons.append(f"{name} 为空（阶段后进程未存活）")
    if "com.focus.app" not in _read(out, "resolve_after_finish.txt"):
        reasons.append("Finish 后桌面 LAUNCHER alias 不可解析（resolve_after_finish.txt）")
    if "corrupt-garbage" not in _read(out, "corrupt_verify.txt"):
        reasons.append("corrupt_verify.txt 未包含 corrupt-garbage（DataStore 损坏写入未生效）")
    for name in ("ui_after_finish.xml", "ui_relaunch.xml"):
        xml = _read(out, name)
        if not xml.strip():
            reasons.append(f"{name} 为空，无法确认界面")
            continue
        if not DASH_TITLE_RE.search(xml):
            reasons.append(f"{name} 未出现 Dashboard 标题")
        if ONB_NODE_RE.search(xml):
            reasons.append(f"{name} 仍出现引导页节点（未完成引导或冷启退回引导）")
    _check_no_app_fatal(out, ("logcat_*.txt", "crash_*.txt"), reasons)
    return reasons


CHECKS = {
    "startup": check_startup,
    "upgrade": check_upgrade,
    "scenarios": check_scenarios,
}


def main() -> int:
    if len(sys.argv) != 3 or sys.argv[1] not in CHECKS:
        print(f"用法: {sys.argv[0]} <startup|upgrade|scenarios> <evidence_dir>")
        return 2
    mode, out_dir = sys.argv[1], Path(sys.argv[2])
    reasons = CHECKS[mode](out_dir)
    if reasons:
        for r in reasons:
            print(f"::error::diag gate FAIL: {r}")
        return 1
    print(f"RESULT: PASS (diag gate {mode}, dir={os.fspath(out_dir)})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
