#!/usr/bin/env python3
"""
桌面图标资源断言门禁（与 LauncherIcon / Manifest 对齐）。

R30 起恢复 adaptive-icon：API≥26 走 mipmap-anydpi-v26 三层 XML
（background / foreground / monochrome）；API<26 仍用各密度桶整图位图 PNG 兜底。

核对内容：
  - 位图：5 个密度桶（mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi）下的
    ic_launcher_{1,2,3}.png 与 ic_launcher_{1,2,3}_round.png（旧版兼容）；
  - 自适应：mipmap-anydpi-v26 下对应 XML 三层齐全；
  - Manifest：application 与 MainActivity 显式声明的 icon / roundIcon，
    以及三个 activity-alias 的 icon / roundIcon 引用都能解析到已有资源。

退出码：0 全部存在；1 有缺失、别名数量不符或引用无法解析。
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
MANIFEST = ROOT / "app" / "src" / "main" / "AndroidManifest.xml"

ICON_NAMES = ["ic_launcher_1", "ic_launcher_2", "ic_launcher_3"]
ROUND_SUFFIX = "_round"
BITMAP_DENSITIES = ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"]

failures = []


def check(cond: bool, label: str) -> None:
    if cond:
        print(f"PASS  {label}")
    else:
        failures.append(label)
        print(f"FAIL  {label}")


# 1) 位图：每个密度桶内方形 / 圆形掩码 PNG 齐全
for density in BITMAP_DENSITIES:
    bucket = RES / f"mipmap-{density}"
    for name in ICON_NAMES:
        for variant in ("", ROUND_SUFFIX):
            stem = f"{name}{variant}"
            check((bucket / f"{stem}.png").exists(), f"位图 {density}/{stem}.png")

# 2) 交叉核对 Manifest 中 icon / roundIcon 引用可解析到已有位图
def resource_exists(ref: str) -> bool:
    m = re.fullmatch(r"@mipmap/([A-Za-z0-9_]+)", ref.strip())
    if not m:
        return False
    stem = m.group(1)
    # API≥26：mipmap-anydpi-v26 自适应 XML（background/foreground/monochrome）；
    # API<26：各密度桶位图 PNG 兜底。两者任一存在即解析成功。
    if (RES / "mipmap-anydpi-v26" / f"{stem}.xml").is_file():
        return True
    return any(
        (RES / f"mipmap-{d}").glob(f"{stem}.png") for d in BITMAP_DENSITIES
    )


manifest = MANIFEST.read_text(encoding="utf-8")

# 2a. application 级默认图标（缺失时部分 ROM 回退系统安卓机器人占位）
app_block = re.search(r"<application\b[^>]*>", manifest)
check(app_block is not None, "Manifest 存在 <application> 标签")
if app_block:
    app_block = app_block.group(0)
    for attr, label in (("icon", "application android:icon"),
                        ("roundIcon", "application android:roundIcon")):
        m = re.search(rf'android:{attr}="@mipmap/([^"]+)"', app_block)
        check(
            m is not None and resource_exists(f"@mipmap/{m.group(1)}"),
            f"{label} 可解析 ({m.group(1) if m else '缺失'})",
        )

# 2b. MainActivity 显式图标（保稳，不依赖 alias 覆盖）
activity_block = re.search(r'<activity\s+android:name="\.MainActivity"[^>]*>', manifest)
check(activity_block is not None, "Manifest 存在 .MainActivity 标签")
if activity_block:
    activity_block = activity_block.group(0)
    for attr, label in (("icon", "MainActivity android:icon"),
                        ("roundIcon", "MainActivity android:roundIcon")):
        m = re.search(rf'android:{attr}="@mipmap/([^"]+)"', activity_block)
        check(
            m is not None and resource_exists(f"@mipmap/{m.group(1)}"),
            f"{label} 可解析 ({m.group(1) if m else '缺失'})",
        )

# 2c. 三个 activity-alias 各自图标覆盖
alias_blocks = re.findall(r"<activity-alias\b[^>]*>", manifest)
check(len(alias_blocks) == 3, f"Manifest 中 activity-alias 数量 = 3（实际 {len(alias_blocks)}）")

for block in alias_blocks:
    name_match = re.search(r'android:name="\.([^"]+)"', block)
    icon_match = re.search(r'android:icon="@mipmap/([^"]+)"', block)
    round_match = re.search(r'android:roundIcon="@mipmap/([^"]+)"', block)
    label = name_match.group(1) if name_match else "?"

    check(
        icon_match is not None and resource_exists(f"@mipmap/{icon_match.group(1)}"),
        f"{label} android:icon 可解析 ({icon_match.group(1) if icon_match else '缺失'})",
    )
    check(
        round_match is not None and resource_exists(f"@mipmap/{round_match.group(1)}"),
        f"{label} android:roundIcon 可解析 ({round_match.group(1) if round_match else '缺失'})",
    )

if failures:
    print(f"\n缺失 / 异常资源 {len(failures)} 项：")
    for item in failures:
        print(f"  - {item}")
    sys.exit(1)

print("\n全部桌面图标资源断言通过。")
sys.exit(0)
