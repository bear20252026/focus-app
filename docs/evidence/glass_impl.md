# 液态玻璃改造证据（真实背景采样 + 修复巨型白胶囊）

> 范围：只改任务划定的文件域；`core/`、`MainActivity.kt`、`tools/`、`res/` 未改动。
> 构建 / 单测命令与日志见同目录 `glass_build.log`。

## 1. 改动文件（绝对路径）

- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/common/Glass.kt`（核心，重写）
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/common/Atoms.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/common/Hint.kt`（未改 base 取值，见 §6 例外说明）
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/shell/AppShell.kt`（仅 backdrop 创建 / 下传 / 玻璃调用点；BackHandler、导航、hideCluster 未动）
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/shell/BottomCluster.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/shell/TimerSheet.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/screens/ActivityScreen.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/screens/AddActivity.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/screens/TaskListScreens.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/screens/TaskSheets.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/screens/ActivityExtras.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/screens/SettingsScreen.kt`
- 新增单测：`/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/test/java/com/focus/app/ui/common/GlassEffectsPlanTest.kt`

## 2. 三个缺陷的根因（旧代码行号取自 HEAD 版本）

### 缺陷 1：装饰层 `fillMaxSize()` 参与测量 → 巨型白胶囊
- 旧位置（`Glass.kt` HEAD）：实心底色 **325**、白色纵向渐变 **329**、AGSL 层 **340**、亮边 Canvas **345**、STATIC 内阴影 Canvas **375**、高光带 Canvas **390**、按下白罩 **419**；全部是 `Modifier.fillMaxSize()` 的子节点。
- 为什么错：这些装饰子节点作为 `Box` 的直接子节点参与父 Box 的测量。当父约束是「最大高度 / 最大宽度」而内容很小时，`fillMaxSize()` 子节点会把 Box 撑到父级最大约束（整屏高 / 宽），随后外层 `clip(shape)`（调用点常传 999dp 圆角）把这个整屏大矩形裁成一枚覆盖整屏的巨大药丸；宿主 `Row(SpaceBetween + CenterVertically)` 于是把头像 / 图标甩到屏幕中部。
- 修法：新实现不再自绘任何 `fillMaxSize()` 装饰子节点；材质由 `Modifier.drawBackdrop(...)` 这一修饰符承担（不新增参与测量的子节点）。尺寸只由 `content`（或调用点显式传入的 `size()/height()/width()`）决定。纯装饰、`content` 为空的调用点（吸顶背板、计时面板把手、活动扩展把手、底栏选中片）都在调用点 `mod` 上给了显式尺寸。

### 缺陷 2：AGSL 只有 size/aberration，没有任何 backdrop sampler
- 旧位置：shader 取用处 **291**；shader 字符串 `AGSL_GLASS` **486–499**；桥接类 `AgslShaderBrush` **231–243**。
- 为什么错：那段 AGSL 只按 UV 距离算程序化渐变（`mix(白, 亮, edge)` + 色散），**与身后内容毫无关系**。无论怎么调，玻璃都不会「透出并折射」背景——这就是「液态玻璃没效果」的真相。
- 修法：删掉自写 AGSL 渐变 / `AgslShaderBrush` / `GlassShaders`，改走依赖库 `io.github.kyant0:backdrop:2.0.2` 的真实采样链路（见 §3）。

### 缺陷 3：所谓「模糊」模糊的是自己
- 旧位置：**313–320**，`Modifier.graphicsLayer { renderEffect = RenderEffect.createBlurEffect(blurPx, blurPx, CLAMP).asComposeRenderEffect() }`。
- 为什么错：`graphicsLayer.renderEffect` 作用于**该节点自己的子内容**，不是身后背景；把它加在玻璃表面上，模糊的是表面自己的图标 / 文字，身后画面完全不受影响，不可能产生真玻璃。
- 修法：移除自模糊；背景模糊由库的 backdrop effect `blur(...)` 作用在采样画面上（见 §4）。

## 3. 新采样链路（谁创建、谁消费、CompositionLocal 在哪）

- **CompositionLocal 定义**：`Glass.kt` 内 `val LocalBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }`，类型为库的 `com.kyant.backdrop.backdrops.LayerBackdrop`，缺省 `null`（预览 / 单测兜底）。
- **采样源创建与挂接**：`AppShell.kt`（内容层兄弟浮层结构不变）：
  1. `val backdrop = rememberLayerBackdrop()`（库 `rememberLayerBackdrop()` 无参，返回 `LayerBackdrop`）；
  2. 内容层 Box 加 `Modifier.layerBackdrop(backdrop)`；该 `layerBackdrop` 包住被 `graphicsLayer { scaleX/scaleY }` 缩放的那一层，保证录进采样层的是缩放后的**最终画面**，而不是缩放前的原始尺寸；
  3. `CompositionLocalProvider(LocalContext provides localCtx, LocalBackdrop provides backdrop)` 把同一实例下传给整棵子树（浮层 + 所有 `GlassSurface`）。
