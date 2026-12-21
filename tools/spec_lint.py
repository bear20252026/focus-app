#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
FocusApp 规范闸门（spec_lint）—— Python3 标准库静态检查器。

用法（工程根目录执行）：
    python3 tools/spec_lint.py            # 人读报告，退出码：有 FAIL -> 1，否则 0
    python3 tools/spec_lint.py --json     # 机器可读 JSON

规则来源：docs/DEV_SPEC.md（§1–§9）。缺文件 / 缺目录时不崩，按"缺失"上报。
"""

import json
import re
import sys
from datetime import datetime
from pathlib import Path

# ---------------------------------------------------------------------------
# 常量：规范登记表（§8.1）
# ---------------------------------------------------------------------------

# 脚本位置：tools/spec_lint.py -> 工程根 = 上一级
SCRIPT_DIR = Path(__file__).resolve().parent
ROOT = SCRIPT_DIR.parent
SRC_BASE = ROOT / "app" / "src" / "main" / "java" / "com" / "focus" / "app"
RES_ROOT = ROOT / "app" / "src" / "main" / "res"

# 规范登记文件：(相对 SRC_BASE 路径, owner)
# R29-E：登记表已与 app/src/main 下全部实际源码文件对齐（含 R27/R28 拆分与本轮新增 facade）。
REGISTERED = [
    ("AppContainer.kt", "Foundation"),
    ("AppStateViewModel.kt", "Foundation"),
    ("FocusApplication.kt", "Foundation"),
    ("MainActivity.kt", "Foundation"),
    ("TimerService.kt", "Foundation"),
    ("core/ActivityDateTitle.kt", "Foundation"),
    ("core/ActivityRepository.kt", "Foundation"),
    ("core/ActivitySession.kt", "Foundation"),
    ("core/AppSelectors.kt", "Foundation"),
    ("core/FocusContainer.kt", "Foundation"),
    ("core/Clock.kt", "Foundation"),
    ("core/CrashLog.kt", "Foundation"),
    ("core/DataModels.kt", "Foundation"),
    ("core/DataAggregations.kt", "Foundation"),
    ("core/DataFormat.kt", "Foundation"),
    ("core/ModelAdapters.kt", "Foundation"),
    ("core/LauncherIcon.kt", "Foundation"),
    ("core/LocaleHelper.kt", "Foundation"),
    ("core/Logger.kt", "Foundation"),
    ("core/Nav.kt", "Foundation"),
    ("core/Navigator.kt", "Foundation"),
    ("core/NotifyBuilder.kt", "Foundation"),
    ("core/OverlayFacade.kt", "Foundation"),
    ("core/PanicFlags.kt", "Foundation"),
    ("core/QuoteRotation.kt", "Foundation"),
    ("core/ServiceDecision.kt", "Foundation"),
    ("core/ServicePolicy.kt", "Foundation"),
    ("core/SessionUiState.kt", "Foundation"),
    ("core/SettingsFacade.kt", "Foundation"),
    ("core/SettingsRepository.kt", "Foundation"),
    ("core/State.kt", "Foundation"),
    ("core/TaskRepository.kt", "Foundation"),
    ("core/TaskSession.kt", "Foundation"),
    ("core/TasksFab.kt", "Foundation"),
    ("core/TimelineLayout.kt", "Foundation"),
    ("domain/timer/TimerCoordinator.kt", "Foundation"),
    ("domain/timer/TimerCheckpointStore.kt", "Foundation"),
    ("domain/timer/TimerModels.kt", "Foundation"),
    ("domain/clock/Clock.kt", "Foundation"),
    ("domain/model/Task.kt", "Foundation"),
    ("domain/model/ActivityRecord.kt", "Foundation"),
    ("domain/model/SettingsModels.kt", "Foundation"),
    ("domain/model/StatsModels.kt", "Foundation"),
    ("domain/repository/TaskRepository.kt", "Foundation"),
    ("domain/repository/ActivityRepository.kt", "Foundation"),
    ("domain/repository/SettingsRepository.kt", "Foundation"),
    ("domain/usecase/RecordValidator.kt", "Foundation"),
    ("domain/usecase/StatsCalculator.kt", "Foundation"),
    ("domain/usecase/TimelineBuilder.kt", "Foundation"),
    ("data/local/FocusDatabase.kt", "Foundation"),
    ("data/local/TaskEntity.kt", "Foundation"),
    ("data/local/TaskDao.kt", "Foundation"),
    ("data/local/ActivityRecordEntity.kt", "Foundation"),
    ("data/local/ActivityDao.kt", "Foundation"),
    ("data/local/SettingsDataStore.kt", "Foundation"),
    ("data/local/LegacyV3Migrator.kt", "Foundation"),
    ("data/repository/RoomTaskRepository.kt", "Foundation"),
    ("data/repository/RoomActivityRepository.kt", "Foundation"),
    ("data/repository/DataStoreSettingsRepository.kt", "Foundation"),
    ("core/TimerSession.kt", "Foundation"),
    ("domain/model/Quote.kt", "Foundation"),
    ("domain/usecase/QuoteCatalog.kt", "Foundation"),
    ("ui/glass/GlassConfig.kt", "Foundation"),
    ("ui/glass/GlassMath.kt", "Foundation"),
    ("ui/glass/GlassSurface.kt", "Foundation"),
    ("ui/glass/GlassTabIndicator.kt", "Foundation"),
    ("ui/glass/LocalBackdrop.kt", "Foundation"),
    ("ui/components/FocusCard.kt", "Foundation"),
    ("ui/components/AccentSwatch.kt", "Foundation"),
    ("ui/components/FocusSegmentedControl.kt", "Foundation"),
    ("ui/components/FocusSheetScaffold.kt", "Foundation"),
    ("ui/components/FocusWheelPicker.kt", "Foundation"),
    ("ui/components/GoalRing.kt", "Foundation"),
    ("ui/components/Hint.kt", "Foundation"),
    ("ui/components/Icons.kt", "Foundation"),
    ("ui/components/Insets.kt", "Foundation"),
    ("ui/components/Interactions.kt", "Foundation"),
    ("ui/components/NonModalOverlay.kt", "Foundation"),
    ("ui/components/TimeFormat.kt", "Foundation"),
    ("ui/components/Weekdays.kt", "Foundation"),
    ("ui/theme/FocusTheme.kt", "Foundation"),
    ("ui/theme/FocusColors.kt", "Foundation"),
    ("ui/theme/FocusGlass.kt", "Foundation"),
    ("ui/theme/FocusTypography.kt", "Foundation"),
    ("ui/theme/FocusSpacing.kt", "Foundation"),
    ("ui/theme/FocusShapes.kt", "Foundation"),
    ("ui/screens/ActCardLabels.kt", "D"),
    ("ui/screens/ActivityExtras.kt", "D"),
    ("ui/screens/ActivityParts.kt", "D"),
    ("ui/screens/ActivityScreen.kt", "D"),
    ("ui/screens/AddActivity.kt", "D"),
    ("ui/screens/Dashboard.kt", "B"),
    ("ui/screens/NewTask.kt", "C"),
    ("ui/screens/Onboarding.kt", "A"),
    ("ui/screens/SearchScreen.kt", "C"),
    ("ui/screens/SettingsScreen.kt", "E"),
    ("ui/screens/TaskDetail.kt", "C"),
    ("ui/screens/TaskListScreens.kt", "C"),
    ("ui/screens/TaskSheets.kt", "C"),
    ("ui/screens/TasksOverview.kt", "C"),
    ("ui/screens/ThemeScreens.kt", "E"),
    ("ui/screens/parts/ActivityAddCardSheet.kt", "D"),
    ("ui/screens/parts/ActivityExtraCards.kt", "D"),
    ("ui/screens/parts/ActivityExtrasAddParts.kt", "D"),
    ("ui/screens/parts/ActivityExtrasOverviewParts.kt", "D"),
    ("ui/screens/parts/ActivityExtrasParts.kt", "D"),
    ("ui/screens/parts/ActivityExtrasShareParts.kt", "D"),
    ("ui/screens/parts/ActivityScreenHeaderParts.kt", "D"),
    ("ui/screens/parts/ActivityScreenListParts.kt", "D"),
    ("ui/screens/parts/AddActivityParts.kt", "D"),
    ("ui/screens/parts/SettingsParts.kt", "E"),
    ("ui/screens/parts/ShareImageRenderer.kt", "D"),
    ("ui/screens/parts/TaskSheetsAllocParts.kt", "C"),
    ("ui/screens/parts/TaskSheetsDueParts.kt", "C"),
    ("ui/screens/parts/TaskSheetsParts.kt", "C"),
    ("ui/shell/AppOverlays.kt", "Shell"),
    ("ui/shell/AppShell.kt", "Shell"),
    ("ui/shell/BottomDock.kt", "Shell"),
    ("ui/shell/BottomClusterParts.kt", "Shell"),
    ("ui/shell/ShellModel.kt", "Shell"),
    ("ui/shell/TimerSheet.kt", "Shell"),
    ("ui/shell/TopBars.kt", "Shell"),
    ("ui/shell/UiBridge.kt", "Shell"),
    ("ui/shell/parts/TimerSheetParts.kt", "Shell"),
    # WO-5：浮层控制器 / 浮层层 / 特性 ViewModel 与无状态屏
    ("ui/shell/OverlayController.kt", "Shell"),
    ("ui/shell/GlassOverlayLayer.kt", "Shell"),
    ("ui/navigation/NavTarget.kt", "Shell"),
    ("ui/feature/dashboard/DashboardFeature.kt", "B"),
    ("ui/feature/tasks/TasksFeature.kt", "C"),
    ("ui/feature/activity/ActivityFeature.kt", "D"),
    ("ui/feature/timer/TimerFeature.kt", "Foundation"),
    ("ui/feature/settings/SettingsFeature.kt", "E"),
    ("ui/feature/search/SearchFeature.kt", "C"),
    ("ui/feature/onboarding/OnboardingFeature.kt", "A"),
]

# 合法拆分文件（基础层为压缩行数而拆分，不算未登记）
OPTIONAL_SPLIT = []

REGISTERED_MAP = {rel: owner for rel, owner in REGISTERED}
REGISTERED_SET = set(REGISTERED_MAP)

OWNER_ORDER = ["Foundation", "Shell", "A", "B", "C", "D", "E"]

# §9.2 字符串资源 6 对：(文件名, owner, 允许键前缀)
RES_PAIRS = [
    ("strings_common.xml", "Foundation", ["common_", "nav_", "timer_"]),
    ("strings_onb.xml", "A", ["onb_"]),
    ("strings_dash.xml", "B", ["dash_"]),
    ("strings_tasks.xml", "C", ["tasks_"]),
    ("strings_act.xml", "D", ["act_"]),
    ("strings_set.xml", "E", ["set_"]),
]
RES_PAIR_MAP = {fname: (owner, prefixes) for fname, owner, prefixes in RES_PAIRS}

# §5 冻结组件清单（重复实现检测对象）
FROZEN_COMPONENTS = [
    "Card", "CircleBtn", "SquareBtn", "Pill", "Chevron", "SectionHead",
    "PressableRow", "BottomCluster", "TimerSheet", "AppShell", "FocusTheme",
]

# §5 全表 41 个自绘图标名（Ico.*）
ICON_NAMES = [
    "User", "Grid", "Bars", "Lamp", "Coffee", "Calendar", "Share", "Plus",
    "Dots", "Tray", "CalDots", "CheckCircle", "Check", "Trash", "TrashFill",
    "Prev", "Next", "Play", "Pause", "Search", "X", "XCircle", "Home",
    "Tasks", "Sort", "Pie", "Clock", "Book", "Hourglass", "Bell", "Speaker",
    "Sun", "Realtime", "Alarm", "Lock", "Access", "Heart", "Star", "Cloud",
    "Bulb", "Inbox",
]

# §1 依赖白名单（group:artifact）；ui-tooling 为 debug 工具，随脚手架保留
DEP_WHITELIST = {
    "androidx.core:core-ktx",
    "androidx.activity:activity-compose",
    "androidx.lifecycle:lifecycle-runtime-compose",
    "androidx.lifecycle:lifecycle-viewmodel-compose",
    "androidx.lifecycle:lifecycle-viewmodel-ktx",
    "androidx.lifecycle:lifecycle-viewmodel-savedstate",
    "androidx.compose.ui:ui",
    "androidx.compose.ui:ui-tooling-preview",
    "androidx.compose.foundation:foundation",
    "androidx.compose.material3:material3",
    "androidx.compose.ui:ui-tooling",
    "androidx.compose:compose-bom",
    "junit:junit",                    # 单测框架，testImplementation
    # WO-3：Room（任务 / 回收站 / 活动记录 SQLite）与 DataStore Preferences（设置 / 检查点）
    "androidx.room:room-runtime",
    "androidx.room:room-ktx",
    "androidx.room:room-compiler",
    "androidx.datastore:datastore-preferences",
    "org.jetbrains.kotlinx:kotlinx-coroutines-test",
    "app.cash.turbine:turbine",
    # §1.1 已登记产品级依赖（液态玻璃）；Compose 1.13+ / compileSdk 37+
    "io.github.kyant0:backdrop",
    "io.github.kyant0:shapes",
    # 核心库脱糖：minSdk 24/25 无系统 java.time 实现，必须把 desugar_jdk_libs 编译进 D8 兼容层
    "com.android.tools:desugar_jdk_libs",
    # androidTest 仪器化测试框架（androidx.test / espresso / Compose ui-test）
    "androidx.test.ext:junit",
    "androidx.test:runner",
    "androidx.test:rules",
    "androidx.test:core",
    "androidx.test.espresso:espresso-core",
    "androidx.test.uiautomator:uiautomator",
}

# 禁止出现的依赖坐标关键词
FORBIDDEN_DEP_PARTS = [
    "material-icons", "navigation", "hilt", "dagger", "accompanist",
    "serialization",
]

# §1 版本基线
EXPECTED_VERSIONS = {
    "AGP": ("com.android.application", "9.5.3"),
    "Kotlin": ("org.jetbrains.kotlin.plugin.compose", "2.5.0"),
}
EXPECTED_BOM = "2026.12.00"
EXPECTED_GRADLE = "9.9.3"
EXPECTED_SDK = {"compileSdk": "37", "minSdk": "24", "targetSdk": "36"}

MAX_FILE_LINES = 900  # 行数硬红线已取消（§2.2 改为 600 提示 / 900 强制拆分）
TEMP_SUFFIXES = (".bak", ".orig", ".tmp", ".swp")
TEMP_NAME_PATTERNS = ("Test.kt",)

# CJK 统一表意文字（§9.6：只允许出现在注释里）
CJK_RE = re.compile(r"[一-鿿㐀-䶿]")

# ---------------------------------------------------------------------------
# 数据结构
# ---------------------------------------------------------------------------

findings = []  # 每条: dict(rule, severity, file, line, message, fix)


def reset_findings() -> None:
    """清空累计结果（测试用；生产每次 run_checks() 前无需调用）。"""
    findings.clear()


def add(rule, severity, rel, line, message, fix):
    findings.append({
        "rule": rule,
        "severity": severity,
        "file": rel if rel else "-",
        "line": line if line else 0,
        "message": message,
        "fix": fix,
    })


def rel_of(path: Path) -> str:
    try:
        return str(path.relative_to(ROOT))
    except ValueError:
        return str(path)


def read_lines(path: Path):
    """安全读文件，返回行列表；失败返回 None。"""
    try:
        return path.read_text(encoding="utf-8").splitlines()
    except (OSError, UnicodeDecodeError):
        return None


def code_lines(path: Path):
    """返回 (行号 1-based, 文本)，跳过纯注释行。"""
    lines = read_lines(path)
    if lines is None:
        return []
    out = []
    for i, raw in enumerate(lines, start=1):
        stripped = raw.strip()
        if stripped.startswith("//"):
            continue
        out.append((i, raw))
    return out


def all_kt_files():
    if not SRC_BASE.exists():
        return []
    return sorted(p for p in SRC_BASE.rglob("*.kt") if p.is_file())


def all_source_files():
    if not SRC_BASE.exists():
        return []
    return sorted(p for p in SRC_BASE.rglob("*") if p.is_file())


def ui_relative(rel: str) -> bool:
    return rel.startswith("ui/")


# ---------------------------------------------------------------------------
# 规则 1：文件清单比对（§8.1）
# ---------------------------------------------------------------------------

def rule_inventory():
    rule = "1 文件清单比对"
    # 1a. 登记文件缺失
    for rel, owner in REGISTERED:
        if not (SRC_BASE / rel).exists():
            add(rule, "WARN", rel, 0,
                f"规范登记文件缺失（owner={owner}）。",
                f"按 §8.1 创建 {rel}；若本轮确不需要，先由 organizer 在 §8.1 登记移除。")

    # 1b. 未登记源码 / 临时文件
    for path in all_source_files():
        rel = str(path.relative_to(SRC_BASE))
        if path.suffix not in (".kt", ".java") and path.suffix not in TEMP_SUFFIXES:
            continue
        if rel in REGISTERED_SET or rel in OPTIONAL_SPLIT:
            continue
        name = path.name
        if path.suffix in TEMP_SUFFIXES or any(name.endswith(p) for p in TEMP_NAME_PATTERNS):
            add(rule, "WARN", rel, 0,
                "发现临时/测试残留文件，不在本轮冻结范围内。",
                f"删除 {rel}；测试文件需在下一轮 §8.1 登记后再添加。")
        else:
            add(rule, "WARN", rel, 0,
                "发现未在 §8.1 登记的源码文件（私自扩范围）。",
                f"删除 {rel}，或将该职责并入已登记文件；确需新文件先由 organizer 登记。")

    # 1c. 未登记字符串资源
    if RES_ROOT.exists():
        for path in sorted(RES_ROOT.rglob("strings_*.xml")):
            fname = path.name
            if fname not in RES_PAIR_MAP:
                add(rule, "WARN", rel_of(path), 0,
                    "发现未在 §9.2 登记的 strings_*.xml 资源文件。",
                    "删除或改名为 §9.2 六对文件之一；新模块先登记。")


# ---------------------------------------------------------------------------
# 规则 2：单文件行数 ≤ 260（§2.2）
# ---------------------------------------------------------------------------

def rule_line_count():
    rule = "2 文件行数上限"
    counts = []
    for path in all_kt_files():
        lines = read_lines(path)
        if lines is None:
            continue
        rel = rel_of(path)
        counts.append((len(lines), rel))
        if len(lines) > MAX_FILE_LINES:
            add(rule, "WARN", rel, len(lines),
                f"文件 {len(lines)} 行，超过上限 {MAX_FILE_LINES} 行。",
                "按职责拆分为多个已登记文件；新文件需先在 §8.1 登记。")
    counts.sort(reverse=True)
    top5 = counts[:5]
    if top5:
        add(rule, "PASS", "-", 0,
            "行数 Top5：" + "；".join(f"{n} 行 {r}" for n, r in top5),
            "")


# ---------------------------------------------------------------------------
# 规则 3：写死颜色（§3.1），仅 Tokens.kt / State.kt 允许
# ---------------------------------------------------------------------------

COLOR_RE = [
    re.compile(r"Color\(0x[0-9a-fA-F]+"),
    re.compile(r'"#[0-9A-Fa-f]{6,8}"'),
]
COLOR_ALLOWED = {"core/State.kt", "ui/theme/FocusColors.kt", "ui/theme/FocusGlass.kt", "ui/components/FocusCard.kt"}
# §3.2b 逃生舱：一屏专用的一次性品牌色，允许以文件顶部 `private val` 命名常量声明。
COLOR_DECL_RE = re.compile(r"^\s*private val \w+\s*(:\s*Color)?\s*=\s*Color\(0x[0-9a-fA-F]+\)\s*$")


def rule_hardcoded_color():
    rule = "3 写死颜色"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        if rel in COLOR_ALLOWED:
            continue
        # data/ 与 domain/ 下的 "#RRGGBB" 是强调色标识 / 迁移映射常量，不是 Compose 颜色绘制；
        # 这些文件不引用 Compose Color，不参与写死颜色绘制口径。
        if rel.startswith("data/") or rel.startswith("domain/"):
            continue
        for lineno, raw in code_lines(path):
            if COLOR_DECL_RE.match(raw):
                continue
            for rx in COLOR_RE:
                if rx.search(raw):
                    add(rule, "FAIL", rel, lineno,
                        "出现写死颜色字面量（Color(0x…) / #RRGGBB）。",
                        "颜色一律取自 Tokens.kt 令牌或 st.palette；确属一屏专用品牌色时，"
                        "改为文件顶部 `private val Xxx = Color(0x…)` 命名常量并注释原型行号（§3.2b）。")
                    break


# ---------------------------------------------------------------------------
# 规则 4：写死尺寸（ui/ 下数字.dp / 数字.sp）→ WARN
# ---------------------------------------------------------------------------

SIZE_RE = re.compile(r"(\d+(?:\.\d+)?)\.(dp|sp)\b")
SIZE_WHITELIST_VALUES = {"0", "1"}
# 组件签名默认参数（如 size: Dp = 46.dp）属 §5 冻结签名一部分，豁免
DEFAULT_PARAM_RE = re.compile(r"\b(?:Dp|TextUnit)\s*=\s*\d")


def rule_hardcoded_size():
    rule = "4 写死尺寸"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        if not ui_relative(rel):
            continue
        for lineno, raw in code_lines(path):
            if DEFAULT_PARAM_RE.search(raw):
                continue
            for m in SIZE_RE.finditer(raw):
                value, unit = m.group(1), m.group(2)
                if value in SIZE_WHITELIST_VALUES:
                    continue
                if "Dp.Hairline" in raw:
                    continue
                add(rule, "WARN", rel, lineno,
                    f"出现裸尺寸字面量 {m.group(0)}。",
                    "尺寸应引用 Tokens.kt 令牌（间距/字号/圆角）；0.dp、1.dp、Dp.Hairline 与组件签名默认参数除外。")


# ---------------------------------------------------------------------------
# 规则 5：写死动效（§3.3），仅 Tokens.kt 允许
# ---------------------------------------------------------------------------

MOTION_PATTERNS = [
    # tween/spring 本身是合法动画 API：只有参数里写死时间数字才算违规，
    # 用 Motion.* 令牌取时长的写法必须放行，否则会把"正确的做法"判死。
    ("tween( 写死时长", re.compile(r"\btween\s*\([^)]*\b\d{2,}\b")),
    ("spring( 写死参数", re.compile(r"\bspring\s*\([^)]*\b\d{2,}\b")),
    ("durationMillis", re.compile(r"durationMillis\s*=\s*\d+")),
    ("CubicBezierEasing( 自定义曲线", re.compile(r"\bCubicBezierEasing\s*\(")),
]


def _is_comment_line(raw: str) -> bool:
    """整行是 // 行注释、/* 块注释开头或 KDoc 续行（* 开头）。"""
    s = raw.strip()
    return s.startswith("//") or s.startswith("/*") or s.startswith("*")


