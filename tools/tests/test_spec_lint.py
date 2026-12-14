#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
spec_lint 判定逻辑单元测试。

运行（工程根目录）：
    python3 -m unittest tools/tests/test_spec_lint.py -v
    # 若环境装有 pytest：
    python3 -m pytest tools/tests -q

三条 fixture 分别覆盖：
    A 内部异常 / 日志消息含中文 → 规则 15 不报；
    B @Composable Text("中文")  → 规则 15 必须报；
    C letterSpacing 裸数值赋值  → 规则 20 必须报。
"""

import sys
import unittest
from pathlib import Path

# tools/ 目录加入导入路径，以便 import spec_lint
TOOLS_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(TOOLS_DIR))

import spec_lint as lint  # noqa: E402

FIXTURES = Path(__file__).resolve().parent / "fixtures"


def _load(name: str) -> list[str]:
    return (FIXTURES / name).read_text(encoding="utf-8").splitlines()


class SpecLintRuleTests(unittest.TestCase):

    def setUp(self) -> None:
        lint.reset_findings()

    def _findings(self, rule: str):
        return [f for f in lint.findings if f["rule"] == rule]

    # ---- Fixture A：内部异常 / 日志消息，允许中文，不应判泄漏 ----
    def test_fixture_a_internal_exception_and_log_not_reported(self) -> None:
        lines = _load("internal_exception_zh.kt")
        lint.check_cjk_lines("core/Foo.kt", lines)
        self.assertEqual(
            self._findings("15 中文泄漏"), [],
            "throw/require/check/error/assert/fail 与日志调用里的中文属于内部消息，不应判泄漏",
        )

    # ---- Fixture B：Composable Text("中文")，界面渲染入口，必须报 ----
    def test_fixture_b_composable_text_zh_reported(self) -> None:
        lines = _load("composable_text_zh.kt")
        lint.check_cjk_lines("ui/screens/Foo.kt", lines)
        hits = self._findings("15 中文泄漏")
        self.assertTrue(
            hits,
            "Composable 里 Text(\"中文\") 是面向用户的渲染入口，必须报中文泄漏",
        )
        self.assertEqual(hits[0]["severity"], "FAIL")

    # ---- Fixture C：ui 层 letterSpacing 裸数值，规则 20 必须收口 ----
    def test_fixture_c_letter_spacing_literal_reported(self) -> None:
        lines = _load("letter_spacing_literal.kt")
        lint.check_letter_spacing_lines("ui/screens/Foo.kt", lines)
        hits = self._findings("20 letterSpacing 收口")
        self.assertTrue(
            hits,
            "ui 层直接给 letterSpacing 赋裸 .sp 数值，必须报规则 20",
        )
        self.assertEqual(hits[0]["severity"], "FAIL")

    # ---- 回归：五条目标规则一条不少，且仍以 FAIL 级别上报 ----
    def test_target_rules_still_present(self) -> None:
        for expected in (
            "rule_hardcoded_color",
            "rule_hardcoded_motion",
            "rule_cjk_leak",
            "rule_literal_text",
            "rule_letter_spacing",
        ):
            self.assertTrue(hasattr(lint, expected), f"规则函数 {expected} 被删除，必须保留")

        # 规则 16 仍能对中文文案字面量直出报 FAIL（未被整条降级 / 清零）
        lint.check_literal_text_lines("ui/screens/Foo.kt", ['Text("搜索任务")'])
        hits = self._findings("16 文案字面量直出")
        self.assertTrue(hits, "规则 16 必须仍能对中文文案字面量直出上报 FAIL")
        self.assertEqual(hits[0]["severity"], "FAIL")


if __name__ == "__main__":
    unittest.main()
