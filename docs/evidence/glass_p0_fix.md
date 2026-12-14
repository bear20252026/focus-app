# Glass P0 修复证据：圆角 NaN 崩溃 / 玻璃通透度 / 版本与熔断

- 基线提交：`4974ad8`（工作区改动前）
- 改动范围：仅本任务文件域（见下）；未做任何 git 写操作（无 commit / push / stash / reset / 切分支）。
- 构建环境：`JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2`，`ANDROID_HOME=/home/user/.toolchain/sdk`，`./gradlew ... --offline`。
- 配套日志：`glass_p0_build.log`（assembleDebug）、`glass_p0_test.log`（单测）、`glass_p0_lint.log`（spec_lint）、`glass_p0_grep.txt`（六项 grep 原始输出）。

---

## 线 1：圆角 NaN 彻底收口

### 1.1 根因

Compose 中 `CircleShape` 就是 `RoundedCornerShape(percent = 50)`，属于 `CornerBasedShape`，四角是百分比角（`PercentCornerSize`）。其半径 = 短边尺寸 × 百分比；在尺寸为 0 / 无限约束的测量阶段（`Size.Unspecified` / `Size.Infinity`）换算会得到 **NaN**，Path / Shader 拿到 NaN 直接抛 `IllegalArgumentException("Corner size in Px can't be negative(...NaN...)")`，进程首帧即崩。

上一轮只改了 8 处明写 `RoundedCornerShape(50)` 的调用点，**漏了 `GlassSurface` 默认参数 `shape = CircleShape` 这一条**；凡是不显式传 shape 的玻璃件，仍走百分比圆形状，一挂载就进崩溃路径。

### 1.2 唯一转换点（Glass.kt，不在每个调用点重复判型）

```kotlin
private val percentCornerClass: Class<out CornerSize> =
    RoundedCornerShape(50).topStart.javaClass

internal fun Shape.toBackdropSafe(): Shape = when {
    // CircleShape 是顶层单例 val（内部即 percent=50 的 RoundedCornerShape），用引用同一性判断。
    this === CircleShape -> RoundedCornerShape(999.dp)
    this is CornerBasedShape && listOf(topStart, topEnd, bottomEnd, bottomStart)
        .any { it.javaClass === percentCornerClass } -> RoundedCornerShape(999.dp)
    else -> this
}
```

- 类型判断是**真实类型同一性**（`===` / `javaClass ===`），没有按形状名或字符串猜测。
- 当前 Compose 线（foundation 1.13.1）的百分比角实现为 internal（`PercentCornerSize`），外部包无法直接 `is` 引用；故从公开工厂 `RoundedCornerShape(50)` 取一个原型角，再按 `Class` 同一性比对。
- `GlassSurface` 内：`val safeShape = shape.toBackdropSafe()` 提到组合期顶层；`drawBackdrop(shape = { safeShape })` 与透镜 `createOutline(..., safeShape, ...)` **两处统一用 safeShape**，不再从另一条路径漏进百分比角。
- 默认参数改为 `shape: Shape = RoundedCornerShape(999.dp)`。
- STATIC（<31）降级分支不计算圆角轮廓，无需额外过转换点；effects 计划未改。

### 1.3 被改的调用点（`shape = CircleShape` → `RoundedCornerShape(999.dp)`）

| 文件:行 | 控件 | 改动 |
| --- | --- | --- |
| ui/common/Glass.kt:343 | `GlassSurface` 默认参数 | `CircleShape` → `RoundedCornerShape(999.dp)` |
| ui/common/Atoms.kt:138 | CircleBtn 玻璃面 | `CircleShape` → `999.dp` |
| ui/common/Atoms.kt:372 | SheetIconBtn 玻璃面 | `CircleShape` → `999.dp` |
| ui/common/Atoms.kt:428 | FocusFab 阴影形状（普通 shadow，非 drawBackdrop 路径，双保险） | `CircleShape` → `999.dp` |
| ui/common/Atoms.kt:441 | FocusFab 玻璃面 | `CircleShape` → `999.dp` |
| ui/screens/AddActivity.kt:519 | SaveCheckBtn 玻璃面 | `CircleShape` → `999.dp` |
| ui/shell/BottomCluster.kt:312 | 计时胶囊模式内圆钮 | `CircleShape` → `999.dp` |
| ui/shell/BottomCluster.kt:348 | 搜索圆钮 | `CircleShape` → `999.dp` |
| ui/shell/TimerSheet.kt:160 | 面板把手条 | `CircleShape` → `999.dp` |

