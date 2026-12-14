# 应用图标（Launcher Icon）真功能 — 验收证据

> 范围：把「应用图标」从假功能做成真功能：三套可真实替换桌面图标的 launcher icon
> （5 密度位图 + adaptive/round XML），Manifest 用 3 个 activity-alias 切换，运行时按持久化
> `appIcon` 启用对应 alias；引导页选图标改为三枚 96dp 饱满正圆。
> 包名：`com.focus.app`　APK：`app/build/outputs/apk/debug/app-debug.apk`（34,907,339 字节）

## 1. 交付文件清单

### 1.1 新增源码 / 脚本

| 文件 | 作用 |
| --- | --- |
| `tools/gen_launcher_icons.py` | 可复跑图标生成脚本（Pillow + 工程内 Noto 字体；灯形由 `Ico.Lamp` 同口径 path 栅格化合成）。改设计后重跑即可再生成全部资源。 |
| `app/src/main/java/com/focus/app/core/LauncherIcon.kt` | alias 映射与运行时切换：`COUNT=3`、`aliasClassName(index)`、`aliasComponent(context,index)`、`apply(context,index)`（`DONT_KILL_APP`）。 |
| `app/src/test/java/com/focus/app/core/LauncherIconTest.kt` | 纯 JVM 单测：下标→alias 类名映射、越界归一化、计数与 Manifest 对齐。 |
| `app/src/test/java/com/focus/app/shot/Shots_Launcher.kt` | Paparazzi 出图测试（独立于 `ShotsTest.kt`），渲染引导页选图标态。 |

### 1.2 修改源码

| 文件 | 改动 |
| --- | --- |
| `app/src/main/AndroidManifest.xml` | `MainActivity` 去掉 LAUNCHER intent-filter（仅 `exported=true` 普通 activity）；新增 `Launcher1/2/3` 三个 activity-alias，`targetActivity=.MainActivity`，各带 `MAIN+LAUNCHER`、自己的 `icon/roundIcon/label`；默认仅 `Launcher1` enabled=true。 |
| `app/src/main/java/com/focus/app/MainActivity.kt` | `onCreate` 先 `AppState(applicationContext)`，再 `LauncherIcon.apply(this, st.appIcon)`，按持久化图标落一次桌面图标。 |
| `app/src/main/java/com/focus/app/ui/screens/Onboarding.kt` | 图标候选改 96dp 饱满正圆；选中态用 `drawBehind` 画 3dp 白缝 + 3dp accentDark 环；点选写入 `appIcon`、即时 `LauncherIcon.apply` 并弹 Toast。 |
| `app/src/main/res/values/strings_common.xml`、`app/src/main/res/values-en/strings_common.xml` | 新增成对文案 `app_icon_switched`：「已切换应用图标」 / "App icon changed"。 |

### 1.3 生成的图标资源

- 位图（旧版方形/圆形掩码，5 密度 × 3 套）：
  `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_{1,2,3}.png`、
  `ic_launcher_{1,2,3}_round.png`、`ic_launcher_{1,2,3}_fg.png`（自适应前景层）。
- 分层自适应图标（API 26+）：
  `app/src/main/res/mipmap-anydpi-v26/ic_launcher_{1,2,3}.xml`、`ic_launcher_{1,2,3}_round.xml`。
- 背景层：`app/src/main/res/drawable/ic_bg_gradient.xml`、`ic_bg_white.xml`。

## 2. 图标资源规格（实测）

### 2.1 旧版方形/圆形掩码位图边长

| 密度 | 屏幕倍率 | 方形/圆形掩码 px | 自适应前景层 px（108dp 画布） |
| --- | --- | --- | --- |
| mdpi | 1x | 48 | 108 |
| hdpi | 1.5x | 72 | 162 |
| xhdpi | 2x | 96 | 216 |
| xxhdpi | 3x | 144 | 324 |
| xxxhdpi | 4x | 192 | 432 |

自适应图标为 108dp 画布（72dp 可视安全区 + 上下各 18dp 摆动区）；前景层部件落在安全区内。

### 2.2 三套形态

1. 渐变底（accent → accentDark）+ 白色 FOCUS 字标。
2. 白底 + accent 色 FOCUS 字标（1dp `#EDEFF2` 描边）。
3. 渐变底 + 白色灯形标（灯形各部件 alpha 与 `Glyphs.kt` 的 `Ico.Lamp` 一致：1.0 / 0.75 / 1.0 / 0.6）。

### 2.3 颜色口径（与 `Palette.of` 一致）

