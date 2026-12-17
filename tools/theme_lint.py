#!/usr/bin/env python3
"""R27 主题色审计：UI 层禁止硬编码主题蓝/Blue；Color(0x...) 仅允许语义/中性 token 白名单。"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/java/com/focus/app/ui"
allowed = {
    "BrandRed", "ShareSheetTint", "SheetHandleColor", "SheetScrim", "WeekPillPast",
    "NewTaskScrim", "SettingsSheetScrim", "ActCompareTrack", "AddSheetBg", "PreviewTagBg", "PreviewTagFg",
    "NavInactiveTint", "HairShadow", "ScrimDark", "BubbleScrim", "SheetShadow", "NavInactive",
}
bad = []
for f in root.rglob("*.kt"):
    txt = f.read_text(encoding="utf-8")
    for i, line in enumerate(txt.splitlines(), 1):
        code = line.split("//")[0]
        if "Color.Blue" in code or "0xFF55A5F8" in code or "Tok.fabBlue" in code:
            bad.append(f"{f.relative_to(root)}:{i}: theme accent hardcoded: {line.strip()}")
        m = re.search(r"(?:val|var)\s+(\w+)\s*=\s*Color\(0x", code)
        if m and m.group(1) not in allowed:
            bad.append(f"{f.relative_to(root)}:{i}: hex Color not in semantic allowlist: {line.strip()}")
if bad:
    print("\n".join(bad)); print(f"FAIL {len(bad)} hardcoded theme colors"); sys.exit(1)
print("PASS theme audit: no hardcoded theme accent in UI layer")
