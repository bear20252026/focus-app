# R29 性能评估（D-11）

记录日期：2026-12-18
范围：冷启动耗时采样、Baseline Profile 评估、包体记录。本评估不阻塞主交付；数据来自 CI 模拟器，非真机基线。

## 1. 测量环境与方法

- 来源 workflow：`crash-check.yml`（cold-start 矩阵 API 34 / API 30），GitHub-hosted `ubuntu-latest` runner，x86_64 `google_apis` 模拟器，`-gpu swiftshader_indirect -no-snapshot -no-boot-anim`。
- 测量命令：`adb shell am start -W -n com.focus.app/.MainActivity`，读取 `Status` / `LaunchState` / `Activity` / `TotalTime` / `WaitTime`。
- 采样对象：main 基线 `b4f30b1`（R28 验收 commit）及其前两次 main 推送 `82cfe11` / `5b4273b`，均为安装后首次冷启（`LaunchState: COLD`）。
- 边界说明：
  - 模拟器为软件渲染，CPU/IO 与真机不同，数值只用于同环境纵向对比，不能当作真机启动指标。
  - 每个 API 级别每个 commit 仅 1 次采样，无预热、无多次平均，存在噪声。
  - 本套镜像的 `am start -W` 输出未打印 `ThisTime`（仅 `TotalTime` / `WaitTime`）。
  - API 34 首次启动会先弹出通知权限授权页（`GrantPermissionsActivity`），此时 `TotalTime` 包含授权弹窗耗时，不等于 MainActivity 自身启动耗时。

## 2. 冷启动耗时采样

