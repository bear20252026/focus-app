#!/usr/bin/env python3
"""
桌面图标资源断言门禁（与 LauncherIcon / Manifest 对齐）。

核对三个 activity-alias 引用的 mipmap 资源在工程内真实存在：
  - 位图：5 个密度桶（mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi）下的
    ic_launcher_{1,2,3}.png 与 ic_launcher_{1,2,3}_round.png；
  - 自适应图标（API 26+）：mipmap-anydpi-v26 下的
    ic_launcher_{1,2,3}.xml 与 ic_launcher_{1,2,3}_round.xml。
另解析 AndroidManifest.xml，校验每个 alias 的 android:icon / android:roundIcon
引用能解析到上述任一已有资源。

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

# 2) 自适应图标 XML（API 26+）
adaptive = RES / "mipmap-anydpi-v26"
for name in ICON_NAMES:
    for variant in ("", ROUND_SUFFIX):
        stem = f"{name}{variant}"
        check((adaptive / f"{stem}.xml").exists(), f"自适应 anydpi-v26/{stem}.xml")


# 3) 交叉核对 Manifest 中 alias 的 icon / roundIcon 引用可解析到已有资源
def resource_exists(ref: str) -> bool:
    m = re.fullmatch(r"@mipmap/([A-Za-z0-9_]+)", ref.strip())
    if not m:
        return False
    stem = m.group(1)
    has_png = any(
        (RES / f"mipmap-{d}").glob(f"{stem}.png") for d in BITMAP_DENSITIES
    )
    has_xml = (adaptive / f"{stem}.xml").exists()
    return has_png or has_xml


manifest = MANIFEST.read_text(encoding="utf-8")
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