| 角色 | 值 |
| --- | --- |
| accent | `#5AA9F0` |
| accentDark | `#4A8BC5`（向黑混 0.18） |
| onAccent / 白 | `#FFFFFF` |
| 描边 stroke | `#EDEFF2` |

## 3. Manifest 核验（aapt2 xmltree）

### 3.1 命令

```bash
/home/user/.toolchain/sdk/build-tools/34.0.0/aapt2 dump xmltree \
  app/build/outputs/apk/debug/app-debug.apk --file AndroidManifest.xml
```

资源 ID → 图标名映射（`aapt2 dump resources`）：

| 资源 ID | 资源名 | 归属 alias |
| --- | --- | --- |
| `0x7f090000` | `mipmap/ic_launcher_1` | Launcher1（icon） |
| `0x7f090002` | `mipmap/ic_launcher_1_round` | Launcher1（roundIcon） |
| `0x7f090003` | `mipmap/ic_launcher_2` | Launcher2（icon） |
| `0x7f090005` | `mipmap/ic_launcher_2_round` | Launcher2（roundIcon） |
| `0x7f090006` | `mipmap/ic_launcher_3` | Launcher3（icon） |
| `0x7f090008` | `mipmap/ic_launcher_3_round` | Launcher3（roundIcon） |

### 3.2 关键输出行（摘自实机 APK 解包）

`MainActivity`（无 intent-filter，仅普通 exported activity）：

```
E: activity (line=27)
  A: android:name(0x01010003)="com.focus.app.MainActivity"
  A: android:exported(0x01010010)=true
```

`Launcher1`（默认启用）：

```
E: activity-alias (line=60)
  A: android:icon(0x01010002)=@0x7f090000
  A: android:name(0x01010003)="com.focus.app.Launcher1"
  A: android:enabled(0x0101000e)=true
  A: android:targetActivity(0x01010202)="com.focus.app.MainActivity"
  A: android:roundIcon(0x0101052c)=@0x7f090002
  E: intent-filter
    A: android:name(0x01010003)="android.intent.action.MAIN"
    A: android:name(0x01010003)="android.intent.category.LAUNCHER"
```

`Launcher2`（禁用）：

```
E: activity-alias (line=46)
  A: android:icon(0x01010002)=@0x7f090003
  A: android:name(0x01010003)="com.focus.app.Launcher2"
  A: android:enabled(0x0101000e)=false
  A: android:targetActivity(0x01010202)="com.focus.app.MainActivity"
  A: android:roundIcon(0x0101052c)=@0x7f090005
  E: intent-filter  …  MAIN + LAUNCHER
```

`Launcher3`（禁用）：

```
E: activity-alias (line=32)
  A: android:icon(0x01010002)=@0x7f090006
  A: android:name(0x01010003)="com.focus.app.Launcher3"
  A: android:enabled(0x0101000e)=false
  A: android:targetActivity(0x01010202)="com.focus.app.MainActivity"
  A: android:roundIcon(0x0101052c)=@0x7f090008
  E: intent-filter  …  MAIN + LAUNCHER
```

核验结论：三个 alias 均指向 `MainActivity`，都含 `MAIN+LAUNCHER`；icon/roundIcon 资源 ID 两两不同；
同一时刻仅 `Launcher1` enabled=true。

## 4. 运行时切换逻辑

- 持久化：`State.kt` 中 `appIcon`（key `"appIcon"`，取值 0..2），`setAppIcon(i)` 落库；
  生产构造 `AppState(applicationContext)`。
- 启动落盘：`MainActivity.onCreate` 读取 `st.appIcon`，调用 `LauncherIcon.apply(this, st.appIcon)`。
- 引导页即时切换：`Onboarding.kt` 点选候选 → `st.setAppIcon(i)` → `LauncherIcon.apply(context, i)`
  → Toast（`R.string.app_icon_switched`）。
- `LauncherIcon.apply`：遍历 0..2，选中项置 `COMPONENT_ENABLED_STATE_ENABLED`，其余置
  `COMPONENT_ENABLED_STATE_DISABLED`，flags 用 `PackageManager.DONT_KILL_APP`（切换不杀进程）。
- 下标越界在 `aliasClassName` / `apply` 内 `coerceIn(0, COUNT-1)` 归一化。

## 5. 引导页选图标几何（实测）

