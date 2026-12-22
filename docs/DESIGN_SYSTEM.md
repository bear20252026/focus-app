# Focus App — Design System

> 单一设计令牌树与液态玻璃光效规范。架构分层见 [ARCHITECTURE.md](ARCHITECTURE.md)；
> 完整冻结清单与红线见 [DEV_SPEC.md](DEV_SPEC.md)。

## 1. 单一令牌树（ui/theme）

所有颜色、排版、间距、圆角与玻璃配方只在 `ui/theme/` 定义；特性屏幕不得出现裸
`dp` / `sp` 魔数或 `Color(0x…)` 字面量。

| 文件 | 职责 |
| --- | --- |
| `FocusTheme.kt` | 主题入口：亮色 / 暗色 / 跟随系统、强调色、`Palette.of(accentHex, dark)` 暗色感知计算 |
| `FocusColors.kt` | 色板令牌：`accent / accentDark / accentMid / accentRing / accentLight / onAccent / accentShadow`；相对亮度与对比度计算 |
| `FocusGlass.kt` | 玻璃令牌：`tint / staticTint / base / indicatorRest / indicatorBorder / navInactive / pulseOverlay / rimWhite / specularTopLeft / rimBottomRight / shadow / shadowRadius / shadowY / shadowAlpha / rimAlpha / rimAlphaLow` |
| `FocusTypography.kt` | 字体族（`AppSans` / `QuoteFamily`）、字重 `w400…w900`、各档位字距 `lsH1…lsQuoteBody` |
| `FocusSpacing.kt` | 间距 / 尺寸令牌：屏边距、卡片 / Sheet 圆角、按钮尺寸、计时胶囊展开 / 紧凑尺寸与环宽 |
| `FocusShapes.kt` | 圆角形状：`card 26dp`、`sheet 30dp`、`squareBtn 16dp`、`taskCard 26dp`、`capsule 999dp` 及对应 Shape 工厂 |

- 颜色取自令牌或 `st.palette`；一屏专用品牌色可在文件顶部以 `private val Xxx = Color(0x…)`
  命名常量声明并注释原型行号（§3.2b 逃生舱），不得在渲染行内直接写字面量。
- 字距只在令牌内按语言两套取值；UI 层经 `Type.letterSpacing(lang)` / `Type.spacing(...)` 消费。

## 2. 液态玻璃光效（§5.1 管线顺序，强制）

玻璃表面统一走 `GlassSurface` + 共享 `FocusGlass` 配方。效果管线按下列顺序执行，
不得回退到「先模糊再叠奶白」的旧 `COLOR_FILTER -> BLUR -> LENS` 顺序：

1. **模糊**（`AGSL` / `BLUR` 档）：`blur(blurDp.toPx(), TileMode.Clamp)`。
2. **活力矩阵**（`AGSL` / `BLUR`）：`ColorMatrix` 饱和度提升——亮色 `1.45f`，暗色 `1.35f`，
   让玻璃下透出的颜色发亮而不是发灰。
3. **凸面折射透镜**（`AGSL`）：`lens(refractionHeight = clampedH, refractionAmount = lensWidthPx,
   depthEffect = true, chromaticAberration = ca)`，其中
   `clampedH = lensHeightPx.coerceAtMost(minCornerRadiusPx)`。
4. **模糊后着色**：
   - 亮色：`White α 0.22–0.32`（通透角色 `0.14–0.22`，条 / 胶囊角色 `0.26–0.32`）。
   - 暗色：`#1C1C1E α 0.38–0.48`。
   - `STATIC` 降级（API 24–30）：亮色 `White α 0.78`，暗色 `#1E1F24 α 0.84`，
     干净半透明表面，不发泥灰。
5. **方向高光与环境描边**：
   - 亮色：左上镜面高光 `White α 0.85` + 右下冷色细线 `#0F172A α 0.08` + 柔和投影
     （`y = 6.dp, radius = 18.dp, α = 0.10f`）。
   - 暗色：左上描边 `White α 0.24` + 右下 `White α 0.06` + 投影 `α = 0.35f`。

### 2.1 三档硬件降级

`GlassConfig` 按设备能力与 Intent extra / JVM 属性选择档位，熔断时可摘除采样层：

| 档位 | 触发 | 表现 |
| --- | --- | --- |
| `AGSL` | API 34+ 且着色器可用 | 模糊 + 活力 + 凸面折射 + 色散 |
| `BLUR` | 支持 RenderEffect 模糊但无 AGSL | 模糊 + 活力矩阵，无透镜折射 |
| `STATIC` | API 24–30 / 降级 | 纯色半透明表面 + 描边，无模糊 |

