# VISUAL_SPEC — 1:1 画面还原的唯一口径

> 本文件是**验收标准**，不是建议。凡与本文件冲突的旧文档（DEV_SPEC §8.2“本轮不做”、CONTRACT 的尺寸近似值）一律作废。
> 唯一真值来源：`../focus-app.html`（1387 行，CSS 在第 9–343 行，结构在第 445–1240 行）。
> 一切数值以原型 CSS 为准，**不许**用「看起来差不多」的结构近似。

---

## 0. 铁律

1. **画面一致才算完成**。编译通过、静态检查通过都不算。
2. 每个屏幕必须渲染 PNG，与原型并排比对（左原型 / 右实现）。没有出图就说完成 = 未完成，一律打回。
3. **禁止 WebView / 内嵌 HTML 套壳**。全部原生 Compose。
4. **禁止写「已知差异」了事**。肉眼可辨即返工。例外只有两类已获用户接受的降级：字体实现方式、RenderEffect 模糊在 API<31 的半透明兜底。
5. **禁止 Material 默认动效曲线**。所有 `tween/spring` 必须照搬原型 `cubic-bezier` 数值（见 §4）。
6. **禁止各自造组件/图标/卡片**。图标只能来自 `ui/common/Icons.kt`（`Ico.*`），基础卡片/按钮只能来自 `ui/common/Atoms.kt`。

---

## 1. 画布与栅格

| 项 | 值 | 来源 |
|---|---|---|
| 设计画布 | **390 × 844 dp**，1 CSS px = 1 dp，字号 px = sp | `.phone{width:390px;height:844px}` |
| 屏幕内边距 | `top 58 / 左右 18 / bottom 196`；`.nonav` 屏 bottom 40 | `.screen{padding:58px 18px 196px}` |
| 状态栏 | 高 52，左右 padding 26，字号 15 / weight 600 | `.statusbar` |
| 卡片 | 圆角 26，padding 18，margin-bottom 14，阴影 `0 1px 2px rgba(16,24,40,.03)` | `.card` |
| 卡片头 | gap 8，padding-bottom 14，底边 `1px #F0F2F4` | `.card-head` |
| h1 | 40sp / line-height 1.08 / **w900** / letter-spacing -1.4 / margin `8 0 18` | `h1` |
| h2 | 22sp / w700 / ls -.3 | `h2` |
| .sub | 14sp, `#8A8F98`, lh 1.5 | `.sub` |

**屏幕底部必须留出 196dp**，否则浮动胶囊与底栏会压住内容——真机上「底栏与内容重叠」的根因就在这里。`WindowCompat.setDecorFitsSystemWindows(false)` 已开启，所有屏幕须自己吃 `WindowInsets.systemBars`，不要再用固定 58dp 顶替状态栏。

## 2. 字体（已落地，直接用）

`app/src/main/res/font/` 下已有 4 个静态实例（Noto Sans SC，来自 Google Fonts 可变字体按 wght 轴实例化，各 10.6MB）：

```
noto_sans_sc_regular.ttf  (400)   noto_sans_sc_medium.ttf (500)
noto_sans_sc_bold.ttf     (700)   noto_sans_sc_black.ttf  (900)
```

- 在 `core/Tokens.kt` 建 `NotoSc = FontFamily(Font(R.font.noto_sans_sc_regular, FontWeight.Normal), Font(R.font.noto_sans_sc_medium, FontWeight.Medium), Font(R.font.noto_sans_sc_bold, FontWeight.Bold), Font(R.font.noto_sans_sc_black, FontWeight.Black))`，并把 `FocusTheme` 的 `Typography` 全部替换为它，禁止任何地方落回默认 sans。
- **引语卡（`.quote p`）是衬线斜体**，原型 `font-family:Georgia,serif; font-style:italic; font-size:17.5px`。用 `FontFamily.Serif` + `FontStyle.Italic`，不要用 Noto Sans SC。
- 原型 `h1/h2/.dayttl/.setttl/-400~900` 的粗度分布极重：标题类用 **900**，卡片标题/数值 700，正文 400/500。逐条对照 CSS 的 `font-weight`。