- **消费侧**：`GlassSurface` 读 `LocalBackdrop.current`；非空时用 `Modifier.drawBackdrop(backdrop = source, exportedBackdrop = source, shape = { shape }, effects = { … }, highlight = …, shadow = …, innerShadow = …)`。`drawBackdrop` 自带按 `shape` 裁剪，不再额外叠 `clip(999dp)` 到整屏。
- 调用链一句话：`AppShell` 建 `LayerBackdrop` 并 `layerBackdrop` 录内容层 → `LocalBackdrop` 下传 → 每个 `GlassSurface` 用 `drawBackdrop` 对身后采样画面裁剪后跑 effects。

## 4. effects 顺序与 px 换算

`GlassSurface` 的 effects 闭包内顺序**严格固定**（纯函数计划见 `glassOps(tier)`，单测锁定）：

1. `colorFilter(ColorFilter.tint(tint.copy(alpha = veilAlpha), BlendMode.SrcOver))` —— 先染色（低 alpha 白罩 / 主题染色）；
2. `blur(blurPx, TileMode.Clamp)` —— 背景模糊，半径 **px**；
3. `lens(lensHeightPx, lensWidthPx, false, chromaticAberration)` —— 透镜折射，参数 **px**。

px 换算（`Glass.kt` 内，作用域为 `LocalDensity`）：
- `blurPx = spec.blurDp.toPx()`；`lensWidthPx = spec.lensWidth.toPx()`；`lensHeightPx = spec.lensHeight.toPx()`。
- lens 高度约束：`lensHeightPx` 被压到 ≤ 形状轮廓最小圆角半径（`Outline.minCornerRadiusPx()`，px），防止折射破形。
- 库 API 签名（反编译 AAR 确认）：`blur(BackdropEffectScope, Float /*px*/, TileMode)`；`lens(BackdropEffectScope, Float /*refractionHeight px*/, Float /*refractionAmount px*/, Boolean, Boolean)`。注意库的 `lens` 第一参是折射**高度**、第二参是折射量，与常见「宽,高」直觉相反，已按库元数据参数名 `refractionHeight / refractionAmount / depthEffect / chromaticAberration` 传参。

档位计划（`internal fun glassOps(tier)`，纯 JVM 可测）：
- `AGSL` / `BLUR`：`[COLOR_FILTER, BLUR, LENS]`，顺序固定；
- `STATIC`：`[COLOR_FILTER]`，不含 BLUR / LENS。

## 5. API <31 降级（STATIC 档）

- 该档没有 RenderEffect 模糊、也没有运行时着色器；effects 计划只保留 `COLOR_FILTER`。
- 仍走 `drawBackdrop` 采样链路：`base` 默认透明，身后内容**继续透出**，只是不做模糊，绝不退回不透明白块。
- 白罩 alpha 抬到 `0.40f`（区间 0.35–0.5）；层次由库的 `Highlight` 高光 + `InnerShadow.Default` 内阴影补足。
- 无采样源兜底（`LocalBackdrop.current == null`，如预览 / 纯单测）：退化为 `Modifier.background(白罩 0.40 alpha)`，不模糊、不采样整屏。

## 6. `base` 取值收紧与调用点处置

规则：`base` 只允许 `Color.Transparent`（默认，真玻璃）或实心强调色（主按钮 / FAB）；中性不透明底改为同色低 alpha。

