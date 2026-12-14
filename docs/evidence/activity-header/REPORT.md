# 活动页：固定前景 Header + 独立滚动内容区 · 验收收口报告

- 项目：`FocusApp`（Kotlin + Compose 原生 Android）
- 本轮只改：`app/src/main/java/com/focus/app/ui/screens/ActivityScreen.kt`、`app/src/main/java/com/focus/app/ui/screens/ActivityParts.kt`
- 未触碰：`ui/shell/AppShell.kt`、`ui/shell/BottomCluster.kt`、`ui/screens/AddActivity.kt`、`Onboarding*.kt`、`ActivityExtras.kt`、`ui/common/StatusBar.kt`、`ui/common/Glass.kt`、`core/State.kt`、`core/Tokens.kt`、构建文件、`tools/*`。

## 0. 构建 / 单测 / lint 结果

| 验收项 | 命令 | 退出码 | 结果 |
| --- | --- | --- | --- |
| `:app:assembleDebug` | `flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 /home/user/.toolchain/gradle-9.9.3/bin/gradle :app:assembleDebug --offline` | **0** | BUILD SUCCESSFUL |
| `:app:testDebugUnitTest` | 同上任务名 `:app:testDebugUnitTest --offline` | **0** | BUILD SUCCESSFUL，**52 用例，0 failures / 0 errors / 0 skipped** |
| `tools/path_lint.py` | `python3 tools/path_lint.py` | **0** | checked=57，bad=0，PASS |

> 说明：环境无 `--no-daemon` 要求；Gradle 9.9.3、JDK 17.0.21.1。`spec_lint.py` 对本两文件仅报裸 dp 字面量 WARN（与改前同源的既有风格提示），无 FAIL。

## 1. 结构改造：固定 Header + 独立滚动内容区

`ActivityScreen` 由「单列整屏滚动」改为 `Box(fillMaxSize)` 双层：

```
Box(fillMaxSize) {
    // 内容层：独立 verticalScroll，顶部 padding = Header 实测高度
    Column(verticalScroll(scroll)) { GoalCard / SummaryCard / RecentCard / … / BottomPills }

    // 固定前景 Header（不随内容滚动）
    Column(background(Tok.bg).onGloballyPositioned { 测高 }) {
        顶栏行：左头像圆钮 + 右侧 4 图标胶囊（日历/分享/加号/省略号）
        大标题「今天」
        正序 7 天日期条
        24dp 渐变羽化：Tok.bg → Color.Transparent
    }
}
```

- **Header 固定**：顶栏行、大标题、日期条都在前景层，内容列单独持有 `scroll`，滚动时三者位置不动；卡片上滑从日期条下沿的渐变羽化处穿过，无硬边。
- **高度自适应**：Header 高度由 `onGloballyPositioned` 实测转 dp，回填给内容列 `top` padding，首屏卡片不被遮挡；不写死 Header 高度常量。
- **insets 预留（待线 A 收口）**：Header 顶部**没有**自行加 `statusBarsPadding()`。当前沿用 `Tok.screenPadTop`（46dp）占位；线 A 在 `AppShell.kt` 做 insets 化后，由外壳把状态栏 inset 传下来即可，本屏无需再改。

## 2. 日期条正序（周日 → 周六）

`WeekStrip` 重写：槽位 `w = 0..6` 固定对应周日…周六，`offset = w - base.weekdayIndex`，日期 = `base.ms + offset * DAY_MS`；今天落在其真实星期位，不再以「今天」为下标 0 向左倒序。

- 今天：主题色（`LocalPalette.current.accent`）实心圆 + `onAccent` 白字；
- 未来日：`Tok.muted` 更浅；过去日：`Tok.faint` 稍深；
- 七格 `weight(1f)` 等分，两端跟随屏幕安全边距（`Tok.screenPadH`），不横向裁切；
- 用 2026-12-14（周一，`weekdayIndex=1`）推演：周日 13日 → 周一 14日（今天）→ 周二 15日 → 周三 16日 → 周四 17日 → 周五 18日 → 周六 19日，与参考帧 `docs/shots/video/t22.png` 一致。

## 3. 每日目标环改橙色

环色未往 `Tokens.kt` 加 token（另一代理可能同时在改），先在 `ActivityParts.kt` 文件内用局部 `private val`，并在代码注释里标注「待并入 Tokens」：