def rule_hardcoded_motion():
    rule = "5 写死动效"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        if rel in ("ui/theme/FocusGlass.kt", "ui/theme/FocusTypography.kt", "ui/theme/FocusTheme.kt"):
            continue
        for lineno, raw in code_lines(path):
            if _is_comment_line(raw):
                continue  # KDoc/注释里描述的参数（如 spring(stiffness 420)）不是代码，避免误报
            for label, rx in MOTION_PATTERNS:
                if rx.search(raw):
                    # 只把数字用在 delayMillis（逐项错峰）上的，降级为 WARN：
                    # 时长与曲线本身仍取 Motion 令牌，属可接受的遗留项。
                    if "delayMillis" in raw and label.startswith("tween("):
                        add(rule, "WARN", rel, lineno,
                            "tween 里用了数字做逐项延迟（错峰进场）。",
                            "建议把错峰步长登记为 Motion.staggerMs 后引用，避免屏内写死 45/60 这类数字。")
                        continue
                    add(rule, "FAIL", rel, lineno,
                        f"出现写死动效原语 {label}（曲线/时长唯一来源为 Tokens.kt 的 Motion）。",
                        "改用 Motion.morph / sheetIn / tabIn / pressMs 令牌；"
                        "tween(Motion.xxxMs, easing = Motion.xxx) 这种取令牌的写法是允许的。")


