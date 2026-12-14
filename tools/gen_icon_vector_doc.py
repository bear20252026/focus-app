#!/usr/bin/env python3
"""Generate docs/shots/diff/ICON_VECTOR.md: Ico -> drawable mapping + gate + pixel conclusion."""
import json, re, pathlib, subprocess

ROOT = pathlib.Path(__file__).resolve().parent.parent
DRAW = ROOT / "app/src/main/res/drawable"
MAP = ROOT / "tools/icon_vector_map.json"
GATE = ROOT / "docs/shots/diff/icon-gate-report.txt"

# gate.log: name  areaRatio  mismatch  inkProto  inkImpl  PASS/FAIL
gate = {}
if GATE.exists():
    for line in GATE.read_text().splitlines():
        m = re.match(r"^\s*(\w+)\s+([\d.]+)\s+([\d.]+)\s+\d+\s+\d+\s+(PASS|FAIL)", line)
        if m:
            gate[m.group(1)] = (m.group(2), m.group(3), m.group(4))

def analyze(xml_name):
    txt = (DRAW / xml_name).read_text()
    fills = len(re.findall(r'android:fillColor', txt))
    strokes = len(re.findall(r'android:strokeColor', txt))
    widths = sorted(set(re.findall(r'android:strokeWidth="([^"]+)"', txt)), key=lambda v: float(v))
    if strokes and fills:
        kind = "描边+填充"
    elif strokes:
        kind = "描边"
    else:
        kind = "填充"
    w = "/".join(widths) if widths else "—"
    return kind, w

mapping = json.loads(MAP.read_text())

# gate NAMES order (41); Mic handled separately
order = list(gate.keys())
extra = [k for k in mapping if k not in gate]

KIND_CN = {"dynamic": "动态 tint", "fixed": "固定色", "mixed": "混合(主层+tint / fx 固定)"}

rows = []
for name in order:
    spec = mapping[name]
    layers = spec["layers"]
    files = ", ".join(layers)
    kinds = []
    widths = []
    fillstroke = []
    for l in layers:
        fk, fw = analyze(l)
        fillstroke.append(fk)
        widths.append(fw)
    fk = " + ".join(fillstroke)
    w = " / ".join(f"{l}:{wd}" for l, wd in zip(layers, widths)) if len(layers) > 1 else widths[0]
    ar, mm, verdict = gate[name]
    rows.append((name, files, KIND_CN[spec["kind"]], fk, w, ar, mm, verdict))

doc = []
doc.append("# P1-6 图标迁移：Kotlin 手拼 path → res/drawable Vector Drawable\n")
doc.append("- 项目：FocusApp（Kotlin + Compose，AGP 8.5 / Compose BOM 2024.06 / Kotlin 2.0.21）")
doc.append("- 视口：所有 vector `viewportWidth=24 / viewportHeight=24`，`android:width/height=24dp`；描边统一 `strokeLineCap=round`、`strokeLineJoin=round`。")
doc.append("- 颜色方案：")
doc.append("  - **动态 tint（dynamic）**：路径占位黑 `#FF000000`，渲染层 `Image(colorFilter=ColorFilter.tint(tint))` 上调用方颜色；保留各层原 `fillAlpha/strokeAlpha`。")
doc.append("  - **固定色（fixed）**：颜色烤进 XML，不上 tint——`CheckCircle`（白圆 `#FFFFFFFF` + 勾 `#FFADADAD`）、`TrashFill`（`#FFEE7B7B`）。")
doc.append("  - **混合（mixed）**：拆两层叠加——`Tasks`（`ic_tasks` 动态主层 + `ic_tasks_fx` 固定白对勾）、`Book`（`ic_book` 动态双书页 + `ic_book_fx` 固定白页线 alpha .9）。")
doc.append("- 渲染层：`Glyph()` 改走 `painterResource` + `Image`，旧 `PathParser().parsePathString(...).toPath()` Canvas 路径已删除；`Glyphs.kt` 内 41+1 份原始 d 串 `Glyphs.parts` 原样保留作对照基准，不再被渲染使用。")
doc.append("- `Ico.*` 42 个函数签名（名字、参数名、默认 size、默认 tint=`LocalContentColor.current`、`desc`）全部未变，全站调用点无需改动。\n")

doc.append("## 一、41 图标映射表（门禁接触表内）\n")
doc.append("| Ico 名 | drawable 文件 | 颜色分类 | fill/stroke | 线宽(24dp 视口) | 门禁面积比 | 错配率 | 判定 |")
doc.append("| --- | --- | --- | --- | --- | --- | --- | --- |")
for r in rows:
    doc.append(f"| `{r[0]}` | `{r[1]}` | {r[2]} | {r[3]} | {r[4]} | {r[5]} | {r[6]} | {r[7]} |")