| Run | commit | API | 落地 Activity | LaunchState | TotalTime (ms) | WaitTime (ms) |
|---|---|---|---|---|---|---|
| [50093448720](https://github.com/bear20252026/focus-app/actions/runs/50093448720) | b4f30b1 | 34 | GrantPermissionsActivity（权限弹窗） | COLD | 3522 | 3636 |
| [50093448720](https://github.com/bear20252026/focus-app/actions/runs/50093448720) | b4f30b1 | 30 | com.focus.app/.MainActivity | COLD | 2065 | 2066 |
| [50080667819](https://github.com/bear20252026/focus-app/actions/runs/50080667819) | 82cfe11 | 34 | GrantPermissionsActivity（权限弹窗） | COLD | 3821 | 3837 |
| [50080667819](https://github.com/bear20252026/focus-app/actions/runs/50080667819) | 82cfe11 | 30 | com.focus.app/.MainActivity | COLD | 2321 | 2323 |
| [50079459915](https://github.com/bear20252026/focus-app/actions/runs/50079459915) | 5b4273b | 34 | GrantPermissionsActivity（权限弹窗） | COLD | 3054 | 3061 |
| [50079459915](https://github.com/bear20252026/focus-app/actions/runs/50079459915) | 5b4273b | 30 | com.focus.app/.MainActivity | COLD | 2315 | 2317 |

### 读数

- **直接落到 MainActivity 的冷启（API 30）**：2065 / 2321 / 2315 ms，区间约 2.07–2.32 s，中位数约 2.32 s（模拟器软件渲染环境）。
- **API 34**：三次采样均被首次通知权限授权页拦截，`TotalTime` 3.05–3.82 s 含弹窗等待；MainActivity 自身启动耗时在该矩阵未被直接度量。
- `WaitTime` 与 `TotalTime` 基本相等（差 ≤114 ms），说明等待资源/进程前置的时间占比很小，耗时主要在 Activity 启动与首帧绘制链路。

## 3. Baseline Profile 评估结论

**本轮不引入 Baseline Profile。**

- 现状：仓库无 `:benchmark`/macrobenchmark 模块，未依赖 `profileinstaller` / `benchmark-macro`；现有性能相关单测均为布局尺寸锁定（`*MetricsTest`），不度量启动帧耗时。
- 成本：
  1. 新增 macrobenchmark 模块并接入 `androidx.benchmark:benchmark-macro`、`androidx.profileinstaller:profileinstaller`；
  2. 需在模拟器/真机上生成基线 Profile（编译期 + 每次发版维护）；
  3. minSdk 24：Baseline Profile 在 API 28+ 原生生效，24/25 仅由 profileinstaller 做无操作兜底，低版本收益有限。
- 收益：对 Compose 重 UI 的启动与滚动 jank 通常有可观测改善，但收益需真机 benchmark 场景量化，当前模拟器单次 `am start -W` 数据不足以立基线。
- 本轮延后原因：
  1. shots 全量流水线在 main 仍连续红牌（审计 D-01），先做 CI 止血与主流程稳定，再谈性能优化基线；
  2. 尚无 benchmark 采集基建，贸然引入 Profile 无法在 CI 持续守护；
  3. 启动数值目前仅模拟器单次采样，缺真机对照。
- 本轮已做的性能相关动作：release 开启 R8 代码混淆（`isMinifyEnabled = true`）并补齐保守 ProGuard 规则；`release.yml` 负责产出 release 包并记录包体/指纹。
- 后续建议（R29 稳定后）：加 macrobenchmark `Startup` 场景，在 CI 模拟器或出包前生成 Baseline Profile；定义可复现的启动/包体红线并接入闸门。

## 4. 包体记录

### Debug 包（已实测）

| 项 | 值 | 来源 |
|---|---|---|
| APK | `app-debug.apk` | Build APK run [50093448548](https://github.com/bear20252026/focus-app/actions/runs/50093448548)（b4f30b1）产物 `focus-app-debug` |
| 大小 | 39,930,213 字节（约 38.1 MiB） | 下载 artifact 实测 `stat` |
| md5 | `1f4a2f1981f1b47c2a5edbf08e1f1b8e` | 实测 |
| sha256 | `8ecd13b088438868f1fe1266739db8cedda7e7b6631801b52d2e47beb667eec5` | 实测 |

包体主要构成（`app/src/main/res` 磁盘口径）：

- 字体：`res/font/` 4 个字重 Noto Sans SC TTF 合计 **41 MB**（regular/medium/bold/black 各约 10.6 MB），是包体最大头。任务标题、活动内容、引言均为用户输入/动态中文，不可做按字形子集化（会缺字方块）；可变字体替换作为后续候选，需重验排版与 Compose API 24/25 字重兼容（见 `r29_hygiene.md` §3）。
- 图标：各密度 mipmap 合计约 288 KB；drawable 约 292 KB。

### Release 包（R8 混淆后，测试 keystore 验证）

验证 run：[50249808450](https://github.com/bear20252026/focus-app/actions/runs/50249808450)（分支 `r29/release-hygiene`，commit `20066b4`，push 事件）。`minifyReleaseWithR8` 与 `assembleRelease` 均成功，`BUILD SUCCESSFUL in 2m 56s`；`apksigner verify` 通过。

| 项 | 值 | 说明 |
|---|---|---|
| APK | `app-release.apk` | R8 代码混淆开启；`shrinkResources` 关闭 |
| 大小 | 27,633,259 字节（约 26.35 MiB） | 日志 `stat -c %s` 实测 |
| md5 | `c00e72dedfc2e310777369201bd9adf7` | 实测 |
| sha256 | `90c9b1bc5e042547ad9956f672daf41d5a45b6bce80d0cde94f3f2fd49814ffe` | 实测 |
| 签名证书 SHA-256 | `a05906e501845f24f921484c72b832f076da89f80a72f388e2029ac8d5405ce4` | **runner 临时生成的测试 keystore**（CN=Focus Test），非生产证书，产物禁止发布 |

- 包体对比：debug 39,930,213 字节 → release 27,633,259 字节，减少约 12.3 MB（约 30.8%）；本轮资源裁剪未开启，降幅主要来自 R8 代码混淆与移除 debug-only Compose 工具代码。
- 边界与未测项：
  - 仓库未配置生产 release Secrets（`gh secret list` 为空），**生产签名 release 包未实测**；上表证书为测试 keystore。
  - release 包仅在 CI 完成编译、R8 与签名校验，**未在模拟器做冷启冒烟**（无 release 包冷启耗时数据）；后续可在模拟器对 release 包补一次 `am start -W` 对照。
  - 缺 Secrets 的失败分支已由首次验证 run [50249658324](https://github.com/bear20252026/focus-app/actions/runs/50249658324) 覆盖：明确报错「缺少 release Secrets」并退出 1，日志未泄露任何密钥。

## 5. 后续低成本测量项（不本轮实施）

- `crash-check.yml` 目前未把 `start.txt` 上传为 artifact；可在不改动模拟器脚本主体的前提下，把 `start.txt` 加入 `ci-artifacts/` 上传清单，使启动耗时随产物留存可查。本轮按约束未改动该 workflow。
- 可在 release 流水线或独立轻量 CI 中复用 `am start -W` 对 release 包做一次冷启冒烟，记录 R8 后启动耗时对照 debug。