# ---------------------------------------------------------------------------
# 规则 6：重复实现（§5）+ 手搓同类嫌疑
# ---------------------------------------------------------------------------

FUN_DEF_RE = re.compile(
    r"fun\s+(" + "|".join(FROZEN_COMPONENTS) + r")\s*\("
)


def rule_duplicate():
    rule = "6 重复实现"
    defs = {name: [] for name in FROZEN_COMPONENTS}
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        for lineno, raw in code_lines(path):
            m = FUN_DEF_RE.search(raw)
            if m:
                defs[m.group(1)].append((rel, lineno))
    for name, locs in defs.items():
        if len(locs) > 1:
            for rel, lineno in locs:
                add(rule, "FAIL", rel, lineno,
                    f"冻结组件 {name} 定义了 {len(locs)} 次（重复实现）。",
                    "删除本处副本，复用 components/FocusCard.kt / 对应 shell 文件中的唯一实现；缺能力先改清单。")

    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        in_common = rel.startswith("ui/glass/") or rel.startswith("ui/components/")
        lines = code_lines(path)
        text = "\n".join(raw for _, raw in lines)
        for lineno, raw in lines:
            if "clip(CircleShape)" in raw and not in_common:
                add(rule, "WARN", rel, lineno,
                    "手搓圆形裁剪（clip(CircleShape)），疑似自造圆形按钮/头像。",
                    "优先复用 components/FocusCard.kt 的 CircleBtn；若确为装饰圆形，在 components 层沉淀为通用组件。")
            if "RoundedCornerShape(26" in raw:
                add(rule, "WARN", rel, lineno,
                    "写死 26dp 圆角，疑似自造卡片。",
                    "复用 components/FocusCard.kt 的 Card；圆角令牌收口到 ui/theme 令牌。")
        if "background(Color.White)" in text and "clickable(" in text:
            add(rule, "WARN", rel, 0,
                "白底 + clickable 组合，疑似自造可点卡片/行。",
                "复用 PressableRow / Card / CircleBtn，不要在屏幕里自写按压反馈。")