## 3. 颜色 / 圆角 / 阴影（照抄，不许近似）

```
bg #F6F7F9   card #FFFFFF   ink #111214   sub #8A8F98
line-1 #F0F2F4  line-2 #F3F4F6  border #EDEFF2 / #E7E9ED / #E9EBEF
placeholder #B4B9C0   chev #C4C8CE   mute #C9CDD4
zero-circle #F0F1F4 (150dp, 字号 34, w700, #8A8F98)
accent-mid #BFD9FB   ring inner bg #FDF8F1   ring value #F5A83C
promo 渐变 linear-gradient(150deg,#F7C14B,#EFA82C)
```

主色/浅色/深色/环色是**主题可变**的（`--accent`, `--accent-d`, `--accent-l`, `--accent-ring`, `--accent-shadow`），由 `st.palette` 决定，禁止把某一套蓝色写死到屏幕里——所有屏幕取 `Tok`/`st.palette`。

圆角：卡片 26 / 内卡 24 / taskrow 24 / 胶囊按钮 999 / 底栏胶囊 999 / sheet 30 / sheet 内 field 22 / chip 999 / statcard 26 / cbtn 圆 23(46宽) / sqbtn 16。

底部三件套（数值必须逐条对）：
```
#nav        bottom 14, 左右 padding 14, gap 8
.navpill    高 64, 圆 999, 阴影 0 8px 26px rgba(16,24,40,.1), 边框 1px rgba(16,24,40,.03)
.navitem    宽 96, padding 8 14, 字号 11, 圆 999; .on 背景 #EEF0F3 / #111 / w600
.navsearch  64 × 64 圆形, 同一阴影
#capsule    left/right 14, bottom 88, 高 72, padding 6 14 6 6, 圆 999
.cap-icon   58, .cap-ico-in 48, .cap-time 24sp w700, .cap-sub 11, .cap-dots 34×40, .cap-play 44×44
.compactbar（滚动收起态）capsule bottom 14 / left 86 / right 92 / 高 64；navpill flex 64；navitem.on 52
```

## 3b. 实测数值（**覆盖上面所有旧值**，以设计稿截图为准）

量法：设计稿 `attachment_1797172001_1`（1170×2532 = 390×844dp @3x），PIL 逐像素取包围盒，dp = px/3。
脚本口径：白色块用 `min(RGB)>=249` 取 bbox；彩色块用饱和度/色值容差取 bbox。**这些数字与 focus-app.html 的 CSS 有 2–6dp 出入时，一律按本表**。

### 页面栅格（任务总览实测）
| 元素 | 左 | 上 | 宽 | 高 | 右 | 底 |
|---|---|---|---|---|---|---|
| 「任务」标题字形 | 17.0 | 110.7 | 61.7 | 29.7（40sp 的 cap height） | — | — |
| 统计卡（2×2） | **20.0** | **168.0** | **171.0** | **98.0** | 20.3 | — |
| 卡间横/纵间距 | — | — | **8.0 / 8.3** | — | — | — |
| 第二行卡 | 20.0 | 274.3 | 171.0 | 98.0 | — | — |
| 已删除白卡 | **16.0** | **423.0** | **358.0** | **52.3** | 16.0 | — |
| 已删除文字 | 77.3 | 442.0 | — | 15.0 | — | — |
| 头像圆钮 | 330.7 | 47.0 | 42.7 | 44.0 | 16.7 | — |
| **FAB** | 313.3 | 628.3 | **62.0** | **62.0** | **16.0** | 底边 689.3 |
| 胶囊 | **22.3** | **705.0** | **345.3** | **47.0** | 22.3 | 距底 92.0 |
| 导航 pill | **21.7** | **761.0** | **277.0**（到搜索钮前 8dp） | **62.0** | — | **21.0** |
| 搜索圆钮 | 306.7 | 761.0 | **62.0** | **62.0** | 21.7 | 21.0 |

**要点**：FAB 直径 62、右边 16、底边距胶囊顶 16（不是 130/22，也不是直径 56）；胶囊高 **47**（不是 72）、左右外边距 22.3；导航 pill 高 62、底 21、与搜索圆钮间隙 8；卡片网格外边距 **20**、卡 171×98、间距 8。