| 项 | 数值 | 说明 |
| --- | --- | --- |
| 候选圆直径 | 96dp | `Modifier.size(96.dp).clip(CircleShape)` |
| 选中外环直径 | 102dp | accentDark，环厚 3dp |
| 白色缝直径 | 99dp | 白缝厚 3dp，夹在圆与外环之间 |
| 候选间距 | 24dp | `Arrangement.spacedBy(24.dp, CenterHorizontally)`，整行居中 |
| 环实现方式 | `drawBehind` 内 `drawCircle` | 规避子项测量把 102dp 环压回 96dp；未用嵌套 Box |

Paparazzi 渲染比例尺约 1.185 px/dp；三枚候选像素实测宽高 ≈ 113×114px（≈96dp），均为正圆，
选中态深色环 + 白缝可见。

## 6. 自动化测试结果

完整套件 `:app:testDebugUnitTest --offline`：**BUILD SUCCESSFUL，62 tests / 0 failures / 0 errors**。

其中本任务相关：

- `LauncherIconTest`：3 tests / 0 failures
  - `indexMapsToAliasClassName`：0→Launcher1，1→Launcher2，2→Launcher3
  - `outOfRangeClampsToEndpoints`：负数/MIN_VALUE→Launcher1，3/99→Launcher3
  - `aliasCountMatchesManifestEntries`：COUNT=3
- `Shots_Launcher`：1 test / 0 failures（出图 `docs/shots/impl/onboarding1_launcher.png`）
- `ShotsGlass`：4 tests / 0 failures（无回归）
- `ShotsTest`：1 test / 0 failures（既有全屏回归，未改动该测试类）

构建命令（串行，规避 4GB 内存并发问题）：

```bash
flock -w 900 /tmp/focusapp-build.lock env JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2 \
  /home/user/.toolchain/gradle-8.7/bin/gradle :app:assembleDebug --offline
```

## 7. 验收证据图

| 证据 | 路径 |
| --- | --- |
| 三套图标接触表（48dp/mdpi 与 192px/xxxhdpi 两排） | `docs/shots/diff/launcher-icons.png` |
| 引导页选图标实现截图（Paparazzi） | `docs/shots/impl/onboarding1_launcher.png` |
| 设计稿 / 实现局部放大（dp 区域 10,250,370,140，zoom 3，可看清正圆与描边） | `docs/shots/diff/onb_icon_row.png` |

局部放大由 `tools/crop_pair.py` 生成：

```bash
python3 tools/crop_pair.py --design docs/shots/proto/onboarding1_full.png \
  --impl docs/shots/impl/onboarding1_launcher.png \
  --dp 10,250,370,140 --out docs/shots/diff/onb_icon_row.png --zoom 3
```

## 8. 真机 adb 验证命令清单（本机无设备/无 KVM，需在真机上执行）

```bash
# 8.1 安装 debug 包
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 8.2 查看三个 alias 的启用状态（切换前后各跑一次；正常应只有一个 enabled）
adb shell dumpsys package com.focus.app | grep -E "Launcher[123]|enabled="

# 8.3 直接看 alias 组件块（含 enabled / targetActivity / icon）
adb shell dumpsys package com.focus.app | grep -A6 "activity-alias com.focus.app.Launcher"

# 8.4 当前解析到的桌面入口（应解析到被启用的 alias）
adb shell cmd package resolve-activity --brief com.focus.app

# 8.5 被禁用组件列表（未选中的两个 alias 应在此列）
adb shell pm list packages -d
# 或按组件过滤：
adb shell dumpsys package com.focus.app | grep -B1 DISABLED

# 8.6 在引导页点选另一枚图标后，重复 8.2/8.4：确认被启用的 alias 随之改变，
#     桌面长按图标 / 启动器刷新后显示对应新图标。

# 8.7 清数据回到默认图标①（持久化 appIcon 被清空，下次启动落 Launcher1）
adb shell pm clear com.focus.app
```

## 9. 约束符合性

- 未写死示例数据；`appIcon` 来自持久化状态。
- 中英文案成对（`values/` 与 `values-en/`）。
- 未使用 WebView。
- 未改动 `ShotsTest.kt`、`Glyphs.kt`；灯形仅复用 `Ico.Lamp` 同口径 path 生成 launcher 资源。
- 设置屏当前无图标切换入口（仅保留「更多选项可在设置中找到」文案）；本轮未要求补该入口。

## 10. 环境限制说明

- 本机 4GB 内存、无 swap，构建必须串行（`/tmp/focusapp-build.lock`  flock）。
- 无设备、无 `/dev/kvm`，模拟器无法启动；桌面图标在真机上的最终观感以第 8 节 adb 命令核验为准。