- 档位可由 `am start --es glass_tier static` 或 `-Dfocus.glass.tier=static` 强制覆盖。
- 上次崩溃栈命中玻璃圆角 NaN / AGSL 异常时，`GlassConfig.checkPanic` 熔断摘除采样绘制，
  保证「至少能启动」；升级到新版本自动解除熔断重试。

### 2.2 单采样层拓扑（不变量）

内容层在 `AppShell` 用唯一 `rememberLayerBackdrop()` 建一个 `LayerBackdrop`，以
`Modifier.layerBackdrop(backdrop)` 包住被缩放的内容 Box；`GlassOverlayLayer` 是其兄弟节点，
且是唯一接收 `LocalBackdrop` 的子树。内容层内部不得再 `drawBackdrop` 或新建第二个
`rememberLayerBackdrop()`。

## 3. 强制玻璃组件规则（§5.2）

### 3.1 GlassTabIndicator

- 向 `GlassSurface` 传 `mod = Modifier.fillMaxSize()`，修复 0×0 隐形胶囊。
- `fromIdx` 与 `selectedIdx` 分开维护；仅在 `morphAnim.animateTo(1f)` 结束后才把
  `fromIdx = selectedIdx`，修复死滑动动画。
- `caActive` 用 `remember { derivedStateOf { morphAnim.isRunning || pulseAnim.isRunning } }`
  计算，不在组合期直接读 `morph()` / `pulse()`。

### 3.2 统一浮层 Chrome

`CircleBtn`、`FAB`、`CompactNavButton` 全部恢复走 `GlassSurface`，并显式
`Modifier.size(...)`，避免 wrap-content 把它们压塌；不得混用不透明白色描边圆与玻璃胶囊。

### 3.3 底部簇与计时胶囊

- 计时空闲时，快捷开始播放折叠进底部 Dock，不再在导航栏上方永久叠第二个悬浮胶囊。
- 仅当会话进行中 / 暂停时才展开计时胶囊；`screenPadBottom` 由 `196.dp` 收到约 `112.dp`。

### 3.4 暗色感知色板

移除 `SettingsRepository.palette`（恒返回亮色混合）；`Palette.of(accentHex, dark)`
只在 `FocusTheme` 内按暗色计算。

## 4. 排版 / 间距 / 形状摘要

- **字体族**：界面 `AppSans`（系统默认无衬线），引言 `QuoteFamily`（衬线）。
- **字重**：`w400 / w500 / w600 / w700 / w800 / w900`。
- **字距档位**：`lsH1 / lsH2 / lsCardTitle / lsDayTtl / lsSetTtl / lsTsTime / lsScNum /
  lsPromo / lsTsTitle / lsClock / lsQuoteMark / lsQuoteBody`，按 ZH / EN 两套取值。
- **间距**：屏顶 / 水平 / 底部边距、卡片与 Sheet 圆角、按钮尺寸、胶囊展开 / 紧凑三段
  起点 / 终点 / 底部 / 高度与环宽，全部在 `FocusSpacing` 令牌内。
- **形状**：卡片 `26dp`、Sheet `30dp`、方钮 `16dp`、任务卡 `26dp`、胶囊 `999dp`。

## 5. 引言目录

`domain/usecase/QuoteCatalog.kt` 持 ZH / EN 两套本地化引言（作者 + 出处），随应用内语言
即时选取；引言正文使用衬线 `QuoteFamily`，引号标记走 `lsQuoteMark`，正文走 `lsQuoteBody`。

## 6. 截图矩阵（emulator-shots）

真模拟器出图覆盖以下矩阵，浅 / 深双主题各跑一遍，任一主题有效率低于 90% 闸门失败：

| API | 玻璃档 | 覆盖 |
| --- | --- | --- |
| 34 | auto（按版本自选 → AGSL） | 液态玻璃全管线、浅 / 深 |
| 34 | static（强制复现 <31 降级档） | 降级表面 + 描边，浅 / 深 |
| 30 | static（真实 <31 设备） | 自绘白 / 暗罩 + 1dp 亮暗描边 + 高光带，浅 / 深 |

- 产物：逐屏 PNG + UI 层级转储 + `manifest.tsv` + 设备信息，经 `emulator-shots-<api>-<tier>`
   artifact 上传。
- 覆盖率闸门解析 `shots/<theme>/manifest.tsv`：有效帧须 `parts[3] == '1'` 且
  `parts[4] == 'com.focus.app'`；`zoom-*` 放大帧不计入分母。