### 统计卡内部（黄卡实测，卡原点左上）
| 元素 | 左 | 上 | 宽 | 高 |
|---|---|---|---|---|
| 图标（星/托盘/点阵日历/白圆勾） | **19.0** | **18.6** | ~30 | ~29 |
| 数字 | 右侧内距 14 | 上 19.7 | — | 20.3（**26sp w700**） |
| 标签（今日/即将到期/全部/已完成） | **19.0** | 底部内距 15 | — | 15.0（**17sp w500**） |

**颜色（实测）**：今日 `#F6D383`、即将到期 `#D17CEB`、全部 `#F1B57F`、已完成 `#B7B7B7`；
**卡内图标与数字一律纯白 `#FFFFFF`**（不是黑描边、不是黑数字）；已完成是「白色实心圆 + 灰色勾」。
图标必须是实心字形（★ 实心星、实心托盘、点阵方块日历），描边版一律判错。

### 底部三件套（覆盖 §3 里的 72/88/14 旧值）
- 胶囊：left/right 22、bottom 92、高 47、圆 999、白底、阴影 `0 8px 26px rgba(16,24,40,.1)`；内部左侧 58 圆环（accent-ring）+ 内 48 白圆 + 咖啡/台灯图标；时间 **24sp w700 tabular**；省略号 34×40；播放 44×44。
- 导航 pill：left 22、bottom 21、高 62、圆 999；3 个 tab 各约 92 宽，选中态底 `#EEF0F3`、文字 `#111` w600、图标 accent 色；未选中 `#6B7280`。
- 搜索圆钮：62×62、right 21.7、与 pill 间隙 8、同阴影。
- 合并态（compactbar）：胶囊 bottom 14、left 86、right 92、高 64；navpill 收窄到 64、只留当前 tab。

### 全局节奏（所有屏幕统一）
左右外边距 **20dp**（已删除行这类通栏行用 16dp）；卡片圆角 **26**；卡间距 **8dp**（列表行 12dp）；标题 40sp/w900/ls-1.4。

## 3c. COLOR_SPEC（颜色实测基准，覆盖 §3 全部旧色值）

> **总纲：HTML 原型（`focus-app.html`）不再是颜色基准，只作布局 / 动效参考；颜色唯一基准是设计稿实测值。** 任何与下表冲突的 CSS 色值一律作废。

**取色方法（门禁口径，`tools/color_gate.py` 同口径）**：
- 设计稿 `1170×2532`（= 390×844dp @3x，dp = px/3）。
- 每个目标色块在**左上、右下两端各取 5×5 像素均值**（135° 渐变沿对角线），**禁止单点取色**；纯色块两端均值应一致。
- 文字/图标类令牌：取字形核心纯色（最深 / 最饱和像素），5×5 均值会混入白底抗锯齿，仅作参考。
- 下表坐标均为设计稿 px；文件前缀 `attachment_`。

### 3c.1 12 主题色（`Palette.HEXES`，顺序固定）

采样文件：`attachment_1797135034_0`（选色页）。色块包围盒：列 x `105–380 / 453–716 / 795–1058`；行 y `779–1054 / 1085–1348 / 1385–1648 / 1844–2107`；两端取样点 = 包围盒内缩 42px。