# ---------------------------------------------------------------------------
# 规则 7：计时器单点（§4）
# ---------------------------------------------------------------------------

TIMER_FAIL_PATTERNS = [
    ("delay(1000", re.compile(r"delay\(\s*1000")),
    ("delay(200", re.compile(r"delay\(\s*200")),
    ("递减 left-=", re.compile(r"\bleft\s*-=\s*")),
    ("递减 left--", re.compile(r"\bleft--")),
]
TIMER_WARN_PATTERNS = [
    ("System.currentTimeMillis()", re.compile(r"System\.currentTimeMillis\(\)")),
    ("SystemClock", re.compile(r"\bSystemClock\b")),
]


def rule_timer_single():
    rule = "7 计时器单点"
    timer_drivers = {"core/State.kt", "domain/timer/TimerCoordinator.kt"}
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        in_driver = rel in timer_drivers
        for lineno, raw in code_lines(path):
            if not in_driver:
                for label, rx in TIMER_FAIL_PATTERNS:
                    if rx.search(raw):
                        add(rule, "FAIL", rel, lineno,
                            f"组件内自建计时器（{label}），违反计时引擎单点。",
                            "计时逻辑收口到 State.kt 的 AppState（时间戳 + 总时长重算），组件只读 st.left。")
            if ui_relative(rel):
                for label, rx in TIMER_WARN_PATTERNS:
                    if rx.search(raw):
                        add(rule, "WARN", rel, lineno,
                            f"ui 层直接取系统时钟（{label}），可能绕开单点计时。",
                            "时间来源统一走 State.kt；UI 层只消费状态。")


# ---------------------------------------------------------------------------
# 规则 8：编码红线（§6 / §9.4）
# ---------------------------------------------------------------------------

RED_LINE_PATTERNS = [
    ("GlobalScope", re.compile(r"\bGlobalScope\b"),
     "禁止 GlobalScope；协程作用域跟随生命周期。", "改用 lifecycleScope / rememberCoroutineScope。"),
    ("kotlinx.serialization", re.compile(r"import\s+kotlinx\.serialization"),
     "禁止引入序列化库（tasks 为手写 json 字符串）。", "删除该 import，按 §4 手写拼接。"),
    ("androidx.navigation", re.compile(r"import\s+androidx\.navigation"),
     "禁止 navigation-compose；导航栈用 core/Nav.kt 的 Route。", "删除该 import，改用 Nav.kt 密封类。"),
    ("material-icons", re.compile(r"material-icons(-extended)?"),
     "禁止 material-icons 依赖；图标一律自绘 Ico.*。", "移除该依赖，改用 ui/components/Icons.kt。"),
    ("accompanist", re.compile(r"\baccompanist\b"),
     "禁止 accompanist。", "移除依赖，能力用 Compose 原生实现。"),
    ("dagger", re.compile(r"\bdagger\b"),
     "禁止 Dagger。", "移除依赖，不引入 DI。"),
    ("hilt", re.compile(r"\bhilt\b"),
     "禁止 Hilt。", "移除依赖，不引入 DI。"),
]


def rule_red_lines():
    rule = "8 编码红线"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        lines = code_lines(path)
        text = "\n".join(raw for _, raw in lines)
        for lineno, raw in lines:
            if "!!" in raw:
                add(rule, "FAIL", rel, lineno,
                    "出现 !! 非空断言。",
                    "改为安全调用（?: / let）或显式判空。")
            for label, rx, msg, fix in RED_LINE_PATTERNS:
                if rx.search(raw):
                    add(rule, "FAIL", rel, lineno, msg, fix)
        if "ExperimentalFoundationApi" in text and "@OptIn" not in text:
            add(rule, "FAIL", rel, 0,
                "使用 ExperimentalFoundationApi 但缺少 @OptIn。",
                "在文件或函数上加 @OptIn(ExperimentalFoundationApi::class)。")
        # §9.4：禁止在 Compose 树里硬改 locale
        if "CompositionLocalProvider" in text and "LocalConfiguration" in text:
            add(rule, "FAIL", rel, 0,
                "用 CompositionLocalProvider(LocalConfiguration) 硬改 locale（§9.4 禁止）。",
                "语言切换走 LocaleHelper.wrap + attachBaseContext / activity.recreate()。")


# ---------------------------------------------------------------------------
# 规则 9：依赖与版本（§1）
# ---------------------------------------------------------------------------

DEP_COORD_RE = re.compile(r'"([^"]+)"')