- 普通 `.clip(CircleShape)` / `.border(..., CircleShape)` 是 Compose 原生裁剪/描边，不在 `drawBackdrop` 采样路径上，按任务说明保留（Atoms.kt:132/366/432 等）。
- 其余 `RoundedCornerShape(50)` 均为普通 `.clip`/`.border`/`.shadow` 修饰符，未进 backdrop 路径，保留。

### 1.4 防回归单测 `app/src/test/java/com/focus/app/ui/common/GlassShapeSafeTest.kt`（6 例，纯 JVM）

断言清单：

1. `circleShape_isConvertedToAbsoluteRoundedCorner`：`CircleShape` 转换后是 `RoundedCornerShape(999.dp)`，四角均非百分比角。
2. `percentRoundedCornerShape_isConvertedToAbsoluteRoundedCorner`：`RoundedCornerShape(50)`（百分比重载）转换后四角均非百分比角。
3. `absoluteRoundedCornerShape_isIdempotent`：`RoundedCornerShape(12.dp)` 转换后与原形状相等（幂等，不被改写）。
4. `outline_doesNotThrow_onZeroAndFullSize`：三种形状在 `Size(0,0)` 与 `Size(1080,1920)` 上 `createOutline` 都不抛异常，半径有限（非 NaN/Inf）。
5. `absoluteCornerRadius_matchesDpToPx_atNormalSize`：正常尺寸下 12dp 绝对圆角按 density=1 换算为 12px，不随短边百分比缩放。
6. `convertedPillCornerRadius_isFinite_atBothSizes`：转换后的药丸圆角在两种尺寸下半径均有限。

> 说明：库内部会把轮廓圆角钳制到短边一半（零尺寸钳为 0），因此跨尺寸相等性断言针对未被钳制的 12dp 绝对圆角；百分比角的尺寸依赖性已在转换点消除，测试以「不抛异常 + 半径有限 + 绝对半径按 dp 换算」收口。

---

## 线 2：玻璃通透度三处

### 2.1 删除 `exportedBackdrop = source`

`Glass.kt` 原 `drawBackdrop(... exportedBackdrop = source)` 已删除。同一采样输入又当导出输出会造成层级污染与异常风险；库参数有默认值，删除后走默认。grep 无输出（见 4.3）。

### 2.2 base 白雾 / 浅底逐处处理表

原值统计（HEAD 实测）：`Color.White.copy(alpha = 0.55f)` 12 处、`Tok.bg.copy(alpha = 0.55f)` 4 处、另有 1 处 `Tok.chipBg` 中性灰。