| # | 旧值（HTML 抄录） | 实测值 | 采样位置（px） | ΔRGB（旧→新） |
|---|---|---|---|---|
| 1 | `#5AA9F0` | `#55A5F8` | 行1列1，TL(147,821) BR(338,1012) | (-5, -4, +8) |
| 2 | `#8A12E8` | `#7E17ED` | 行1列2，TL(495,821) BR(674,1012) | (-12, +5, +5) |
| 3 | `#C21FDC` | `#BC36E2` | 行1列3，TL(837,821) BR(1016,1012) | (-6, +23, +6) |
| 4 | `#E0245E` | `#E0406A` | 行2列1，TL(147,1127) BR(338,1306) | (0, +28, +12) |
| 5 | `#EC6A5E` | `#EC6865` | 行2列2，TL(495,1127) BR(674,1306) | (0, -2, +7) |
| 6 | `#F08A2C` | `#EC8E43` | 行2列3，TL(837,1127) BR(1016,1306) | (-4, +4, +23) |
| 7 | `#F0C13C` | `#F2BB4B` | 行3列1，TL(147,1427) BR(338,1606) | (+2, -6, +15) |
| 8 | `#6FBF5A` | `#78B855` | 行3列2，TL(495,1427) BR(674,1606) | (+9, -7, -5) |
| 9 | `#0A0A0A` | `#000000` | 行3列3，TL(837,1427) BR(1016,1606) | (-10, -10, -10) |
| 10 | `#7FB8EF` | `#7FB5F2` | 行4列1，TL(147,1886) BR(338,2065) | (0, -3, +3) |
| 11 | `#7C6BF5` | `#6B70F6` | 行4列2，TL(495,1886) BR(674,2065) | (-17, +5, +1) |
| 12 | `#EF5A9C` | `#E56196` | 行4列3，TL(837,1886) BR(1016,2065) | (-10, +7, -6) |

派生算法（`accentDark` 混黑 0.18 / `accentMid` 混白 0.72 / `accentRing` 0.80 / `accentLight` 0.90 / `onAccent` 亮度阈值 0.62）**保持不动**，只换基色。

### 3c.2 基础中性色

| 令牌 | 旧值 | 实测值 | 采样文件 / 坐标（px） |
|---|---|---|---|
| `bg` 页面底色 | `#F6F7F9` | `#F7F7FA` | `attachment_1797139469_8`，点 (300, 1500) |
| `ink` 正文黑 | `#111214` | `#000000` | `attachment_1797135082_2`，文字块 (250,1270)–(420,1330)，字形核心纯黑 |
| `sub` 次级灰 | `#8A8F98` | `#87878B` | `attachment_1797135082_2`，标签块 (100,530)–(500,595)，核心 (135,135,139) |
| `line` 分割线 | `#F0F2F4` | `#E7E7E8` | `attachment_1797135082_2`，点 (600, 1370)，整行 (231,231,232) |
| `stroke` 描边 | `#EDEFF2` | 设计稿白卡**无可见边框**，卡面 `#FFFFFF`；`stroke` 保留 `#EDEFF2` 仅作 Material outline | `attachment_1797135082_2`，白卡左缘 x≈54–75 |
| `chipBg` 胶囊底 | `#F1F3F6` | `#EBEBEC` | `attachment_1797135034_16`，分段控件轨道点 (430, 1800)，(235,235,236) |
| `danger` 删除红 | `#E5484D` | `#DF433D` | `attachment_1797139469_2`，红「删除」块 (680,555)–(880,625)，核心 (223,67,61) |
| `up` 完成绿 | `#3FBF6A` | `#65C466` | `attachment_1797135034_16`，绿箭头块 (150,1035)–(195,1085)；分享卡绿圆同色 (101,196,102) |

### 3c.3 任务页四卡（135° 极轻渐变，左上→右下，色停 0f/1f，无中间色）

采样文件：`attachment_1797139469_8`。卡包围盒：今日 (60,510)–(585,800)；即将到期 (610,510)–(1110,800)；全部 (60,830)–(585,1130)；已完成 (610,830)–(1110,1130)。卡内图标与数字一律纯白 `#FFFFFF`。

| 卡 | 上端点（左上） | 下端点（右下） | 过渡幅度（两端 ΔRGB） |
|---|---|---|---|
| 今日 `cardToday*` | `#F5CE75` | `#F7D589` | (3, 7, 22)，三通道均 ≤22/255 |
| 即将到期 `cardDue*` | `#CC6BE9` | `#D078EB` | (4, 9, 2) |
| 全部 `cardAll*` | `#F0AD72` | `#F3BB88` | (3, 10, 16) |
| 已完成 `cardDone*` | `#AEAEAE` | `#B7B7B7` | (9, 9, 9) |