def rule_dependencies():
    rule = "9 依赖与版本"
    app_gradle = ROOT / "app" / "build.gradle.kts"
    root_gradle = ROOT / "build.gradle.kts"
    wrapper = ROOT / "gradle" / "wrapper" / "gradle-wrapper.properties"

    app_text = None
    if app_gradle.exists():
        app_text = app_gradle.read_text(encoding="utf-8", errors="replace")
        m = re.search(r"dependencies\s*\{(.*?)\}", app_text, re.S)
        block = m.group(1) if m else ""
        for coord in DEP_COORD_RE.findall(block):
            if ":" not in coord:
                continue  # 本地文件依赖（files("../libs/xxx.jar")）不是 Maven 坐标
            parts = coord.split(":")
            ga = f"{parts[0]}:{parts[1]}"
            if ga not in DEP_WHITELIST:
                bad = next((p for p in FORBIDDEN_DEP_PARTS if p in coord), None)
                if bad:
                    msg = f"新增违禁依赖 {coord}（命中 {bad}）。"
                    fix = "从 dependencies 删除；规范只允许 §1 白名单。"
                else:
                    msg = f"依赖 {coord} 不在 §1 白名单内。"
                    fix = "删除该依赖；确有必要先在 §1 白名单登记。"
                add(rule, "FAIL", rel_of(app_gradle), 0, msg, fix)

    root_text = None
    if root_gradle.exists():
        root_text = root_gradle.read_text(encoding="utf-8", errors="replace")
        for label, (plugin, expected) in EXPECTED_VERSIONS.items():
            m = re.search(re.escape(plugin) + r'"\)\s*version\s*"([^"]+)"', root_text)
            if m:
                if m.group(1) != expected:
                    add(rule, "FAIL", rel_of(root_gradle), 0,
                        f"{label} 版本被改动：{m.group(1)}（基线 {expected}）。",
                        f"恢复为 {label} {expected}。")
            else:
                add(rule, "WARN", rel_of(root_gradle), 0,
                    f"未在根构建脚本解析到 {label} 版本声明，请人工核对。", "")

    if app_text is not None:
        m = re.search(r"compose-bom:([0-9.]+)", app_text)
        if m and m.group(1) != EXPECTED_BOM:
            add(rule, "FAIL", rel_of(app_gradle), 0,
                f"Compose BOM 版本被改动：{m.group(1)}（基线 {EXPECTED_BOM}）。",
                f"恢复为 {EXPECTED_BOM}。")
        for sdk, expected in EXPECTED_SDK.items():
            m = re.search(sdk + r"\s*=\s*(\d+)", app_text)
            if m and m.group(1) != expected:
                add(rule, "WARN", rel_of(app_gradle), 0,
                    f"{sdk} 被改动：{m.group(1)}（基线 {expected}）。",
                    f"恢复为 {sdk}={expected}。")

    if wrapper.exists():
        wtext = wrapper.read_text(encoding="utf-8", errors="replace")
        m = re.search(r"gradle-([0-9.]+)-bin\.zip", wtext)
        if m and m.group(1) != EXPECTED_GRADLE:
            add(rule, "WARN", rel_of(wrapper), 0,
                f"Gradle 版本被改动：{m.group(1)}（基线 {EXPECTED_GRADLE}）。",
                f"恢复为 Gradle {EXPECTED_GRADLE}。")


# ---------------------------------------------------------------------------
# 规则 10：可访问性（§6.7）
# ---------------------------------------------------------------------------

A11Y_RE = re.compile(r"\b(Icon|Image|Canvas)\s*\(")


def rule_accessibility():
    rule = "10 可访问性"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        lines = read_lines(path)
        if lines is None:
            continue
        for i, raw in enumerate(lines):
            if A11Y_RE.search(raw):
                block = "\n".join(lines[i:i + 9])
                if "contentDescription" not in block:
                    add(rule, "WARN", rel, i + 1,
                        f"{A11Y_RE.search(raw).group(1)} 调用缺少 contentDescription。",
                        "传 contentDescription；装饰性图标传 null，并确认按钮可点区域 ≥ 44dp。")


# ---------------------------------------------------------------------------
# 规则 11：关键实现存在性（§5 / §6.8）
# ---------------------------------------------------------------------------

def rule_key_existence():
    rule = "11 关键实现存在性"

    appshell = SRC_BASE / "ui/shell/AppShell.kt"
    if appshell.exists():
        text = "\n".join(read_lines(appshell) or [])
        if "BackHandler" not in text:
            add(rule, "FAIL", "ui/shell/AppShell.kt", 0,
                "AppShell 缺少 BackHandler，返回键无法正确回退。",
                "在 AppShell 内按 Route 栈注册 BackHandler，处理返回。")

    cluster = SRC_BASE / "ui/shell/BottomDock.kt"
    if cluster.exists():
        text = "\n".join(read_lines(cluster) or [])
        if "navigationBars" not in text:
            add(rule, "FAIL", "ui/shell/BottomDock.kt", 0,
                "底部组件未消费 WindowInsets.navigationBars，手势条会遮挡。",
                "底部区域加 navigationBars insets 内边距。")

    icon_files = [SRC_BASE / "ui/components/Icons.kt"]
    combined = []
    for f in icon_files:
        if f.exists():
            combined.extend(read_lines(f) or [])
    itext = "\n".join(combined)
    missing = [name for name in ICON_NAMES if not re.search(r"\b" + re.escape(name) + r"\b", itext)]
    if missing:
        add(rule, "FAIL", "ui/components/Icons.kt", 0,
            f"自绘图标缺 {len(missing)} 个：{', '.join(missing)}。",
            "按 §5 全表补齐 Ico.<Name>（Canvas/Path，tint 可传）。")


# ---------------------------------------------------------------------------
# 规则 12：持久化收口（§4）—— ui/ 禁止 SharedPreferences
# ---------------------------------------------------------------------------

def rule_persistence_scope():
    rule = "12 持久化收口"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        if not ui_relative(rel):
            continue
        for lineno, raw in code_lines(path):
            if "SharedPreferences" in raw:
                add(rule, "FAIL", rel, lineno,
                    "ui 层直接使用 SharedPreferences，持久化越界。",
                    "持久化只允许在 core/State.kt；UI 层通过 AppState 读写。")


# ---------------------------------------------------------------------------
# 规则 13：material 图标引用（§1）—— ui/ 禁止 Icons.*
# ---------------------------------------------------------------------------

MATERIAL_ICON_RE = re.compile(r"\bIcons\.(Rounded|Default|Filled|Outlined|AutoMirrored|TwoTone|Sharp)\b")
MATERIAL_ICON_ANY_RE = re.compile(r"\bIcons\.")


def rule_material_icons():
    rule = "13 material 图标混用"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        if not ui_relative(rel):
            continue
        for lineno, raw in code_lines(path):
            if MATERIAL_ICON_RE.search(raw):
                add(rule, "FAIL", rel, lineno,
                    "引用 material 图标 Icons.*（与自绘 Ico.* 两套混用）。",
                    "改用 ui/components/Icons.kt 的 Ico.<Name>；不要 import material.icons。")
            elif MATERIAL_ICON_ANY_RE.search(raw):
                add(rule, "FAIL", rel, lineno,
                    "出现 Icons. 限定符，疑似 material 图标引用。",
                    "改用 Ico.* 自绘图标；若为自绘对象请统一命名为 Ico。")


# ---------------------------------------------------------------------------
# 规则 14：符号弱校验（尽力而为，WARN）
# ---------------------------------------------------------------------------

SYMBOL_CHECKS = {
    "@Composable": (re.compile(r"@Composable"), "Composable"),
    "Modifier": (re.compile(r"\bModifier\b"), "Modifier"),
    "Color": (re.compile(r"\bColor\b"), "Color"),
    "Dp": (re.compile(r"\bDp\b"), "Dp"),
    "dp": (re.compile(r"\.dp\b"), "dp"),
    "sp": (re.compile(r"\.sp\b"), "sp"),
    "LaunchedEffect": (re.compile(r"\bLaunchedEffect\b"), "LaunchedEffect"),
    "remember": (re.compile(r"\bremember\b"), "remember"),
}
DEF_RE = re.compile(r"(?:fun|val|var|class|object|interface)\s+(\w+)")


