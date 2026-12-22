# Focus · Android 原生版（Kotlin + Jetpack Compose）

把已验收的 HTML 原型 `focus-app.html` 重写为原生 Android 工程，**中英双语**，按 `docs/DEV_SPEC.md` 的规范与文件所有权并行开发。

**产品方向（已定版）**：保留并 elevate **Apple 风格的 Liquid Glass 视觉**（iOS 26 美学），用原生 Kotlin + Jetpack Compose 实现（`io.github.kyant0:backdrop:2.0.2`），不替换为 Material 3 风格。玻璃层只落在浮动功能层（底栏 tab pill、搜索 orb、计时 capsule、顶栏图标胶囊、popover、渐进模糊标题）；内容卡片保持干净、克制的纯色面，让玻璃在其后真实折射 / 模糊。

---

## 1. 怎么跑起来

1. 用 Android Studio（Koala 及以上，需 **JDK 17**）`File → Open` 选择本仓库根目录。
2. Gradle 由 wrapper 锁定：`gradle/wrapper/gradle-wrapper.properties` = **Gradle 9.9.3**；`./gradlew assembleDebug` 即可构建（wrapper 脚本已入库）。
3. 直接 Run `app` 即可。
4. 跑规范闸门（不需要 Android SDK）：
   ```bash
   python3 tools/spec_lint.py          # 中文报告；存在 FAIL 时退出码 1（CI 阻断）
   python3 tools/spec_lint.py --json    # 机器可读
   python3 -m unittest discover -s tools/tests
   ```

### 构建基线

| 项 | 值 |
|---|---|
| AGP | 9.5.3 |
| Kotlin / Compose plugin | 2.5.0 |
| Gradle | 9.9.3（wrapper） |
| compileSdk | 37（minor 2） |
| targetSdk | 36 |
| minSdk | 24 |
| versionCode / versionName | 10 / 1.9（基线 `2e72687`；R31 集成收口由 organizer 统一升 **11 / 2.0**，本分支不改版本号） |
| 主源码 Kotlin | 96 个（`app/src/main/java`） |
| 测试源码 Kotlin | 91 个 JVM 单测 + 4 个 androidTest 仪器化测试 |

---

## 2. 工程结构（一文件一主人）

> 行数与文件清单以 `git ls-files 'app/src/main/java/**/*.kt'` 实测为准；完整归属表见 `DEV_SPEC §8.1`。

| 文件 | 职责 |
|---|---|
| `MainActivity.kt` | 入口、主题挂载、`attachBaseContext` 语言包装、计时驱动挂载 |
| `core/Tokens.kt` | 颜色/尺寸/字号/字重/字距/动效令牌，`Palette.of` 12 主题推导 |
| `core/State.kt` | 唯一状态容器 `AppState`、数据模型、持久化、**唯一计时引擎** |
| `core/Nav.kt` | `Route` / `TaskKind` / 导航栈与返回语义 |
| `core/LocaleHelper.kt` | `Lang`、locale 包装、日期/星期/时长格式化 |
| `core/TimerService.kt` | 计时前台服务：常驻 Chronometer 通知、相位完成提醒、STICKY 重建 |
| `core/NotifyBuilder.kt` | 通知纯描述模型（渠道 / 优先级 / 倒计时 / 模板插值） |
| `ui/common/Atoms.kt` | `Card / CircleBtn / SquareBtn / Pill / SectionHead / Chevron / PressableRow` |
| `ui/common/Icons.kt` | 统一 SF-like stroke 图标 API |
| `ui/shell/AppShell.kt` | 屏幕分发、滚动归属、tab/push 转场、`BackHandler` |
| `ui/shell/BottomCluster.kt` | 底部导航 + 计时胶囊 + **合并动效唯一实现** |
| `ui/shell/TimerSheet.kt` | 全屏计时面板、下拉关闭 |
| `ui/screens/Onboarding.kt` | 引导三步：选色 → 选图标 → 完成 |
| `ui/screens/Dashboard.kt` | 仪表板：引语、活动概要、时间线 |
| `ui/screens/TasksOverview.kt` | 任务总览：2×2 统计卡、已删除入口、FAB |
| `ui/screens/TaskListScreens.kt` | 5 个任务子页 + `SortSheet` + `PopOverlay` |
| `ui/screens/ActivityScreen.kt` | 活动页组装、近期活动卡、任务活动卡 |
| `ui/screens/ActivityParts.kt` | 活动页纯展示块（日期条/环/柱/时间线/底部胶囊） |
| `ui/screens/SettingsScreen.kt` | 设置页 + 语言三选一 |