| 角色 | 局部常量 | 色值 | 采样依据 |
| --- | --- | --- | --- |
| 目标弧 | `GoalArcColor` | `#E8823C` | 任务规格指定；参考帧 `t22.png` 弧部饱和橙（录屏压缩后采样 ≈ `#FF8123` / `#F47F1D`，规格取 `#E8823C`） |
| 环内浅填充 | `GoalFillColor` | `#FBEADB` | 同帧环心采样 ≈ `#FCEFE5`，规格取 `#FBEADB` |
| 中心数字 | `GoalNumColor` | `#E8823C` | 与弧同色 |

- 进度：`今日 focus 时段数 / st.goal`，今日计数取 `st.summaryOf(st.nowDate).focus.count`，**来自真实记录，不写死**；中心数字同源。
- 环心星形图标改用 `LocalPalette.current.accent`（参考帧为蓝色星），不再用旧琥珀 `Tok.goalRing`。
- 对照图：`docs/evidence/activity-header/goal-ring-color-compare.png`（左：t22 目标环局部 3× 放大；右：我方弧/填充/数字色板）。

> **待并入 Tokens（请统一收口）**：建议新增
> - `Tok.goalArc = Color(0xFFE8823C)`
> - `Tok.goalFill = Color(0xFFFBEADB)`
> - `Tok.goalNum = Color(0xFFE8823C)`
>
> 现有 `Tok.goalRing = #F5A83C` / `Tok.goalInner = #FDF8F1` 在活动页已不再被引用；`Tok.goalTrack = #FBE7CE` 仍作为底环保留。旧 token 是否删除由 Tokens 所有者统一决定，本轮未改 `Tokens.kt`。

## 4. 概要卡接今日真实聚合

`SummaryCard` 由 `st.rangeSummary(DateRange.ALL)` 改为 `st.summaryOf(st.nowDate)`：`Focus 时段 N` / `专注时间 N 分钟` 均为当日 focus 记录聚合；短休 / 长休两格同样取当日 `summary.short` / `summary.long`。数值不写死，空数据走既有 0 值展示。

## 5. 验收证据与未完成项（如实说明）

### 已做到
- 双层结构落地：固定前景 Header + 独立滚动内容区，Header 实测高度回填内容占位；
- 日期条正序、今天蓝实心圆白字、过去/未来分灰、两端不裁切；
- 目标环弧/填充/数字改规格橙色，数据来自当日真实聚合；
- 概要卡改当日聚合；`assembleDebug` / `testDebugUnitTest` / `path_lint` 三项退出码均 0。

### 受环境限制、本轮未能出图核验
- **滚动三帧对照（初始 / 中途卡片穿过日期条下沿 / 滚到底）**：本环境 `adb devices` 无设备、无 AVD / emulator 二进制，无法真机 screencap。三帧里 Header 不动这一点**尚未在图上直接核验**；结构上 Header 在前景层、内容列独立滚动，理论上不随内容移动，但需在有模拟器的流水线补拍三帧确认。
- **目标环并排对照**：已生成离线色板对照图（见 §3），但未在真机帧上与 t22 并排复核。

### 需要跨线协调
1. **Tokens 收口**：§3 三个新色 token 待统一并入 `Tokens.kt`，并入后删除 `ActivityParts.kt` 内局部常量。
2. **insets（线 A）**：Header 顶部状态栏间距待 `AppShell.kt` insets 化后由外壳注入；本屏未加 `statusBarsPadding()`，预留位已留。
3. **吸顶紧凑顶栏（线 A / AppShell）**：`AppShell.StickyTopBar` 在滚动超过 56dp 后仍会浮现活动页紧凑顶栏（居中标题 + 左圆钮 + 右胶囊），与本屏固定 Header 的顶栏行是两套实现。本轮按边界未改 `AppShell.kt`；固定 Header 落地后，外壳那套紧凑态是否保留 / 合并，需要线 A 统一裁决。
4. **旧目标环 token**：`Tok.goalRing` / `Tok.goalInner` 现已无活动页引用，是否随收口清理由 Tokens 所有者决定。

### 改动文件清单
- `app/src/main/java/com/focus/app/ui/screens/ActivityScreen.kt`：双层 Box 结构、固定 Header、渐变羽化、Header 测高回填。
- `app/src/main/java/com/focus/app/ui/screens/ActivityParts.kt`：`WeekStrip` 正序重写；`GoalCard` 橙色局部常量 + 今日计数；`SummaryCard` 改 `summaryOf(nowDate)`；删除不再使用的 `dayOfMonthAt` 辅助函数。
