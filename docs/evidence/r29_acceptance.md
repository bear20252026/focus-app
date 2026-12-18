# Focus App R29 验收记录（全面修复 + 整体架构升级）

- 日期：2026-12-18
- 基线：`origin/main` `b4f30b1`（R28）；审计依据 `docs/evidence/r28_audit.md` + `docs/evidence/audit/{A,B,C,D}_*.md`
- 集成分支：`r29/integrate`
- 版本：`versionCode 9` / `versionName 1.8`（`80d62c8`）
- 说明：所有编译 / 单测 / 模拟器验证均经 GitHub Actions（本机未运行 gradle）；P0/P1 与架构升级项逐条如实标注 DONE / PARTIAL。

## 1. 子代理分支与提交

| 线 | 分支 | HEAD | 说明 |
|---|---|---|---|
| A API 兼容 | `r29/api-compat` | `5c29626` | P0-01 脱糖 + 渠道门禁；P1-01 旧版分享权限与降级；CI 低版本矩阵 |
| B 添加活动 | `r29/add-activity` | `bb473dd` | P0-02 脏态保存；B-23 闸门拒绝反馈；B-17 工作内容输入 + 任务选择器 |
| C 入口与假设置 | `r29/entry-fixes` | `87704fe` | P1-02 紧凑态入口；P1-03 通知真实闭环（智能提醒撤下）；P1-04 搜索全量；B-22 / B-24 |
| D CI/截图 | `r29/shots-ci` | `2804f09` | P1-05 脚本止血；D-06/07/08/09；shots 全量绿**未验证** |
| E 架构升级 | `r29/arch-core` | `2ffeaed` | AppState 拆 7 个领域 facade；A-03/04/05/06/07/15/16/17、B-12/13/26、A-11 |
| H 发布就绪 | `r29/release-hygiene` | `5dd21e1` | P1-07 条件签名 + R8 + proguard + release.yml；D-10/11/12 |
| F 数据一致性 | `r29/data-consistency` | 无提交（`ddebca6`） | **未执行**：子代理因工时预算耗尽未开始 |
| G 视觉无障碍 | `r29/ui-a11y` | 无提交（`ddebca6`） | **未执行**：子代理因工时预算耗尽未开始 |

集成：`r29/integrate` = `b4f30b1` + audit docs + 上述已交付分支（E 与 B/C 合并冲突由 Organizer 人工解决：`LocaleHelper.kt` 合并 `isZh` 与 `isoDate(ms, zone)`；`State.kt` 保留 `notifications` 转发并接入 `activitySession` + `RecordResult/detail`；`AppShell.kt` 同时传 `onAddSave` 与 `onScrollProbe`；`SettingsFacade`/`ActivitySession` 同步签名）。版本升级提交 `80d62c8`。

## 2. 各线 CI 结果

