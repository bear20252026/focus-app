# 启动闪退修复记录（2026-12-14）

本轮唯一目标：**App 能打开**。UI 与视觉工作全部暂停。

## 一、已定位并修复的根因

### 1. baseContext 被无条件替换（头号原因）
- 旧代码：`MainActivity.attachBaseContext` 无条件 `LocaleHelper.wrap(newBase, readSavedLang(newBase))`，
  而 `wrap()` 无条件 `createConfigurationContext(cfg)`，`readSavedLang()` 在未存过语言时默认返回 `Lang.ZH`。
  → 每个新装用户、每次冷启动，Activity 的 baseContext 都被换成一个 `createConfigurationContext` 出来的 Context，
  Display / WindowManager / 主题资源关联丢失，Android 11+ 与部分国产 ROM 直接启动崩溃。
- 修复（三处同时做）：
  1. `LocaleHelper.configFor()`：`SYSTEM` 或目标语言与 `configuration.locales[0]` 相同时返回 `null`；
     `wrap()` 据此**原样返回 base**，不再无意义替换。
  2. `readSavedLang()` 默认值 `Lang.ZH` → `Lang.SYSTEM`。
  3. `MainActivity.attachBaseContext`：不再替换 baseContext，改在 `super.attachBaseContext` **之前**调
     `applyOverrideConfiguration(cfg)`（符合 ContextThemeWrapper 的时序要求：必须早于 getResources()，
     只能调一次），并对 `IllegalStateException` 静默跳过；整个函数体 `runCatching` 兜底，
     任何异常都退回原始 `newBase` —— 宁可语言不生效，也不让 App 打死。

### 2. 图标 path 非法分隔符
- `ui/common/Glyphs.kt` 中四处「一个数字里出现第二个小数点」的写法，Compose `PathParser` 解析行为不一致，
  会抛 `IllegalArgumentException`，发生在首帧绘制 → 表现为秒退。
- 已修（全部补空格分隔）：
  | 图标 | 修复前 | 修复后 |
  |---|---|---|
  | Play(99) | `l.7.7-1.4` | `l .7 .7 -1.4` |
  | Coffee(106) | `c.9-.9.9-1.6 0-2.4` | `c .9 -.9 .9 -1.6 0 -2.4` |
  | Star(219) | `l2.8 5.8 6.2.9-4.5` | `l 2.8 5.8 6.2 .9 -4.5` |
  | Hourglass(196) | `c0 1.4.7 2.4` | `c 0 1.4 .7 2.4` |
- `Glyph()` 里 `PathParser().parsePathString(d).toPath()` 已包 `runCatching`，失败回退空路径（不崩）+ `Log.e` 打出 d 串。
- 新增 `tools/path_lint.py`：扫全部 `Part.Fill/Part.Stroke` 的 d 串，命中连续小数点即退出码 1。
  当前结果：`checked=57 bad=0 PASS`。

### 3. activity-alias 名字非法（额外发现）
- Manifest 原为 `android:name="Launcher1"`（裸名、无包名），`ComponentName(context, "Launcher1")`
  在 `setComponentEnabledSetting` 时会抛 `IllegalArgumentException`。
- 已改为 `.Launcher1/2/3`（相对写法，AAPT 补包名），并在 `LauncherIcon` 增加
  `aliasFqcn(context, index) = packageName + "." + 短名`，运行期组件名与 Manifest 一致。
- `MainActivity` 里的 `LauncherIcon.apply()` 也已包 `runCatching`，切图标失败不连累启动。

## 二、崩溃取证（下次装包即可自己交栈）
- 新增 `core/CrashLog.kt`：`Thread.setDefaultUncaughtExceptionHandler` 把完整栈写入
  `filesDir/crash/last.txt`，然后交回系统默认处理器（不吞异常）。
- 下次启动若该文件存在，用**系统 AlertDialog**（不依赖 Compose，避免二次崩溃）弹出
  「上次崩溃：<异常行>」，带「复制堆栈」按钮 —— 用户无电脑也能一键复制发给我们。
- 新增 `.github/workflows/crash-check.yml`：`reactivecircus/android-emulator-runner`，
  **API 34 + API 30 双 matrix**，先跑 `path_lint.py`，再装 `app-debug.apk`，
  `adb shell am start -W` 冷启 → 校验 `pidof` 进程仍在 → `screencap` 首帧 →
  抓 `logcat -d -b crash`、`logcat -d *:E`、`run-as cat files/crash/last.txt` 全部上传 artifact；
  命中 `FATAL EXCEPTION` 或 crash buffer 非空即 job 失败。

## 三、依赖解禁（按用户授权）
`docs/DEV_SPEC.md` 三处已改：
- §1 依赖表 → 「白名单制」，新增 §1.1 白名单表；
- §1 原「**禁止**新增任何第三方依赖」→ 改为白名单制，禁止清单收敛为
  material-icons-extended / navigation-compose / hilt / dagger / accompanist；
- §6 红线第 5 条 → 「引入 §1.1 白名单外的新依赖」。
- §1.1 已登记：`io.github.kyant0:backdrop:2.0.2`（液态玻璃材质，控件与浮层专用、正文禁用；
  APK +3.7MB）、传递依赖 `shapes:1.2.1`、`annotations:26.1.0`、`org.jetbrains.compose:*`。
- `tools/spec_lint.py` 的 `DEP_WHITELIST` 已加 `backdrop` / `shapes`，`spec_lint` 当前退出码 0。
- 注意：backdrop 需 Compose 1.13+ / compileSdk 37+，**本轮未写入 build.gradle.kts**，
  须与工具链升级同批接入，否则解析失败。

## 四、构建与测试（真实执行，非声明）
- `:app:assembleDebug --offline` → `BUILD_EXIT=0`，产物 `app/build/outputs/apk/debug/app-debug.apk`，35.2MB，14:12。
- `:app:testDebugUnitTest --offline` → `TEST_EXIT=0`，全绿。
- `python3 tools/path_lint.py` → `checked=57 bad=0 PASS`。
- `python3 tools/spec_lint.py` → 退出码 0。

## 五、诚实说明：本机仍给不出真实 crash log
本机无 `/dev/kvm`、`adb devices` 为空 → 模拟器起不来、无法真机冷启，
所以「emulator 冷启通过」这一步**本地无法完成**。可执行的取证路径有两条：
1. 把 APK 装到手机，若仍崩，`CrashLog` 会在下次启动弹「上次崩溃」→ 截图或点「复制堆栈」发我；
2. 把仓库推到 GitHub 跑 `crash-check.yml`，artifact 里直接有 API 30/34 的 crash buffer、错误日志与首屏截图。
在任何一条拿到干净冷启之前，本轮只声明「已修三条已确认的崩溃路径 + 已建立崩溃取证」，不声明「已修好」。