| # | 文件:行 | 原值 | 新值 | 理由 |
| --- | --- | --- | --- | --- |
| 1 | ui/common/Atoms.kt:140 | `Color.White.copy(0.55f)` | `Color.Transparent` | 小圆钮（CircleBtn），普通玻璃件 |
| 2 | ui/common/Atoms.kt:167 | `Color.White.copy(0.55f)` | `Color.Transparent` | 方钮（SquareBtn），普通玻璃件 |
| 3 | ui/common/Atoms.kt:374 | `Color.White.copy(0.55f)` | `Color.Transparent` | Sheet 头部圆钮，普通玻璃件 |
| 4 | ui/shell/BottomCluster.kt:169 | `Color.White.copy(0.55f)` | `Color.Transparent` | 底栏导航 pill，普通玻璃件 |
| 5 | ui/shell/BottomCluster.kt:219 | `Color.White.copy(0.55f)` | `Color.Transparent` | 计时胶囊，普通玻璃件 |
| 6 | ui/shell/BottomCluster.kt:314 | `Color.White.copy(0.55f)` | `Color.Transparent` | 模式切换内圆钮，普通玻璃件 |
| 7 | ui/shell/BottomCluster.kt:350 | `Color.White.copy(0.55f)` | `Color.Transparent` | 搜索圆钮，普通玻璃件 |
| 8 | ui/shell/TimerSheet.kt:146 | `Color.White.copy(0.55f)` | `Tok.bg.copy(0.25f)` | 全屏计时 Sheet 面板：文字/圆环托底，完全透明会飘在花背景上，按规范用同色 ≤0.25 低透明 |
| 9 | ui/screens/ActivityScreen.kt:137 | `Color.White.copy(0.55f)` | `Color.Transparent` | 顶栏工具胶囊，普通玻璃件 |
| 10 | ui/screens/AddActivity.kt:288 | `Color.White.copy(0.55f)` | `Color.Transparent` | 类型下拉气泡菜单，普通玻璃件 |
| 11 | ui/screens/AddActivity.kt:456 | `Color.White.copy(0.55f)` | `Color.Transparent` | 时间滚轮底板，气泡面板 |
| 12 | ui/screens/TaskListScreens.kt:220 | `Color.White.copy(0.55f)` | `Color.Transparent` | 排序/更多气泡菜单，普通玻璃件 |
| 13 | ui/shell/AppShell.kt:438 | `Tok.bg.copy(0.55f)` | `Tok.bg.copy(0.25f)` | 吸顶栏背板：压住上滑列表、保证居中标题可读，同色 ≤0.25 托底 |
| 14 | ui/screens/SettingsScreen.kt:341 | `Tok.bg.copy(0.55f)` | `Tok.bg.copy(0.25f)` | 设置 Sheet 面板，同色 ≤0.25 托底 |
| 15 | ui/screens/ActivityExtras.kt:680 | `Tok.bg.copy(0.55f)` | `Tok.bg.copy(0.25f)` | 活动弹层 Sheet 面板，同色 ≤0.25 托底 |
| 16 | ui/screens/TaskSheets.kt:105 | `Tok.bg.copy(0.55f)` | `Tok.bg.copy(0.25f)` | 任务 Sheet 面板，同色 ≤0.25 托底 |
| 17 | ui/screens/AddActivity.kt:332 | `Tok.chipBg` | `Color.Transparent` | 放弃更改胶囊，中性灰底，普通胶囊玻璃件 |

**保留实心 / 非白雾的件（及理由）：**

| 文件:行 | base | 保留理由 |
| --- | --- | --- |
| ui/common/Atoms.kt:443 | `Tok.fabBlue` | 全局唯一 FAB，实心品牌强调色，白色加号需实心蓝托底 |
| ui/common/Atoms.kt:344 | `bg`（`Tok.fabBlue` / `palette.accentLight` / `Tok.panelDeep` 按态） | 主行动按钮 PillBtn，实心强调色件；禁用态为深灰 |
| ui/screens/AddActivity.kt:520 | `palette.accent` | 保存确认钮，实心 accent 主行动钮，白色对勾需实心色托底 |
| ui/common/Hint.kt:79 | `Tok.ink` | 深色提示条（白字），可读性依赖深色底；属实心 toast，不是 55% 白雾。**偏差说明**：任务清单把 HintBar 列入普通玻璃件，但当前文案为白字（`Tok.card`），若改透明会白字压浅背景不可读；本轮保留深色实心，待后续出图/真机对照后再定是否改浅色文案 + 透明底 |
| ui/shell/TimerSheet.kt:162 | `Tok.line` | 静态拖拽把手条，非折射玻璃件，保留浅灰 |
| ui/screens/ActivityExtras.kt:689 | `Tok.muted` | 静态拖拽把手条，非折射玻璃件，保留灰 |

透亮感只由 `drawBackdrop` 内 `colorFilter` 低 alpha 白罩 + 高光边提供，基底不再用白雾盖死折射层。

### 2.3 基底 Box 裁圆角

原：`Box(Modifier.matchParentSize().background(base))` 实心件会露方角。
现：`Box(Modifier.matchParentSize().clip(safeShape).background(base))`，基底与玻璃面同一安全形状，实心件不露方角。

---

## 线 3：版本号与熔断语义

### 3.1 版本号（`app/build.gradle.kts`）

- `versionCode`：`1` → **`2`**
- `versionName`：`"1.0"` → **`"1.1"`**