| 分支 | Workflow | Run | 结论 |
|---|---|---|---|
| r29/api-compat | Build APK | [50259804880](https://github.com/bear20252026/focus-app/actions/runs/50259804880) | SUCCESS，单测 348 全绿，assembleDebug 成功 |
| r29/api-compat | crash-check | [50261221220](https://github.com/bear20252026/focus-app/actions/runs/50261221220) | SUCCESS：API 34/30/26/24 四档全 PASS |
| r29/add-activity | Build APK | [50250037191](https://github.com/bear20252026/focus-app/actions/runs/50250037191) | SUCCESS，单测 351 全绿 |
| r29/entry-fixes | Build APK | [50249110530](https://github.com/bear20252026/focus-app/actions/runs/50249110530) | SUCCESS，单测 357 全绿 |
| r29/arch-core | Build APK | [50252835044](https://github.com/bear20252026/focus-app/actions/runs/50252835044) | SUCCESS，单测 349 全绿 |
| r29/shots-ci | Build APK | [50257067324](https://github.com/bear20252026/focus-app/actions/runs/50257067324) | SUCCESS，344 全绿，静态闸门接入通过 |
| r29/shots-ci | crash-check | [50257067475](https://github.com/bear20252026/focus-app/actions/runs/50257067475) | SUCCESS：API 30/34 |
| r29/shots-ci | emulator-shots | [50257067291](https://github.com/bear20252026/focus-app/actions/runs/50257067291) | 截至收口仍 `in_progress`，双档有效率未取证（**PARTIAL**） |
| r29/release-hygiene | Build APK | [50250839422](https://github.com/bear20252026/focus-app/actions/runs/50250839422) | SUCCESS，344 全绿 |
| r29/release-hygiene | Release（临时测试 keystore） | [50249808450](https://github.com/bear20252026/focus-app/actions/runs/50249808450) | SUCCESS：R8 + assembleRelease + apksigner verify 通过（测试签名，非发布产物） |
| r29/release-hygiene | Release（缺 Secrets 分支） | [50249658324](https://github.com/bear20252026/focus-app/actions/runs/50249658324) | FAILURE（符合预期：明确报缺少 release Secrets） |
| r29/integrate `80d62c8` | Build APK | [50262528281](https://github.com/bear20252026/focus-app/actions/runs/50262528281) | SUCCESS |
| r29/integrate `80d62c8` | crash-check | [50262533700](https://github.com/bear20252026/focus-app/actions/runs/50262533700) | SUCCESS |

## 3. 逐项验收（P0 / P1）

| 编号 | 状态 | 证据 / 说明 |
|---|---|---|
| **P0-01** API24/25 脱糖 + NotificationChannel 门禁 | **DONE** | `coreLibraryDesugaring` + `desugar_jdk_libs 2.1.5`（`app/build.gradle.kts`）；DEX 实测 `j$/time` 358 处（基线 0）、残留 `Ljava/time` 60 处主要在脱糖库自身 dex；`TimerService.createChannels()` SDK<O 早退 + `@RequiresApi(O)` 隔离；crash-check API 24/26/30/34 四档冷启 + 进活动页 + 尝试计时全 PASS（run 50261221220） |
| **P0-02** 添加活动脏态保存 | **DONE** | `AppShell` 单入口 `addSave`：放行落库（kind/start/end/taskId/detail）后 pop；放弃药丸仅退出不落库；默认草稿顶栏保存钮共用同一入口；`AddActivitySaveFlowTest` 7 例 |
| **P1-01** API24–28 分享图落库 | **DONE（模拟器链路 PARTIAL）** | Manifest `WRITE_EXTERNAL_STORAGE maxSdkVersion=28` + FileProvider（`file_paths.xml`）；导出前按需请求权限；被拒/失败降级 FileProvider 缓存 `content://`，再失败纯文案分享；纯函数 4 例单测。旧版本「拒绝权限→FileProvider」未做仪器化真机断言（PARTIAL） |
| **P1-02** 紧凑态计时胶囊入口 | **DONE** | `BottomCluster.kt` 紧凑态主体独立热区 `st.openTimer()` + contentDescription + 触觉，与圆环/播放分区不重叠 |
| **P1-03** 提醒假生效 | **PARTIAL（诚实的部分完成）** | 通知走真实闭环：独立键 `notifications`（旧 `reminders` 迁移）、`MainActivity` 请求 POST_NOTIFICATIONS、`TimerService.postFinishNotification()` 读取该键决定相位完成通知；设置页假「智能提醒」重复行与字段已撤下。AlarmManager/WorkManager 定时提醒未实现（已撤下而非留假开关）；常驻前台服务通知受系统约束不受开关关闭。见 `docs/evidence/r29_entry_fixes.md` |
| **P1-04** 搜索全量 | **DONE** | 去掉 `take(20)`；`SearchFilter` 纯逻辑全量过滤/计数 + LazyColumn 懒加载；`SearchFilterTest` 含第 25 条唯一样例；B-22 空查询禁用过滤钮 + SYSTEM 解析系统语言 |
| **P1-05** emulator-shots 止血 | **PARTIAL** | 代码完成：`tools/shots.sh` `_adb`/dump/screencap 超时+重试、路由校验+冷启恢复、scroll smoke 按 route 关闭并断言回主 Tab；`shots.yml` timeout 75min/concurrency/retention/glob；build 静态闸门全绿。**但全量双档「有效率≥0.90」未取证**：run 50250013097 暴露 `$8 unbound` 已修（2804f09），修复后 run 50257067291 收口时仍 in_progress；集成分支未重跑 shots。此项不得视为已验收通过 |
| **P1-06** 关键路径测试缺口 | **PARTIAL（基本未做）** | 未新增 androidTest / TimerService 生命周期仪器测试 / 真实 MediaStore 导出测试；无障碍无仪器断言；CI 已新增 API 24/26 低版本冒烟（覆盖 P0-01）。JVM 单测由 344 增至约 360+（各分支新增若干） |
| **P1-07** 发布就绪 | **PARTIAL（代码就绪，生产 Secrets 未配）** | `release` 条件从环境变量/Secrets 读签名（绝不入库）；`isMinifyEnabled=true` + 49 行保守 proguard 规则（枚举 `Lang/ThemeMode`、协程、Manifest 入口）；新增 `.github/workflows/release.yml`（dispatch、apksigner verify、sha256/md5、artifact）。临时测试 keystore 验证 R8 + 签名链路成功（run 50249808450，非发布产物）；**生产 release secrets 未配置，签名 Release 包未产出**；release 包未做模拟器冷启冒烟 |

## 4. 整体架构升级与 P2 项

| 项 | 状态 | 说明 |
|---|---|---|
| AppState 领域拆分 | **DONE** | `core/State.kt` 由 372 行 god facade 拆为组合门面 + 7 个 internal facade：`Navigator`、`OverlayFacade`、`SessionUiState`、`SettingsFacade`、`TaskSession`、`ActivitySession`、`TimerSession`，外加 `AppViewModel` 组装；对外 API/行为/派生语义与既有单测兼容（349 例绿，run 50252835044）；文档 `docs/evidence/r29_arch_refactor.md` |
| A-03 双轨 fallback | DONE | 删除 core 自持 `_actSheetFallback`，兜底桥封进 `LocalOverlayBridge` |
| A-04 overlayBridge 收敛 | DONE（以 KDoc 约定替代注解） | classpath 无 androidx.annotation，未强加 `@MainThread`，KDoc 明确主线程与唯一注入点 |
| A-05 `actCardLabelText` 去重 | DONE | 上提 `ui/screens/ActCardLabels.kt` |
| A-06 死常量 `ACT_CARD_KEYS` | DONE | 删除，统一引用 core 默认键 |
| A-07 `SquareBtn`/`NavInactive` 死代码 | DONE | 删除 |
| A-08/B-16 `setCustomDuration` | PARTIAL | 仍被两个控制器回归锁测试直接调用，保留并 KDoc 标注无 UI 入口；延长口径唯一为 `addMinutes` |
| A-09 设置图标 `onAccent` | 未做 | 属 G 线（未执行） |
| A-11 spec 登记表 | DONE | `tools/spec_lint.py` §8.1 对齐 94 个实际源码文件，未登记 WARN 清零，FAIL 0 |
| A-15 LauncherIcon ioScope | DONE | 去掉常驻 ioScope，改每次切换一次性协程 |
| A-16 CaptureProbe | DONE | 移出主代码，改局部 `onScrollProbe` 回调 seam |
| A-17 weekday 公共件 | DONE | `ui/common/Weekdays.kt` 替换 7 处重复 |
| B-12 语言单一来源 | DONE | 文件快照 `filesDir/focus/lang` 优先、旧 prefs 迁移回退；删除失效 recreate 分支 |
| B-13 时区 | DONE | `isoDate(ms, zone)` 重载，7 处调用传 `clock.zone()` |
| B-26 `actSelectedMs` 复位 | DONE | `UiBridge.reset()` 补 null + 单测 |
| B-17 工作内容 / 任务选择器 | DONE | 逐行 BasicTextField 落库 `record.detail`（兼容旧数据）；Focus 任务选择器回填 `taskId` |
| B-22 / B-24 | DONE | 搜索空查询禁用过滤钮 + SYSTEM 语言解析；引导颜色步与图标步共用门禁 |
| B-04~B-11、B-14、B-15、B-18~B-21、B-25、B-27、B-28 | **未做（PARTIAL）** | 属 F/G 线，本次会话工时预算耗尽未能开工（无代码改动、无提交）；仅 B-14 调试日志与 B-13 由其他线顺带处理 |
| C-02~C-13（触控热区、分享实色、阶段三态、通知 rationale、滚轮/色块语义、浅色导出、首帧回调、遮罩令牌、死入口等） | **未做（PARTIAL）** | 属 G 线，未开工 |
| C-14 CI 视觉覆盖 | **未做** | 依赖 P1-05 全量 shots 先绿 |
| D-06/D-07 分支 glob、并发/超时/retention | DONE | 三 workflow 统一 glob / concurrency / timeout / retention（`build.yml`、`shots.yml`、`crash-check.yml` 合并且保留 A 线的 API24/26 矩阵） |
| D-08 静态脚本接入 build.yml | DONE | theme/spec/path/color/icon/launcher + tools/tests 接入；缺基线时 color/icon 明确 SKIP exit 0；集成构建实测通过（run 50262528281） |
| D-09 测试时区固定 | DONE | 新增 `FixedTimezoneRule` + 相关测试显式 `TEST_ZONE=Asia/Shanghai` |
| D-10 仓库卫生 | DONE（字体/.git 仅评估不处理） | 清理 33 个残留 worktree；`r25/c-glass`（`f9f1c01`）记录后删分支；字体 41MB 子集化不可行（用户输入中文需全量字形）、`.git` 69MB 不重写历史；见 `docs/evidence/r29_hygiene.md` |
| D-11 性能红线 | PARTIAL | 用 crash-check CI artifact 采样冷启（API30 直落 2.07–2.32s；API34 受通知权限弹窗影响）；Baseline Profile 评估本轮不引入；见 `docs/evidence/r29_perf.md` |
| D-12 R28 验收补档 | DONE | `docs/evidence/r28_acceptance.md` |

## 5. 未完成 / PARTIAL 清单（诚实汇总）

1. **P1-05 / emulator-shots**：修复已合入但全量双档 `有效率 ≥ 0.90` 未取得绿轮证据（D 线 run 50257067291 收口时仍 in_progress；集成分支未重跑 shots）。不得宣称 shots 通过。
2. **P1-06 测试补强**：androidTest（TimerService 生命周期、真实 MediaStore 导出、无障碍仪器断言）未新增。
3. **P1-07 发布**：生产 release Secrets 未配置，签名 Release 包未产出；release 包未做冷启冒烟。
4. **P1-03 提醒**：仅通知真实闭环；定时/重复智能提醒未实现（已撤下假开关）。
5. **P1-01 旧版本分享**：拒绝权限→FileProvider 降级分支有纯函数单测，缺仪器化真机断言。
6. **F 线数据口径（B-04~B-11、B-15、B-19、B-20、B-25、B-27、B-28 等）与 G 线视觉无障碍（C-02~C-13、A-09、B-18、B-21）**：两个子代理因会话工时预算耗尽未开始，全部保持 R28 基线状态。
7. **A-08/B-16 `setCustomDuration`**：保留（被 2 个测试直接调用），无 UI 入口已文档化。
8. **shots run 50257067291** 可能仍在 GitHub Actions 中运行，后续可直接查看其结论与 artifact manifest。

## 6. 版本与 APK 校验

- `versionCode 9` / `versionName 1.8`（`app/build.gradle.kts`，提交 `80d62c8`）。
- 集成分支 Build run [50262528281](https://github.com/bear20252026/focus-app/actions/runs/50262528281) 产物 `focus-app-debug`（`app-debug.apk`，40,124,605 字节 artifact 压缩包）；校验值与 main 构建产物以收口时实测为准（见下方附记）。
---

## 7. 收口附记（2026-12-18）

- `r29/integrate` 已合入 `main`：merge commit `1db7914`（父 `b4f30b1` + `1fdc43f`）。
- `main` 提交 `1db7914` CI：
  - Build APK [50266176388](https://github.com/bear20252026/focus-app/actions/runs/50266176388) **SUCCESS**：`UNIT_TEST_SUMMARY files=69 tests=373 failures=0 errors=0 skipped=0`；`assembleDebug` 成功；静态闸门（theme/spec/path/color/icon/launcher + tools unittest）全部通过（icon/color 缺基线时 SKIP，tools unittest 4 tests OK）。
  - crash-check [50266176096](https://github.com/bear20252026/focus-app/actions/runs/50266176096) **SUCCESS**（API 34/30/26/24）。
  - emulator-shots [50266176202](https://github.com/bear20252026/focus-app/actions/runs/50266176202) 进入运行；全量双档绿轮结果未纳入本次收口证据（P1-05 仍为 PARTIAL）。
- 最终调试 APK 已从 main Build run 50266176388 的 `focus-app-debug` artifact 下载并覆盖 `/home/user/Doubao/chats/38460199372331266/FocusApp-debug-r29.apk`：
  - 字节数：**40,819,071**
  - `versionCode = 9` / `versionName = 1.8`，`minSdkVersion = 24`
  - md5：`c71b5b1ff023ea4e60802d615acb0bf9`
  - sha256：`6b71c77f7445fc2ef5cc789cab02c6baa4b7ec66f807ab7266632324641a67fa`
  - 签名：debug 证书 `CN=Focus Debug`，SHA-256 `9c189394a4daf37f10ab8e3a809947740c7c0338f63a347cb68aa7cd488b01da`（与 R28 一致，可覆盖安装）
- 该文档附记提交为 docs-only（不改 APK 内容）。