旧单色字段 `cardToday / cardDue / cardAll / cardDone` 保留为渐变**中点色**（`#F6D27F / #CE6BE9 / #F3B381 / #B2B2B2`），应用层改渐变时取 `*Top / *Bottom` 端点对。

### 3c.4 分享卡 / FAB / 订阅卡

| 元素 | 实测值 | 采样文件 / 坐标（px） |
|---|---|---|
| 分享活动大卡渐变 `shareCard*` | 上端 `#67B1F9` → 下端 `#84C1FA` | `attachment_1797222386_1`，卡 (150,1220)–(1020,2000)；浅端在右下内区，四角主体约 `#68B1F9`，渐变幅度很轻 |
| FAB / 主按钮实心蓝 | `#54A4F8` | `attachment_1797139469_8`，FAB 圆心 (1038, 1985)；「共享」实心按钮同屏浅端约 `#7DBAF9`（`attachment_1797222386_1` 点 (590,2300)） |
| 设置页订阅卡（黄渐变） | 上端 `#F7DC8F` → 下端 `#F4B53E` | `attachment_1797135082_2`，卡 (54,610)–(1116,1100)；非 Tok 固定字段，仅供营销卡参考 |

### 3c.5 复核备注（与口头给定值的差异）

- 12 主题色：逐色两端 5×5 均值与给定值一致，偏差均在 RGB ±4 以内；唯一注意第 9 色由近黑 `#0A0A0A` 落到纯黑 `#000000`。
- 四卡上端点与实测左上均值吻合；下端点因卡内白色数字 / 标签抗锯齿污染，右下角 5×5 均值偏浅，表中下端点按设计渐变趋势取定（与给定值一致）。
- 分享卡四角主体接近 `#67B1F9`，浅端 `#84C1FA` 出现在右下内区；整体是极轻渐变，应用层实现时不得拉成高对比双色。

## 4. 动效曲线（逐一映射，禁止默认）

| 原型 | 用途 | Compose |
|---|---|---|
| `cubic-bezier(.16,1,.3,1)` .42s | sheet 上浮、capsule 位移、as-sheet 上推 | `CubicBezierEasing(.16f,1f,.3f,1f)`，420ms |
| `cubic-bezier(.32,.72,0,1)` .34s | 页面 push-in、snap-out | 340ms |
| `cubic-bezier(.4,0,.6,1)` .26s | push-out / sheet 关闭 | 260ms |
| `cubic-bezier(.25,.8,.35,1)` .22s | tab 入场（透明度 .35 + 8px 上移） | 220ms |
| `cubic-bezier(.2,.9,.3,1)` .16s | 弹出菜单 menuIn / 柱状图 barUp .6s | 160ms / 600ms |
| `cubic-bezier(.3,.9,.3,1)` .34s | navitem 宽度 | 340ms |
| `.26s ease` | scrim fade | 260ms 线性近似 ease |
| 按压 | `transform: scale(.96)` cbtn/sqbtn/navsearch/swatch; `.94` navitem; `.985` taskrow 且整行变 accent 底 + 白字; `.972` statcard 且 brightness(.96); `.95` fab; `.93` tsbtn | 用 `interactionSource` + `animateFloatAsState`，120ms |

`transform: scale(s)` 必须真的缩放（用 `graphicsLayer{scaleX=scaleY=s}`），不能只是改 alpha。

## 5. 图标（当前是坏的，必须修）

- 45 个图标的 path 数据分布在 `ui/common/Icons.kt` 与 `ui/common/Glyphs.kt`（`Glyphs.parts`），视口 24×24。
- 渲染器现状：`Canvas(Modifier.size(size))` + `scale(s, s) { drawPath(...) }`，`s = size.toPx()/24`。
  **真机症状「只剩一条黑边」= 缩放轴心错**：`DrawScope.scale` 默认以画布中心为 pivot，配合路径原始坐标（0..24）会整体外移被裁。修法：`scale(s, s, pivot = Offset.Zero)`，或对路径做 `Path.transform(Matrix().apply{scale(s,s)})`，或干脆给 Canvas 加 `Modifier.size(size)` 后用 `withTransform{ translate(0,0); scale(s,s, Offset.Zero) }`。