熔断按 versionCode 持久化；不升版，一旦命中熔断就会永久禁用玻璃。

### 3.2 熔断按版本解除 + 可见日志

- 代码位置：`GlassConfig.checkPanic`（ui/common/Glass.kt）。
- 版本号来源：已安装 APK 的 `packageManager.getPackageInfo(...).longVersionCode`（清单 versionCode，来自 build.gradle.kts 的 versionCode）。本工程未开启 BuildConfig 生成（`buildFeatures.buildConfig` 未开），packageManager 是当前可用的版本号来源；`longVersionCode` 与 `BuildConfig.VERSION_CODE` 同源。
- 解除语义：仅当 `disabled && disabledVersion == 当前版本` 才保持熔断；**版本不同**（升级后）清除熔断标记，给修复后的代码一次机会。熔断机制本身保留，不删除。
- 可见日志（不再只写文件）：
  - 命中旧版本熔断：`Log.w("Glass", "glass panic active for versionCode $version; backdrop disabled as last-resort fallback")`
  - 当次命中熔断：`Log.w("Glass", "glass panic engaged: last crash matched glass signature; backdrop disabled until version upgrade (root cause rounded off, panic is fallback only)")`
- 持久化收口：原 ui 层直接写平台偏好设置，改为走 core 的 `FileStore`（文件存储，core 所有）；同时满足闸门规则 12（ui 层不得直接碰偏好设置）。
- 定位说明：圆角 NaN 根因已在线 1 收口，熔断只是最后保命兜底，不再是主路径。

---

## 验收实测记录

### 4.1 构建 `./gradlew :app:assembleDebug --offline`

- 结果：**BUILD SUCCESSFUL**（日志 `glass_p0_build.log`）。
- APK：`/home/user/Doubao/chats/38460199372331266/FocusApp/app/build/outputs/apk/debug/app-debug.apk`
- 大小：**39,910,657 字节**（约 38.1 MiB，debug 包含符号/资源）。

### 4.2 单测 `./gradlew :app:testDebugUnitTest --offline`

- 结果：**97 用例，0 失败，0 错误**（基线任务给定 86；本轮新增 `GlassShapeSafeTest` 6 例，全绿）。
- 新增 6 例：见 1.4，XML `TEST-com.focus.app.ui.common.GlassShapeSafeTest.xml`：tests=6 failures=0 errors=0。
- 日志：`glass_p0_test.log`。

### 4.3 闸门 `python3 tools/spec_lint.py`

- 结果：**FAIL 0 项，WARN 886 项，退出码 0**（无回退；未删规则、未降 WARN）。
- 日志：`glass_p0_lint.log`。

### 4.4 回归 grep（原始输出见 `glass_p0_grep.txt`）

| 检查 | 命令 | 结果 |
| --- | --- | --- |
| 白雾基底 | `grep -rc "base = Color.White.copy" app/src/main/java/` | 全部文件为 **0** |
| 圆形形状传参 | `grep -rn "shape = CircleShape" app/src/main/java/` | **无输出**（exit 1） |
| 导出回采 | `grep -n "exportedBackdrop" .../Glass.kt` | **无输出**（exit 1） |
| 版本号 | `grep -n "versionCode" app/build.gradle.kts` | `18:        versionCode = 2` |
| 返回键 | `grep -c "BackHandler(enabled = st.canGoBack())" .../AppShell.kt` | **1**（未改） |

> AppShell.kt 仅改了玻璃背板的 `base` 参数；`BackHandler` / `canGoBack` / `hideCluster` / `LocalBackdrop` / `layerBackdrop` 均未改动。

### 4.5 未验证项（诚实声明）

- 本机环境**无 /dev/kvm、无 adb**，未启动模拟器或真机，**首帧是否真的不再崩溃尚未在设备上验证**；玻璃通透度的视觉效果也未做出图/真机对照。
- **崩溃是否真正消失需 CI / 真机回归确认**；本文件不声称「已验证不崩」。
- 并行 agent 域内的改动（`TimerService.kt`、`MainActivity.kt`、`AppHolder.kt`、`core/`、`res/`、`tools/`）本轮未触碰；工作区中这些文件的既有改动属于其他并行任务，未做 revert。