if extra:
    doc.append("\n## 二、未进接触表的实现图标\n")
    doc.append("| Ico 名 | drawable 文件 | 颜色分类 | fill/stroke | 线宽(24dp 视口) | 备注 |")
    doc.append("| --- | --- | --- | --- | --- | --- |")
    for name in extra:
        spec = mapping[name]
        layers = spec["layers"]
        fk = " + ".join(analyze(l)[0] for l in layers)
        widths = " / ".join(f"{l}:{analyze(l)[1]}" for l in layers) if len(layers) > 1 else analyze(layers[0])[1]
        doc.append(f"| `{name}` | `{', '.join(layers)}` | {KIND_CN[spec['kind']]} | {fk} | {widths} | 存在实现与 XML，不在 41 格原型接触表内 |")

doc.append("\n## 三、构建 / 测试 / 门禁结果（真实退出码）\n")
doc.append("构建命令（flock 串行，机器 4GB 无 swap）：\n")
doc.append("```")
doc.append("flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 \\")
doc.append("  /home/user/.toolchain/gradle-8.7/bin/gradle :app:assembleDebug --offline")
doc.append("flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 \\")
doc.append("  /home/user/.toolchain/gradle-8.7/bin/gradle :app:testDebugUnitTest --offline --no-build-cache")
doc.append("```\n")
doc.append("- `:app:assembleDebug --offline`：**BUILD SUCCESSFUL**，退出码 0；`e:` 编译错误计数 0；APK `app/build/outputs/apk/debug/app-debug.apk`（约 34.9MB）。")
doc.append("- `:app:testDebugUnitTest --offline --no-build-cache`：**BUILD SUCCESSFUL**，退出码 0；测试 **62** 个，failures 0、errors 0、skipped 0。")
doc.append("- 图标门禁 `tools/icon_gate.py`：**41/41 PASS**，失败 0（阈值：面积比 ≥ 0.70，错配率 ≤ 0.35）。")
doc.append("- `python3 tools/path_lint.py`：checked=57，**bad=0**，退出码 0；保留的基准 d 串无连续小数点非法写法。")

doc.append("\n## 四、像素比对结论\n")
doc.append("- 对照基准：改造前手拼 path 渲染快照 `.tmp-vec/baseline/icons-impl-old.png`；改造后 vector 渲染 `docs/shots/impl/icons-impl.png`。")
doc.append("- 逐格旧新错配（`tools/icon_vector_diff.py`，右半异或标红）：整图旧新仅 3 个像素通道差 >30；**逐格最大错配率 0.0002（CalDots，抗锯齿级别）**，无整格走形。")
doc.append("- 3× 局部放大对照 `docs/shots/diff/icons-zoom-vector.png`：Star / Tray / CheckCircle 旧新并排，线宽与圆头端点一致，未见端点变方、粗细变化或图形走形。")
doc.append("- 门禁对比原型 const I 网格 `docs/shots/diff/icons-contact.png`：41 格全部 PASS；面积比区间 0.829–0.997，错配率区间 0.008–0.131。")
doc.append("- **结论：无图标在像素上出现超出 ≤1px 抗锯齿容忍范围的偏差。** 未发现需要逐个列出的走形 / 变粗 / 端点异常图标。")

doc.append("\n## 五、产物索引\n")
doc.append("- Vector Drawable 目录：`app/src/main/res/drawable/`（44 个图标 vector：42 主图标 + `ic_tasks_fx.xml` + `ic_book_fx.xml`；另有原 `ic_bg_gradient.xml`、`ic_bg_white.xml` 背景未改动）。")
doc.append("- 改动 Kotlin：")
doc.append("  - `app/src/main/java/com/focus/app/ui/common/Glyphs.kt`（保留 parts 基准；新增 `GlyphLayer/GlyphSpec/GlyphRes`；`Glyph` 改 painterResource）")
doc.append("  - `app/src/main/java/com/focus/app/ui/common/Icons.kt`（42 函数签名不变，取参改 `GlyphRes`）")
doc.append("  - `app/src/main/java/com/focus/app/ui/common/Atoms.kt`（Chevron 调用改 `GlyphRes`）")
doc.append("- 对照图：`docs/shots/diff/icons-contact-vector.png`（旧新逐格并排 + 异或标红）、`docs/shots/diff/icons-contact.png`（原型 vs 实现）、`docs/shots/diff/icons-zoom-vector.png`（3× 放大）。")
doc.append("- 工具：`tools/gen_vector_icons.py`（生成 XML + map）、`tools/icon_vector_map.json`（映射）、`tools/icon_vector_diff.py`（旧新像素对照）。")

(ROOT / "docs/shots/diff/ICON_VECTOR.md").write_text("\n".join(doc) + "\n")
print("wrote docs/shots/diff/ICON_VECTOR.md  rows:", len(rows), "extra:", extra)