- `stroke` 宽度是**视口单位**（24 视口里的 2px），随缩放自动放大，不要额外乘。
- 修完必须出「图标接触表」：一张 PNG 里把 45 个图标按 6 列排开，每个 48dp + 名称，与原型 `const I` 的同一路径渲染结果（可用 Chromium 生成 SVG 网格）并排比对，形状必须逐个对。
- 任何屏幕**不得**自己画图标、不得用 `Icons.*`（material-icons）、不得用 `Text("×")` 之类字符代替图标。

## 6. 出图闸门（每轮必跑）

现状出图链路：GitHub Actions `emulator-shots`（`.github/workflows/shots.yml`）在 API 34 模拟器上冷启、dump 驱动导航到每个目标屏并 `screencap`；本地复现入口：

```bash
cd FocusApp
bash tools/shots.sh            # 全量截图（需已连上的 adb 模拟器 + debug APK）
# 对照并排图：tools/crop_pair.py / tools/compose_compare.py（按工具头注用法）
```

- 实现图与层级转储：`shots/<序号>-<屏名>.png`、`shots/ui/<序号>-<屏名>.xml`；`shots/manifest.tsv` 记录序号 / 屏名 / 期望文案 / hit / 前台包 / md5 / 路径 / 备注；另有 `shots/duplicates.txt`（同 md5 重复画面清单，重复即判该步 FAIL）、`device.txt`、`gfxinfo.txt`、`crash-buffer.txt`、`errors.txt`、`FATAL.txt`。
- 旧 Paparazzi 链路（`tools/shot.sh`、`docs/shots/impl|proto|diff`、462×1000 layoutlib 缩放）已随 AGP 9 升级废弃，不再作为闸门；`tools/shot.sh` 为历史残留脚本，不要按它出图。
- 颜色闸门：`python3 tools/color_gate.py`（与 `tools/icon_gate.py` 同级，独立脚本 + 独立退出码，不并入 `spec_lint.py`）。按 §3c 口径两端 5×5 均值比对，ΔE00 ≤ 3.0 判 PASS；实现图缺失或对应色块未渲染记 N/A，不计 FAIL。

**截图清单**：以 `shots/manifest.tsv` 内实际步骤为准（当前为 dump 驱动的全量导航步骤，含引导 / 仪表板 / 任务各子页 / 活动 / 设置 / 详情 / 搜索 / 弹层 / 计时面板）；旧版 19 张固定清单已废弃。

## 7. 文件所有权（只改自己名下文件）

| 归属 | 文件 |
|---|---|
| 基础层 | `core/Tokens.kt` `core/State.kt` `core/Nav.kt` `core/Data.kt` `MainActivity.kt` `ui/common/Glyphs.kt` `ui/common/Icons.kt` |
| 外壳 | `ui/shell/AppShell.kt` `ui/shell/BottomCluster.kt` `ui/common/Atoms.kt` |
| 仪表板 | `ui/screens/Dashboard.kt` |
| 任务 | `ui/screens/TasksOverview.kt` `ui/screens/TaskListScreens.kt` `ui/screens/TaskDetail.kt` `ui/screens/SearchScreen.kt` `ui/screens/TaskSheets.kt` `ui/screens/NewTask.kt` `ui/screens/parts/TaskSheetsParts.kt` |
| 活动 | `ui/screens/ActivityScreen.kt` `ui/screens/ActivityParts.kt` `ui/screens/ActivityExtras.kt` `ui/screens/parts/ActivityExtrasParts.kt` `ui/screens/parts/AddActivityParts.kt` |
| 设置 | `ui/screens/SettingsScreen.kt` `ui/screens/parts/SettingsParts.kt` |
| 计时器 | `ui/shell/TimerSheet.kt` |
| 引导 | `ui/screens/Onboarding.kt` |

字符串资源同样按归属分文件：`res/values/strings_{xml,common,hint,onb,dash,tasks,act,set}.xml`（及 `values-en`）。
`ui/common/Atoms.kt` 是共享组件库：**只有外壳 owner 能改**，其他人需要新组件时向外壳 owner 提需求，不许复制一份到自己文件里。

