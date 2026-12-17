# R26 验收：用户 v1.5 真机反馈整改（计时器三键 / 延长浮层 / 设置→时段弹层）

- 分支：`integrate/r26`（基于 `main` `2d12b3b` R25）→ 最终代码 commit **`a0112f7`**，最终脚本 commit **`0860f2a`**；合并入 main 后以 main 合并 commit 为准。
- 版本：versionCode **7** / versionName **1.6**（`app/build.gradle.kts`）
- 最终 APK：`/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r26.apk`（build run `49966349666` artifact `focus-app-debug` 17075708173）

| APK 校验 | 值 |
| --- | --- |
| 字节数 | **39,652,168** |
| md5 | **`258cb01196f7e9b1a3730222cf928e28`** |
| sha256 | `7fd242bf852660c0cb645a5da9be377b6d8f3dbe05331c3b4ea1370663b34198` |
| badging | `package: name='com.focus.app' versionCode='7' versionName='1.6'` |
| 证书 SHA-256 | `9c189394a4daf37f10ab8e3a809947740c7c0338f63a347cb68aa7cd488b01da` |

---

## 一、逐条修复与根因

### 1) 计时器页底部三键仍很小（用户图2/图1）→ 根因找到并真修
- **根因**：R25 确实把 `TimerSheet.kt` 的 `ControlBtn(size=56/80.dp)` 传给了 `CircleBtn`；但 `CircleBtn` 的尺寸只加在外层 `Box.size(size)`，内部 `GlassSurface` 的 Box 是 **wrap-content**（`matchParentSize` 子件不参与测量），蓝色实心圆的实际直径 = 图标尺寸（24–30dp）→ 56/80dp 被静默缩成小圆（uiautomator 实测外框 56/80dp，但圆只有 ~26dp）。
- **修复**（`ui/shell/TimerSheet.kt`）：`ControlBtn` 不再借 `CircleBtn/GlassSurface`，改为自身 `Modifier.size(size).clip(CircleShape).background(accent)` 画实心圆 + 图标居中 + `contentDescription` 语义（上一段/开始或暂停/跳过本段，中英双语 strings）；左右 **56dp**（图标 24dp）、中央 **80dp**（图标 32dp），间距 34dp，三者中心同高居中。
- **度量常量** `TimerMetrics`（同文件，internal object）+ 单测 `ui/shell/R26TimerMetricsTest.kt`（4 例，锁定 56/80、比例 1.43、延长卡紧凑度、顶部偏移≥84）。
- **CI 几何断言**（`tools/shots.sh::_r26_timer_check`，uiautomator bounds ÷ density）：`prev 56.0dp PASS / play 80.0dp PASS / next 56.0dp PASS`（auto、static 双档一致）。
- 顺带核对：顶栏标题/沙漏正常；圆环 316dp、进度弧与底环正常；分页点 4 枚 7dp 间距 9dp 居中正常（见 `05-timer-sheet.png`）。

### 2) 延长时长浮层卡片做坏（铺满半屏大卡、盖标题/沙漏、± 错位）→ 重做紧凑小卡
- **根因**：`ExtendCard` 每行用了 `PressableRow`（内建 `padding(vertical=14dp)`）**叠加** Text 自身的 `top/bottom=12dp` → 每行 ≈73dp（4 行 292dp）+ 分隔 + 自定义行 ≈ 400dp 高；宽 262dp 在 360–411dp 宽机型上左缘侵入标题区；`±` 用 19sp 文本流式排在 Text 前无固定列 → 垂直错位。
- **修复**：`ExtendCard` 重写为紧凑卡：宽 **216dp**、圆角 **20dp**、轻投影 12dp；5 行统一 **44dp 行高**（15sp、左内边距 18dp、`clickable` 整行点击）；分隔线 1dp（vertical padding 4dp）；自定义行 `±` 放 **20dp 固定图标列** + 8dp 间隔，`Row(verticalAlignment=CenterVertically)` 与文字垂直居中对齐；位置 `TopEnd + statusBars + top=84dp + end=14dp`（沙漏钮下方，不压标题/沙漏）。
- **CI 断言 + 出图**（`06-timer-sheet-extend.png`，auto/static）：行距跨度 `延长5→自定义 = 186.3dp`（目标≈176dp）PASS；标题字形右缘≈336px < 卡片左缘 523px PASS；沙漏 bottom=264px < 卡片 top=325px PASS。