- 已从 `base = Tok.card` 改为 `Color.White.copy(alpha = 0.55f)`（同色低 alpha，仍可透出身后）：`Atoms.kt` 的 CircleBtn / SquareBtn / SheetIconBtn；`BottomCluster.kt` 导航 pill / 计时胶囊 / 内圆钮 / 搜索圆钮；`TimerSheet.kt` 面板；`ActivityScreen.kt` 工具胶囊；`AddActivity.kt` 类型菜单 / 滚轮；`TaskListScreens.kt` 气泡菜单。
- Sheet 面板（`TaskSheets.kt` / `ActivityExtras.kt` / `SettingsScreen.kt`）由 `base = Tok.bg` 改为 `Tok.bg.copy(alpha = 0.55f)`；吸顶背板（`AppShell.kt`）由 `0.95` 收到 `0.55`。
- 保留的实心基底（强调色 / 深色实心，属规则内例外）：
  - `Atoms.kt` `PillBtn`：`base = bg`（主按钮 accent / ghost / disabled 实心填充）；
  - `Atoms.kt` `FocusFab`：`base = Tok.fabBlue`（实心 accent FAB）；
  - `AddActivity.kt` `SaveCheckBtn`：`base = palette.accent`（实心 accent 选中钮）；
  - `Hint.kt` `HintBar`：`base = Tok.ink`（深色实心 toast，白字需要深色底保证对比度；非 `Tok.card`）；
  - 把手条：`TimerSheet.kt` `base = Tok.line`、`ActivityExtras.kt` `base = Tok.muted`、`AddActivity.kt` 放弃胶囊 `base = Tok.chipBg`（中性细条 / 灰胶囊，保持可见）。

### grep 验收（命令 + 结果）

```
$ grep -rn "base = Tok.card" app/src/main/java/
（无输出，0 处）
```

## 7. 「彩色渐变底 vs 纯色底渲染不同」如何证明

**本机结论：无法出图。** 本环境无 `/dev/kvm`、无 adb 设备，不能启动模拟器截屏，因此**没有**在本机产出「同一控件压彩色渐变底 vs 纯色底」的对照图，也**不**声称「已验证有明显差异」。可在 CI emulator 上按下列步骤核验：

1. 装包并起 API 34 emulator（沿用 `.github/workflows/shots.yml` 的镜像与 `:app:assembleDebug`）。
2. 出图入口沿用既有 `captureMode` / `startScroll` intent extra 模式（见 `AppShell` 与 `CaptureProbe`），不新增 §8.1 未登记源文件。
3. 两次启动同一屏（建议活动页 / 仪表板，背景有任务卡彩色渐变）：
   - 变体 A：背景铺彩色渐变（既有任务卡渐变底）；
   - 变体 B：背景铺纯色（同色纯色底）。
   - 分别截 `docs/shots/impl/<screen>.png`（A）与 `docs/shots/impl/<screen>_solid.png`（B）。
4. 用既有对照工具拼版：`python3 tools/compose_compare.py <screen>`（原型 / 实现并排；若要 A/B 直比，把两张 impl 图按该脚本同样的等比缩放并排即可）。
5. 判定：玻璃表面采样自身后画面，因此压在彩色渐变上时表面颜色 / 色散应随渐变变化；压纯色时应趋于均匀。两帧像素差异（md5 / 逐像素差）非空即说明采样随背景变化；若两帧逐像素完全相同，则采样链路未生效，需回查 `layerBackdrop` 挂接与 `LocalBackdrop` 下传。

> 说明：本改造**未**新增探针页 / 新源文件（避免触发规范闸门「私自扩范围」）。需要 A/B 直比时，直接复用既有出图入口两次截图即可。

## 8. 构建与单测结果

- `./gradlew :app:assembleDebug --offline`：**BUILD SUCCESSFUL**。
- `./gradlew :app:testDebugUnitTest --offline`：**BUILD SUCCESSFUL**；全部 80 个测试用例，failures 0、errors 0。其中新增 `GlassEffectsPlanTest` 5 个用例全绿：
  - `agslTier_isColorFilterBlurLens_inFixedOrder`
  - `blurTier_isColorFilterBlurLens_inFixedOrder`
  - `staticTier_containsNoBlur`
  - `staticTier_startsWithColorFilter`
  - `everyTier_startsWithColorFilter`
- 完整日志：`docs/evidence/glass_build.log`。

## 9. 本机无法验证、需 CI / 真机核验的项

1. **真实背景采样视觉效果**：玻璃是否透出并折射身后彩色内容，需在 emulator / 真机截图核验（本机无设备）。
2. **彩色底 vs 纯色底的像素级差异**：本机无法出图，按 §7 步骤在 CI emulator 截两帧后用 `tools/compose_compare.py` 比对。
3. **<31 降级真机表现**：需在 API 24–30 设备 / 镜像上确认白罩 + 高光 + 内阴影层次仍可读、且基底透明透出内容（本机只有编译级验证）。
4. **计时面板展开时采样是否包含缩放变换**：`layerBackdrop` 已包住被缩放层，理论上录制最终画面；需在 emulator 打开计时面板、观察浮层玻璃采样是否跟随微缩后的内容，做最终确认。