字符串资源 8 对（`strings.xml` / `strings_common` / `strings_hint` / `strings_onb` / `strings_dash` / `strings_tasks` / `strings_act` / `strings_set`），中英键集合逐对一致；键前缀与归属见 `DEV_SPEC §9.2`。

---

## 3. CI 流水线（GitHub Actions）

| Workflow | 职责 |
|---|---|
| `build.yml` | 静态闸门（theme/path/spec/color/icon/launcher 资产 + tools 单测）→ JVM 单测 → 打 debug + release APK → 打印字节数并按预算阈值校验；独立 `android-test` job 在 API 34 模拟器上跑 `connectedDebugAndroidTest`。`spec_lint.py` 的 **FAIL 阻断 CI**，WARN 为历史积压暂不阻断。 |
| `crash-check.yml` | 真模拟器冷启矩阵（API 34 / 30 / 26 / 24）：断言前台包、crash buffer 为空、无 FATAL EXCEPTION、首帧非纯色。 |
| `shots.yml` | API 34 模拟器出图：`auto` / `static` 双玻璃档位 × **Light / Dark 双主题**；关键屏幕滚动过内容后截取。按 `shots/<theme>/manifest.tsv` 统计有效率，任一主题 **<90% 即失败**；漂移出 App 时按前台包断言恢复 / 冷启。 |
| `release.yml` | 手动触发：R8 混淆 + 签名校验 + 产物归档；`versionName` 动态读取 `app/build.gradle.kts`；release 包在 API 34 模拟器上做冷启冒烟（前台包 / crash buffer / 首帧）。 |

跨 workflow 复用 build 产物时，按 workflow 文件名 `build.yml` 动态解析最近一次成功 run，不硬编码 numeric workflow id。

### androidTest 覆盖（`app/src/androidTest/`）

- **TimerService**：start/stop 生命周期、API 26+ 渠道注册（状态渠道 LOW / 完成渠道 HIGH）、完成相位文案（Focus → Short break，不多跳相位）、通知文案跟随应用内语言（zh/en）、STOP 动作不走 FGS 兜底。
- **分享导出**：API 29+ 真实 MediaStore 写入并回写 `IS_PENDING=0`；FileProvider 缓存兜底产出 `content://` URI；无图降级 `text/plain`、有图 `image/png`；旧版存储权限 / 分区存储分支决策按 SDK 档位正确。
- **基础无障碍**：可点击控件必须有文本或 contentDescription；触摸目标 ≥48dp。
- **Manifest 组件契约**：分享降级 FileProvider 以 `<package>.fileprovider` 为 authority、非导出且授予 URI 权限；TimerService 已注册、非导出、前台类型 specialUse。

> 说明：androidTest 在 build.yml 的 API 34 模拟器 job 运行；API 24 / 26 / 30 / 34 冷启矩阵由 crash-check.yml 覆盖。CI 上 `./gradlew` 调用统一经 `tools/gradlew_retry.sh` 有限重试（仅网络 / 仓库解析类瞬时失败重试，最多 3 次，退避 10/30s）。

---

## 4. 本轮已实现

- **引导**：12 色主题选择（选中即全局联动）、应用图标选择、完成态落 Dashboard；完成后持久化，第二次启动直接进主界面。
- **仪表板**：用户/网格双入口、固定引语卡、活动概要（大号时段数 + FOCUS/休息统计）、8:00–20:00 真实时间线（条目按 `startMin` 与秒数映射高度）。
- **任务**：四张彩色统计卡（今日/即将到期/全部/已完成）、已删除入口、FAB；5 个子页各自的标题、副标题、排序项、空态；排序浮层与删除确认共用同一浮层容器。
- **活动**：190dp 进度环（跟随主题）、周柱状图（真实相对高度 + 零值弱化）、7 天日期条（真实日期）、区间摘要、纵轴刻度、任务活动卡、时间线、底部双胶囊。
- **设置**：分组列表、**语言三选一（跟随系统/中文/English，切换后 `recreate()` 立即整体刷新）**。
- **外壳**：tab 切换入场（alpha + translateY）、push 转场、`BackHandler` 按栈回退、edge-to-edge insets 消费。
- **计时**：单点引擎（按「开始时间戳 + 总时长」重算），暂停冻结、切模式复位、延长分钟、阶段切换、全屏面板下拉关闭。