### 3) 设置→时段弹层错乱（周起始日竖排、星期 chip 溢出/截断、× ✓ 未对齐）
- **根因**：`WeekStartRow` 中标签 `Modifier.weight(1f)` 与右侧 `Row(horizontalScroll)` 同行竞争宽度——可横滚 Row 以无界宽度测量抢先占满，标签被压成 ~10dp 宽竖排「周/起/始/日」；chips 虽可滚但首屏被裁出卡片边缘。
- **修复**（`ui/screens/parts/SettingsParts.kt`）：`WeekStartRow` 改 `Column`：第一行「周起始日」标签独占整行（左对齐不折行）；第二行 7 个 chip **`weight(1f)` 等宽铺满卡片内容宽度**（高 32dp、11sp 单行、间距 4dp、圆角 50），选中态主蓝底白字；不横向溢出、不互相压叠、窄屏/英文均成立。`SettingsSheet` 的 `SheetHead` 传 `mod = padding(horizontal=0, vertical=12)`（`SheetHead` 新增 `mod` 参数，默认值保持其它调用点不变），×/✓ 与下方行 20dp 网格左/右对齐；`StepperRow`（每日目标/短暂休息/长时间休息）保持原样。
- **CI 断言 + 出图**（`07-settings-period-sheet.png`）：`period-label 横排 PASS 周起始日 64.4×23.6dp`；`period-chips 7 等宽 PASS 同排=True 重叠=False 宽dp=[30.5,30.9,30.9,30.5,30.9,30.9,30.5] y范围=0px`。

### 4) 设置主页（语言行）保持
- 未改 `SettingsScreen.kt` 行布局；`SheetHead` 新增的 `mod` 仅时段/外观弹层使用（`SettingsSheet`），设置主页「语言」行进卡片/对齐保持（见 `04-dashboard.png` 之后的 settings 帧不在此定点模式，R25 证据仍在 `r25_shots/`）。

---

## 二、CI 记录

| 项 | 结果 |
| --- | --- |
| Build `49962919956`（03f1320，首版） | failure：`SettingsSheet` 里 `SheetHead(...){ }` 尾随 lambda 绑定到新增的 `mod` 参数 → 改 `okContent = {...}` 具名传参 |
| Build `49963213018`（55f176c） | success，单测 **263 / 0 failures / 0 errors**（R25 259 + R26TimerMetricsTest 4） |
| shots r26 定点 `49963671661`（55f176c） | failure：几何断言「不遮标题」用合并节点 right=901px 误判（标题 weight(1f) 合并节点铺满行），且实拍发现卡片 top=52dp 盖住沙漏 → 下移 top 至 84dp |
| Build `49964764175`（a0112f7）→ shots `49965269752` | success build；shots failure：断言脚本 `t5[1]` 取成 desc 字符串（TypeError），图 06 已肉眼确认位置/尺寸正确 |
| Build `49966349666`（0860f2a，最终） | **success**；unit-test-results 同 263 绿；APK artifact 17075708173 |
| **emulator-shots `49966889169`（0860f2a，mode=r26）** | **success（auto + static 两个 job 均 success）**：7 帧全部 hit=1（onboarding-color/icon/done、dashboard、timer-sheet、timer-sheet-extend、settings-period-sheet），`FATAL.txt` 为空，`r26-layout.txt` 断言全 PASS |

证据持久化目录：`/home/user/Doubao/chats/38460199372331266/r26_shots/run-49966889169-{auto,static}/`（PNG + ui/*.xml + r26-layout.txt + manifest.tsv）；修复前对照 `run-49965269752-06-before-topfix.png`。

### 脚本能力新增
- `tools/shots.sh`：`R26_ONLY=1` 定点模式（`run_r26_only`：只跑到计时器面板→延长浮层→设置→时段弹层并做几何断言，约 4–5 分钟）；`_r26_timer_check` / `_r26_period_check` DP 级断言写 `r26-layout.txt`；全量模式也在 `run_settings_walk` 补拍 `settings-period-sheet`。
- `.github/workflows/shots.yml`：`workflow_dispatch` 新增 `mode` 输入（`r26` → 传 `R26_ONLY=1`），留空仍为全量。

---

## 三、如实说明（PARTIAL / 未覆盖）
1. 本轮 emulator-shots 只跑了 **R26 定点模式**（三个目标页 + 断言 + 7 帧），**未跑全量脚本**（全量含 R25 P0 压测，45–60min，超出本轮时间预算）；P0 证据沿用 R25 `49954332388`（stress S0–S4 全 PASS、golden-repro 10/10、golden-settings 部分）。R26 只改了 `TimerSheet.kt`、`SettingsParts.kt`、`Atoms.kt(SheetHead 新增默认参数)`、strings/版本/测试，未触及 `AppShell` 滚动注册表与 `CircleBtn`（因不再借 CircleBtn 画三键，对其它页面零影响）。
2. `R26_ONLY` 早退路径不走全量收尾的 md5 去重/有效率汇总（只检查 `FATAL.txt` + 出 7 帧，均有效）。
3. 设置主页「语言行保持」未在新一轮重拍（定点模式未含 settings-top/mid/bottom），沿用 R25 实拍；本轮未改该屏布局。
4. 本机未执行 gradle；所有编译/单测/出图数字来自 GitHub Actions artifact。