def rule_symbol_imports():
    rule = "14 符号引用弱校验"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        lines = read_lines(path)
        if lines is None:
            continue
        text = "\n".join(lines)
        imports = {ln.strip().split(".")[-1] for ln in lines if ln.strip().startswith("import ")}
        defined = set(DEF_RE.findall(text))
        for sym, (rx, suffix) in SYMBOL_CHECKS.items():
            fqn_ref = re.search(r"[\w.]+\." + re.escape(suffix) + r"\b", text)
            if rx.search(text) and suffix not in imports and suffix not in defined and not fqn_ref:
                add(rule, "WARN", rel, 0,
                    f"用到 {sym} 但既无 import 也未在本文件定义（疑似漏导包，尽力而为，可能漏报）。",
                    f"补充 import（如 androidx.compose.runtime.{suffix}）；若为自定义符号请确认拼写。")


# ---------------------------------------------------------------------------
# 规则 22：painterResource 禁用 mipmap（R23 热修：adaptive-icon XML 崩溃根因）
# ---------------------------------------------------------------------------

PAINTER_RESOURCE_RE = re.compile(r"painterResource\s*\(")


def rule_painter_mipmap():
    rule = "22 painterResource 禁用 mipmap"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        for lineno, raw in code_lines(path):
            if PAINTER_RESOURCE_RE.search(raw) and "R.mipmap." in raw:
                add(rule, "FAIL", rel, lineno,
                    "painterResource 直接引用 R.mipmap.*：API26+ 会解析到 adaptive-icon XML，"
                    "Compose 仅支持 VectorDrawable / 位图，抛 IllegalArgumentException 闪退。",
                    "预览位图放 res/drawable-nodpi，改引 R.drawable.ic_onb_*；mipmap 只留给 Manifest alias。")


# ---------------------------------------------------------------------------
# 规则 15：中文泄漏（§9.1 / §9.6）—— 非注释行不得出现 CJK
# ---------------------------------------------------------------------------

def _strip_line_comment(line: str) -> str:
    """去掉行尾 // 注释（不处理字符串内的 //，尽力而为）。"""
    idx = line.find("//")
    return line if idx < 0 else line[:idx]


# §9.1 文案边界（本规则口径，必须与 docs/LINT_TRIAGE.md 一致）：
#
# 需要走 strings 资源（面向用户、会渲染到界面）的入口：
#   Compose 的 Text("…")/text="…"、placeholder="…"、contentDescription="…"；
#   框架对话框的 setTitle/setMessage/setPositiveButton/setNegativeButton(…)。
# 这些位置出现中文 = 真违规，必须由源码收口。
#
# 允许出现在代码里的中文（内部消息，不渲染到界面）：
#   (a) 异常 / 断言消息：throw …、require(…)、check(…)、error(…)、assert(…)、
#       fail(…) 以及异常构造器（IllegalArgumentException 等）——字符串只进
#       崩溃栈 / 断言，不显示给用户；典型例：core/Json.kt 解析器 fail("期望 ',' 或 ']'")。
#   (b) 日志消息：Log.x / WarnLog.x / Logger.x / println(…)——字符串只进 logcat，
#       不面向用户；典型例：core/*Repository.kt 迁移坏行时的 WarnLog.w(TAG, "跳过…")。
#
# 判定为行级尽力而为：一行内只要命中上述内部调用上下文，该行 CJK 即放行；
# 若同一行混写 UI 渲染入口与内部调用，仍按内部上下文放行（误报风险已知，
# 由人工在 triage 复核）。
INTERNAL_EXCEPTION_RE = re.compile(
    r"\bthrow\b"
    r"|\b(?:require|check|error|assert|fail)\s*\("
    r"|\b(?:IllegalArgumentException|IllegalStateException|RuntimeException|Exception)\s*\("
)
INTERNAL_LOG_RE = re.compile(
    r"\b(?:Log|WarnLog|Logger)\s*\.\s*[wdiev]\s*\("
    r"|\bprintln\s*\("
    r"|\bprint\s*\("
)


def is_internal_context(code: str) -> bool:
    """该行是否处于「内部异常 / 日志」上下文（允许中文）。"""
    return bool(INTERNAL_EXCEPTION_RE.search(code) or INTERNAL_LOG_RE.search(code))


def check_cjk_lines(rel: str, lines: list[str]) -> None:
    """对给定源码行序列跑规则 15，命中即追加到 findings。"""
    rule = "15 中文泄漏"
    in_block = False
    for lineno, raw in enumerate(lines, start=1):
        stripped = raw.strip()
        if in_block:
            if "*/" in stripped:
                in_block = False
            continue
        if stripped.startswith("/*"):
            if "*/" not in stripped:
                in_block = True
            continue
        if stripped.startswith("//") or stripped.startswith("*"):
            continue
        code = _strip_line_comment(raw)
        if rel == "core/LocaleHelper.kt":
            for lit in LOCALE_DATE_PATTERNS:
                code = code.replace(lit, "")
        # 本地化引言目录（#13 §1.7）：ZH/EN 文案是唯一允许携带 CJK 字符串的领域素材文件。
        if rel == "domain/usecase/QuoteCatalog.kt":
            continue
        if CJK_RE.search(code):
            if is_internal_context(code):
                continue  # 内部异常 / 日志消息，允许中文（口径见上方注释）
            snippet = code.strip()[:60]
            add(rule, "FAIL", rel, lineno,
                f"非注释行出现中文：{snippet}",
                "文案走 strings 资源（stringResource(R.string.xxx)）；中文只允许出现在注释里。")


def rule_cjk_leak():
    rule = "15 中文泄漏"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        lines = read_lines(path)
        if lines is None:
            continue
        check_cjk_lines(rel, lines)


# ---------------------------------------------------------------------------
# 规则 16：文案字面量直出（§9.1）
# ---------------------------------------------------------------------------

# 捕获渲染入口后的引号字面量；分组顺序与入口一一对应。
LITERAL_TEXT_RE = re.compile(
    r'(?:Text\(\s*"([^"]*)"'
    r'|text\s*=\s*"([^"]*)"'
    r'|contentDescription\s*=\s*"([^"]*)"'
    r'|placeholder\s*=\s*"([^"]*)")'
)
# 剪贴板 / 元数据入口：其字符串是 clip 标签，不渲染到界面，不算文案直出。
CLIP_META_RE = re.compile(r"\bnewPlainText\s*\(|\bnewHtmlText\s*\(|\bClipData\.")


def _literal_is_copy(literal: str) -> bool:
    """字面量是否为需要本地化的文案：含中文或拉丁字母；纯数字 / 空白 / 空串不算。"""
    if CJK_RE.search(literal):
        return True
    return bool(re.search(r"[A-Za-z]", literal))


def check_literal_text_lines(rel: str, lines: list[str]) -> None:
    """对给定源码行序列跑规则 16，命中即追加到 findings。"""
    rule = "16 文案字面量直出"
    for lineno, raw in enumerate(lines, start=1):
        if _is_comment_line(raw):
            continue
        m = LITERAL_TEXT_RE.search(raw)
        if not m:
            continue
        if CLIP_META_RE.search(raw):
            continue  # 剪贴板元数据标签，不是界面文案
        literal = next(g for g in m.groups() if g is not None)
        if not _literal_is_copy(literal):
            continue  # 纯数字 / 空占位值无需字符串资源
        add(rule, "FAIL", rel, lineno,
            "文案/说明文字以字符串字面量直出。",
            "改用 stringResource(R.string.xxx)（数量用 pluralStringResource）；占位符资源组装。")