---

## 5. 现状功能与未绑定项

原型中的任务详情 / 编辑页、搜索页、任务各编辑 sheet、添加活动弹层、分享活动弹层、年度概览**均已接线**，路由与源文件见 `DEV_SPEC §8.2` 对照表。

仍未绑定跳转 / 仅视觉态的条目：
- 设置页除「语言」与每日目标 / 周起始行之外的分组行（账户、订阅、同步、iCloud、学习、声音、实时活动、智能提醒、隐私、无障碍、关于、评价等原型占位项）；
- 设置各子页尚未落地。

上述占位项不构成半成品死链；后续功能开工前先在 `DEV_SPEC §8.1` 登记再实现。

---

## 6. 系统合规说明

- **前台服务（specialUse / pomodoro-timer）**：`TimerService` 声明 `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`，用途 subtype = `pomodoro-timer`。前台服务承载常驻倒计时通知（系统原生 Chronometer 渲染剩余时长），相位到点发高优先级提醒；后台 / 锁屏下计时仍需准确。通知刷新节奏为 5 秒一轮，剩余时长由时间戳模型重算，不做每秒自减。
- **备份与数据归属**：`android:allowBackup="false"` 禁止 adb / 云端自动备份，避免部分备份恢复出不一致的计时 / 任务状态。后续计划提供**用户显式触发的 JSON 导出 / 导入**备份流程（见 §7）。

---

## 7. 下阶段事项（按优先级）

1. 把屏内一屏专用字号 / 间距统一上提为命名常量，消掉剩余尺寸类 WARN。
2. 字体减重：移除打包的静态 TTF，改用系统 / 可下载字体（APK 体积目标 debug ≤ ~8MB）。
3. 数据备份：用户显式触发的 JSON 导出 / 导入流程（配合 `allowBackup=false`）。
4. 设置各子页、设置页「外观」12 色选择入口（与引导页选色共用同一套实现，不许出现第二个主题选择器）。
5. 正式版替换残留 iOS 语汇，并确认「休息 / 阅读」统计格语义。
6. 资源清理：自适应图标重做完成后，复核 `ic_onb_*.png` 与 launcher 图标是否仍有冗余副本（删除前 grep 引用）。

---

## 8. 下载与安装（真机反馈）

最新 debug APK 由 CI `Build APK` workflow 产物提供；release 包由 `Release` workflow 归档。

**安装步骤**

1. 用**系统浏览器**（Chrome / 系统自带浏览器）下载；**不要**在微信、QQ 等 App 的内置预览里直接点安装。
2. 在浏览器下载通知，或文件管理 → `Downloads` 里找到刚下载的 APK，点按安装。

**覆盖安装与卸载说明**

- debug 签名固定为本仓库 `keystore/focus-debug.jks`，**同签名**覆盖安装无需卸载旧包。
- 卸载会清除本机计时与任务记录，升级前请确认已不需要保留。

**校验包签名**

安装前可在能跑 `keytool` 的机器上核对证书指纹：

```bash
keytool -printcert -jarfile app-debug.apk | grep -A1 SHA256
```

指纹应与 `keystore/README.md` 记录的调试证书 SHA-256 一致；不一致说明 APK 不是本工程构建，请勿安装。

---

## 9. 文档索引

- `docs/ARCHITECTURE.md` —— 分层、AppContainer、持久化与迁移、计时引擎、外壳 / 浮层、导航路由、应用内语言、release/R8、CI 闸门
- `docs/DESIGN_SYSTEM.md` —— 主题令牌树、液态玻璃管线与三档降级、组件规则、排版 / 间距 / 形状、引言目录、截图矩阵
- `docs/DEV_SPEC.md` —— 开发规范（技术栈、令牌、状态、组件清单、红线、范围冻结、双语、职责归属）
- `docs/CONTRACT.md` —— 基础层接口契约（冻结 v1，含全部签名与 40 条公共字符串键）
- `docs/LINT_TRIAGE.md` —— 闸门口径与中文 / 文案字面量 triage 说明
- `docs/VISUAL_SPEC.md` —— 视觉规格补充
- `docs/README.md` —— 本文