## 8. 每轮交付

1. 自己名下屏幕的 `shots/<屏名>.png` 与 `shots/ui/<屏名>.xml` 全部重新生成；
2. 逐屏列出「对照了哪些数值」（不许只写"已对齐"）；
3. 中文 + 英文两套字符串都能编译通过（`values` / `values-en`）；
4. 最后跑一次 `bash tools/shots.sh` 全量，确保没有把别人的屏幕弄坏。

## 9. 真实性验收（优先级高于像素复刻）

**这一条压过所有"看起来像"的要求**：App 必须真能用，设计稿里的数字/日期/文案都是示例数据。
硬编码颜色 / 尺寸 / 文案由 `tools/color_gate.py`、`tools/spec_lint.py` 静态闸门把关。

### 9.1 唯一时间源
- core 提供 `Clock`（生产 `SystemClock`，测试 `FixedClock`）；固定时间**只能从测试入口注入**，不许进生产路径。
- 屏幕代码禁止 `Date()` / `System.currentTimeMillis()` / `Calendar.getInstance()`，只能读 `st.now / st.today / st.weekdayIndex`。
- `today` 不许缓存成常量；跨天（含跨月、跨年）必须自动跟随。

### 9.2 计时器全链路真实
- 状态：`phaseIndex / totalSec / elapsedBeforePauseMs / runningSinceMs / running`；剩余时间按「开始时间戳 + 总时长」**重算**，不靠每秒自减。
- 暂停/继续/上一段/下一段/延长 5·10·15·20 分钟/自定义时长都改状态并持久化。
- 一个相位跑完自动进下一相位（运行态续跑）；进度环 `progress = 1 - left/total` 与胶囊时间同源。
- 冷启动或后台回来按真实流逝校准。

### 9.3 日期与统计全部派生
- 今天/星期/月份/年度概览/「今天·本周·过去10天·本月」/任务分组（今天 = `due == today`，即将到期 = `due > today`，已完成 = `done`）全部由 Clock + 数据推导。
- 统计卡数字、柱状图、圆环、时间轴、活动列表、时长合计**全部来自 tasks / records**；禁止任何写死计数、时长或"1 个 Focus 时段 / 1 分钟"式假数据。
- 生产首启为空数据；示例数据只能由测试入口注入（当前测试夹具散见 `app/src/test/java/com/focus/app/core/TestTimes.kt` 等测试文件，无独立 `Fixtures.kt`）。

### 9.4 操作闭环
新建 → 立即出现在对应列表与统计；勾完成 → 数字与卡片同步；删除 → 进已删除页、可恢复/彻底删除；换主题、切语言、计时状态、任务数据**重启后仍在**。

### 9.5 文案
模板里不许出现写死数字；一律 `%1$d / %1$s` 占位符，数值由调用方传入。

### 9.6 必须有的证明（缺一即不通过）
| # | 验收 | 证明形式 |
|---|---|---|
| 1 | 时钟拨到 2026-12-31 23:59 与 2027-01-01 00:01，today/星期/月份/年度概览/任务分组/活动区间各自变化 | 单测断言 |
| 2 | 新建 +1、完成 −1/+1、删除 +1 且可恢复，统计与列表同步 | 单测断言 |
| 3 | 相位跑完自动切换；模拟后台 10 分钟，剩余少 10 分钟、进度环同比例 | 单测断言 |
| 4 | 冷启动后任务/主题/语言/计时状态全在 | 单测断言 |
| 5 | `grep -rn "2026\|Repo.TODAY\|currentTimeMillis()\|Date()" app/src/main/java` 零命中（`core/Clock.kt` 内部封装除外）；`Calendar.getInstance()` 仅允许出现在 `Clock.kt` 与时间戳分解场景，业务屏不得直接读墙钟 | 命令输出 |

> 像素对齐继续做，但**不许靠写死数据"看起来像"**。截图里的 19:57 / 05:00 / 星期日 只能由注入的 FixedClock + 测试夹具产生。