def rule_literal_text():
    rule = "16 文案字面量直出"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        check_literal_text_lines(rel, read_lines(path) or [])


# ---------------------------------------------------------------------------
# 规则 17：中英资源键一致性（§9.2 / §9.6）
# ---------------------------------------------------------------------------

def parse_res_keys(path: Path):
    if not path.exists():
        return None
    text = "\n".join(read_lines(path) or [])
    keys = set(re.findall(r'<string\s+name="([^"]+)"', text))
    keys |= set(re.findall(r'<plurals\s+name="([^"]+)"', text))
    return keys


def rule_resource_parity():
    rule = "17 中英资源键一致性"
    for fname, owner, _ in RES_PAIRS:
        zh = RES_ROOT / "values" / fname
        en = RES_ROOT / "values-en" / fname
        if not zh.exists():
            add(rule, "FAIL", rel_of(zh), 0,
                f"中文资源文件缺失（owner={owner}）。",
                f"创建 values/{fname}，补齐 §9.2 对应文案。")
        if not en.exists():
            add(rule, "FAIL", rel_of(en), 0,
                f"英文资源文件缺失（owner={owner}）。",
                f"创建 values-en/{fname}，键集合与中文侧完全一致。")
        if zh.exists() and en.exists():
            zh_keys = parse_res_keys(zh)
            en_keys = parse_res_keys(en)
            only_zh = sorted(zh_keys - en_keys)
            only_en = sorted(en_keys - zh_keys)
            if only_zh:
                add(rule, "FAIL", rel_of(en), 0,
                    f"英文侧缺键 {len(only_zh)} 个：{', '.join(only_zh)}。",
                    "在 values-en 同名文件补齐对应英文键，键集合两侧必须完全相同。")
            if only_en:
                add(rule, "FAIL", rel_of(zh), 0,
                    f"中文侧缺键 {len(only_en)} 个：{', '.join(only_en)}。",
                    "在 values 同名文件补齐对应中文键，键集合两侧必须完全相同。")


# ---------------------------------------------------------------------------
# 规则 18：资源键前缀（§9.2）→ WARN
# ---------------------------------------------------------------------------

def rule_resource_prefix():
    rule = "18 资源键前缀"
    for fname, owner, prefixes in RES_PAIRS:
        for subdir, side in (("values", "中"), ("values-en", "英")):
            path = RES_ROOT / subdir / fname
            if not path.exists():
                continue
            keys = parse_res_keys(path)
            for key in sorted(keys):
                if not any(key.startswith(p) for p in prefixes):
                    add(rule, "WARN", rel_of(path), 0,
                        f"键 {key} 不符合 {fname} 允许前缀 {('/'.join(prefixes))}（{side}侧）。",
                        "按 §9.2 改键名前缀，避免并行开发同名覆盖。")


# ---------------------------------------------------------------------------
# 规则 19：硬编码日期 / 单位（§9.3）
# ---------------------------------------------------------------------------

DATE_FMT_RE = re.compile(r"\bSimpleDateFormat\s*\(")
# 日期/时长硬编码：数字+月（如 12月）、分钟、min；LocaleHelper 内的日期 pattern 由 §9.3 允许
HARDCODE_UNIT_RE = re.compile(r'"[^"]*(?:\d+\s*月|分钟|\bmin\b)[^"]*"')
# §9.3 允许集中在 LocaleHelper 的日期 pattern 字面量（非用户文案）
LOCALE_DATE_PATTERNS = ('"M月d日"', '"yyyy年M月d日"')


def rule_hardcoded_date_unit():
    rule = "19 硬编码日期/单位"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        in_locale_helper = rel == "core/LocaleHelper.kt"
        for lineno, raw in code_lines(path):
            if DATE_FMT_RE.search(raw) and not in_locale_helper:
                add(rule, "FAIL", rel, lineno,
                    "代码内直接 SimpleDateFormat，日期格式化未收口到 LocaleHelper。",
                    "日期/星期/月份格式化统一放到 core/LocaleHelper.kt，屏幕文件只调用。")
            if HARDCODE_UNIT_RE.search(raw):
                add(rule, "FAIL", rel, lineno,
                    "硬编码日期/时长单位字面量（月 / 分钟 / min）。",
                    "时长/日期走带占位符的字符串资源（%1$d 分钟 / %1$d min），不要拼字符串。")


# ---------------------------------------------------------------------------
# 规则 20：letterSpacing 收口（§9.5）—— ui/ 禁止
# ---------------------------------------------------------------------------

def check_letter_spacing_lines(rel: str, lines: list[str]) -> None:
    """对给定源码行序列跑规则 20，命中即追加到 findings。"""
    rule = "20 letterSpacing 收口"
    if not ui_relative(rel):
        return
    # ui/theme 是排版令牌树本身：字距档位在令牌源内定义，不受 ui 层直写字距约束。
    if rel.startswith("ui/theme/"):
        return
    for lineno, raw in enumerate(lines, start=1):
        # 允许消费 Type.letterSpacing(lang) / Type.spacing(...) 这类令牌入口；
        # 只封禁在 ui 层“直接给字距赋值”的写法（数字或字面量）。
        if "letterSpacing" not in raw:
            continue
        if "letterSpacing =" not in raw and "letterSpacing=" not in raw:
            continue
        if re.search(r"Type\.(letterSpacing|spacing)\s*\(", raw):
            continue
        add(rule, "FAIL", rel, lineno,
            "ui 层直接给 letterSpacing 赋值（字距只允许在 Tokens.Type 内按语言两套取值）。",
            "改为 TextStyle(letterSpacing = Type.letterSpacing(st.lang))，或删除该参数。")


def rule_letter_spacing():
    rule = "20 letterSpacing 收口"
    for path in all_kt_files():
        rel = str(path.relative_to(SRC_BASE))
        check_letter_spacing_lines(rel, read_lines(path) or [])


# ---------------------------------------------------------------------------
# 规则 21：语言切换链路存在性（§9.4）
# ---------------------------------------------------------------------------

def rule_language_chain():
    rule = "21 语言切换链路"
    main = SRC_BASE / "MainActivity.kt"
    if main.exists():
        text = "\n".join(read_lines(main) or [])
        if "attachBaseContext" not in text:
            add(rule, "FAIL", "MainActivity.kt", 0,
                "MainActivity 缺少 attachBaseContext，语言包裹未挂载。",
                "重写 attachBaseContext，调用 LocaleHelper.wrap(baseContext, st.lang)。")
        if "LocaleHelper" not in text:
            add(rule, "FAIL", "MainActivity.kt", 0,
                "MainActivity 未引用 LocaleHelper。",
                "通过 LocaleHelper.wrap 包裹 Context；禁止 Compose 树内硬改 locale。")

    settings = SRC_BASE / "ui/screens/SettingsScreen.kt"
    if settings.exists():
        text = "\n".join(read_lines(settings) or [])
        if "setLang" not in text:
            add(rule, "FAIL", "ui/screens/SettingsScreen.kt", 0,
                "设置页缺少语言切换（setLang）调用。",
                "提供 跟随系统 / 中文 / English 三选一，切换后更新 AppState.lang 并 activity.recreate()。")


# ---------------------------------------------------------------------------
# 汇总：按 owner
# ---------------------------------------------------------------------------

