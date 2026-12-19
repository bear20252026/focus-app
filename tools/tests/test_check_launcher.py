#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Adaptive launcher 资产静态断言单测。

运行（工程根目录）：
    python3 -m unittest tools/tests/test_check_launcher.py -v
"""
import re
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
MANIFEST = ROOT / "app" / "src" / "main" / "AndroidManifest.xml"

ICONS = ["ic_launcher_1", "ic_launcher_2", "ic_launcher_3"]
DENSITIES = ["mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"]


def _exists(stem: str) -> bool:
    if (RES / "mipmap-anydpi-v26" / f"{stem}.xml").is_file():
        return True
    return any((RES / f"mipmap-{d}").glob(f"{stem}.png") for d in DENSITIES)


class AdaptiveLauncherTest(unittest.TestCase):

    def test_adaptive_xml_present_withThreeLayers(self):
        for stem in ICONS:
            xml = (RES / "mipmap-anydpi-v26" / f"{stem}.xml").read_text(encoding="utf-8")
            self.assertIn("<adaptive-icon", xml)
            self.assertIn("<background", xml)
            self.assertIn("<foreground", xml)
            self.assertIn("<monochrome", xml)

    def test_round_adaptive_xml_present(self):
        for stem in ICONS:
            self.assertTrue((RES / "mipmap-anydpi-v26" / f"{stem}_round.xml").is_file(),
                            f"缺少 {stem}_round.xml")

    def test_legacy_bitmap_fallback_exists(self):
        # API<26 兼容：每个密度桶内整图位图 PNG 仍在。
        for stem in ICONS:
            for d in DENSITIES:
                self.assertTrue((RES / f"mipmap-{d}" / f"{stem}.png").is_file(),
                                f"缺少旧版位图 {d}/{stem}.png")

    def test_manifest_refs_resolve(self):
        manifest = MANIFEST.read_text(encoding="utf-8")
        refs = re.findall(r"@mipmap/([A-Za-z0-9_]+)", manifest)
        self.assertTrue(refs)
        for stem in refs:
            self.assertTrue(_exists(stem), f"Manifest 引用 @mipmap/{stem} 无法解析")


if __name__ == "__main__":
    sys.exit(unittest.main())