def summarize_by_owner():
    by = {}
    for owner in OWNER_ORDER:
        by[owner] = {
            "files": [],
            "missing": [],
            "over_limit": [],
            "fail": 0,
            "warn": 0,
            "strings_zh": 0,
            "strings_en": 0,
        }
    for rel, owner in REGISTERED:
        entry = by[owner]
        entry["files"].append(rel)
        if not (SRC_BASE / rel).exists():
            entry["missing"].append(rel)

    # 资源键数统计
    for fname, owner, _ in RES_PAIRS:
        zh = parse_res_keys(RES_ROOT / "values" / fname)
        en = parse_res_keys(RES_ROOT / "values-en" / fname)
        if zh is not None:
            by[owner]["strings_zh"] += len(zh)
        if en is not None:
            by[owner]["strings_en"] += len(en)

    for f in findings:
        sev = f["severity"]
        owner = None
        for rel, o in REGISTERED_MAP.items():
            if f["file"] == rel or f["file"].endswith("/" + rel):
                owner = o
                break
        if owner is None:
            for fname, o, _ in RES_PAIRS:
                if fname in f["file"]:
                    owner = o
                    break
        if owner is None:
            if f["file"].startswith("core/"):
                owner = "Foundation"
            elif f["file"].startswith("ui/shell/"):
                owner = "Shell"
            elif f["file"].startswith("ui/"):
                for rel, o in REGISTERED_MAP.items():
                    if f["file"].startswith(rel.rsplit("/", 1)[0] + "/"):
                        owner = o
                        break
        if owner in by:
            if sev == "FAIL":
                by[owner]["fail"] += 1
            elif sev == "WARN":
                by[owner]["warn"] += 1
        if sev == "FAIL" and f["line"] > MAX_FILE_LINES:
            for o in by.values():
                if f["file"] in o["files"]:
                    o["over_limit"].append(f["file"])

    glyph_split = False
    return by, glyph_split


# ---------------------------------------------------------------------------
# 人工验收清单（无法静态校验项）
# ---------------------------------------------------------------------------

MANUAL_CHECKLIST = [
    "合并动效正反向可逆：胶囊/导航在展开与收起之间来回滚动，start/end/bottom/height 四个量平滑往返，无跳变、无卡帧。",
    "合并动效视觉一致性：展开/收起两态与 HTML 原型逐值对照（88/14/72、64/14、86/92/64、56dp 阈值）。",
    "主题色联动：切换 12 色主题后，强调色、色环、按钮、onAccent 文字对比度全部联动，无残留旧色。",
    "五个 tab 全部可达：Onboarding/Dashboard/Tasks/Activity/Settings 路径通；BackHandler 按栈正确回退，无死链。",
    "任务卡配色固定：今日/即将到期/全部/已完成 四色不随主题变化。",
    "tab 入场动效：alpha 0.35→1 + translateY 8dp→0，220ms，未用淡入淡出替代。",
    "按压反馈一致性：0.96 缩放 / 0.98 行反馈全局统一，无各屏自写 clickable 反馈。",
    "按钮可点区域 ≥ 44dp；装饰图标 contentDescription 为 null。",
    "后台恢复：计时离开后台再回来，按开始时间戳 + 总时长重算 left，不跳秒、不多扣。",
    "原型对照自检：视觉/交互/动效逐条对照 focus-app.html，差异写入 docs/README.md。",
    "未实现范围（§8.2）：详情/搜索/各编辑弹层/年度概览均无半成品入口，Route.Detail 未注册跳转。",
    "编译声明诚实性：未实际执行 ./gradlew assembleDebug 不得声称已编译通过/已运行。",
    "语言切换即时生效：切换语言后整体刷新（底栏、胶囊副标题、日期、星期、空态文案），无残留旧语言。",
    "英文排版不截断：底栏三 tab（Dashboard/Tasks/Activity）完整显示；长文案 weight(1f)+maxLines(2)+Ellipsis，未缩字号。",
    "中英双跑：引导/仪表板/任务总览/任务子页/活动/设置/计时面板/底栏收起态，无空文案、无中英混排。",
    "数量复数：plurals 英文侧单复数正确；中文侧 %1$d 拼接符合习惯。",
]


# ---------------------------------------------------------------------------
# 输出
# ---------------------------------------------------------------------------

def run_checks():
    rule_inventory()
    rule_line_count()
    rule_hardcoded_color()
    rule_hardcoded_size()
    rule_hardcoded_motion()
    rule_duplicate()
    rule_timer_single()
    rule_red_lines()
    rule_dependencies()
    rule_accessibility()
    rule_key_existence()
    rule_persistence_scope()
    rule_material_icons()
    rule_symbol_imports()
    rule_cjk_leak()
    rule_literal_text()
    rule_resource_parity()
    rule_resource_prefix()
    rule_hardcoded_date_unit()
    rule_letter_spacing()
    rule_language_chain()
    rule_painter_mipmap()


def severity_counts():
    fail = sum(1 for f in findings if f["severity"] == "FAIL")
    warn = sum(1 for f in findings if f["severity"] == "WARN")
    return fail, warn


def print_human(by, glyph_split):
    fail, warn = severity_counts()
    print("=" * 78)
    print(" FocusApp 规范闸门 · 静态检查报告")
    print(f" 工程根：{ROOT}")
    print(f" 时间：{datetime.now().strftime('%Y-%m-%d %H:%M:%S')}")
    print("=" * 78)

    rules = {}
    for f in findings:
        rules.setdefault(f["rule"], []).append(f)

    for rule, items in rules.items():
        fails = [x for x in items if x["severity"] == "FAIL"]
        warns = [x for x in items if x["severity"] == "WARN"]
        status = "FAIL" if fails else ("WARN" if warns else "PASS")
        print(f"\n【{rule}】  {status}")
        for x in items:
            loc = f"{x['file']}:{x['line']}" if x["line"] else x["file"]
            print(f"  {x['severity']:<5} {loc}")
            print(f"        问题：{x['message']}")
            if x["fix"]:
                print(f"        怎么改：{x['fix']}")

    print("\n" + "-" * 78)
    print(" 汇总表（按 owner）")
    print("-" * 78)
    print(f" {'Owner':<10}{'文件':<6}{'缺失':<6}{'超行':<6}{'FAIL':<6}{'WARN':<6}{'strings 中/英':<14}说明")
    for owner, e in by.items():
        note = ""
        if glyph_split and owner == "Foundation":
            note = "图标数据已拆分到 Glyphs.kt"
        miss = len(e["missing"])
        over = len(e["over_limit"])
        strings = f"{e['strings_zh']}/{e['strings_en']}"
        print(f" {owner:<10}{len(e['files']):<6}{miss:<6}{over:<6}{e['fail']:<6}{e['warn']:<6}{strings:<14}{note}")
        for rel in e["missing"]:
            print(f"      · 缺失：{rel}")

    print("\n" + "-" * 78)
    print(f" 结论：FAIL {fail} 项，WARN {warn} 项；" +
          ("退出码 1（存在违规，闸门未通过）" if fail else "退出码 0（无 FAIL）"))
    print("-" * 78)
    print("\n 无法静态校验项（人工验收清单）：")
    for i, item in enumerate(MANUAL_CHECKLIST, 1):
        print(f"  {i:>2}. {item}")


def build_json(by, glyph_split):
    fail, warn = severity_counts()
    rules = {}
    for f in findings:
        rules.setdefault(f["rule"], []).append(f)
    rules_out = []
    for rule, items in rules.items():
        status = "FAIL" if any(x["severity"] == "FAIL" for x in items) else (
            "WARN" if any(x["severity"] == "WARN" for x in items) else "PASS")
        rules_out.append({"rule": rule, "status": status, "count": len(items)})
    return {
        "root": str(ROOT),
        "generated_at": datetime.now().isoformat(timespec="seconds"),
        "summary": {"fail": fail, "warn": warn, "exit_code": 1 if fail else 0},
        "glyph_split": glyph_split,
        "rules": rules_out,
        "findings": findings,
        "by_owner": by,
        "manual_checklist": MANUAL_CHECKLIST,
    }


def main():
    run_checks()
    by, glyph_split = summarize_by_owner()
    fail, _ = severity_counts()
    if "--json" in sys.argv:
        print(json.dumps(build_json(by, glyph_split), ensure_ascii=False, indent=2))
    else:
        print_human(by, glyph_split)
    sys.exit(1 if fail else 0)


if __name__ == "__main__":
    main()
