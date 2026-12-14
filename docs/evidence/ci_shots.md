# CI 真机出图核对证据（feat/round-c）

> 诚实性说明：本文件只记录**已经在 CI 上真实跑出、并被打开看过**的结论。
> 尚未出图 / 尚未核对 / 尚未计算的项，一律标注「未通过 · 待复测」，不计入通过。

## 0. 总体结论（写作时刻）

- **emulator-shots 出图：尚未成功。** 截至本文件写作，没有任何一张本轮真机截图被下载、打开或核对。
- **crash-check：通过。** run 49339588663，API 34 与 API 30 冷启动两个 job 均 success，首页可起、crash buffer 无致命异常。
- **液态玻璃真采样的像素差证明：尚未执行，无数字结论。**
- 进度卡在：模拟器启动 / 稳定性修复迭代中（见 §2、§4）。

## 1. 改动文件与 diff 要点

### 1.1 `tools/shots.sh`

- **新增设备稳定等待 `wait_device_stable()`**：在任何其他 adb 命令之前调用；反复读
  `sys.boot_completed`，要求**连续 3 次返回 1**，且每次 `adb shell echo ok` 回包成功；
  探针间隔 3s；总超时 300s，超时打印明确错误并返回非零，不静默继续。
- **主体封装 `main()` + 一次整体重试**：首轮因 adb 断连 / framework 未稳 / 起包失败退出后，
  重连设备（`wait-for-device` + 再等稳定）、清掉上一轮半成品产物，整体重跑一次；第二轮仍失败才把 rc 透传 CI。
- **locale 兜底广播后再次等稳定**：脚本侧 `setprop persist.sys.locale` + `LOCALE_CHANGED`
  广播同样可能再触发一次 framework 重启，广播后追加一次 `wait_device_stable`。
- **密度后下发**：CLI 密度开关在 emulator 37 不可用，改在稳定后 `adb shell wm density 420`。
- 主体内早期 `exit 1`（进程未起、crash buffer、去重、FATAL 收口）改为 `return 1`，以便外层重试封装接住。

### 1.2 `.github/workflows/shots.yml`

- **关闭 runner 自带 `disable-animations: true`**：该预步骤在 boot 后立刻下发
  `settings put global window_animation_scale 0`，正撞上 locale 触发的 framework 重启窗口，
  必撞 Broken pipe (32) / exit 224，脚本还没起跑 job 就红。动画缩放改由脚本稳定后自行关闭。
- **移除非法 / 废弃密度参数**：`-dpi-device 420`（obsolete 忽略）与 `-dpi 420`（unknown option，
  emulator 直接退出）均去掉；密度经脚本 `wm density 420` 下发。
- 保留 `-change-locale zh-CN`（中文断言需要），由脚本侧稳定循环配合吸收重启窗口。

### 1.3 未改动

- `app/src` 下业务代码：未改（发现的代码问题应交回上层，不在本任务域内自行修改）。
- `crash-check.yml`：未用 `-change-locale`，且本轮冷启动已 success，按约束未改。

## 2. CI run 结论与失败原因

| 轮次 | run id | workflow | sha | 状态 / 结论 | 失败原因（若有） |
|---|---|---|---|---|---|
| 上一轮 | 49321017265 | emulator-shots | a32c0f2 | failure | locale 重启竞态：runner 动画预步骤撞 Broken pipe (32) / exit 224，无 artifact。 |
| round 1 | 49339582913 | emulator-shots | 9dd0423 | failure | `-dpi 420` 被 emulator 37 判 `unknown option: -dpi`，模拟器进程退出，设备起不来；boot 轮询超时，无 artifact。脚本主体未执行。 |
| round 2 | 49343990574 | emulator-shots | e8deaee | **in_progress（待结论）** | 待观察：已去掉非法密度参数、改 `wm density 420`。 |
| — | 49339588663 | crash-check | 9dd0423 | success | API 34 / API 30 冷启动均通过。 |

## 3. 逐图核对表

**本轮尚未拿到 artifact，无图可核。** 下表为出图后应逐项核对的清单（占位，未填「通过」）。

| 文件名 | 屏幕 | 实际看到的内容 | 是否符合预期 | 问题 |
|---|---|---|---|---|
| — | — | （round 2 artifact 拉回后逐张 Read 填写；auto / static 两档都要） | — | — |

出图后必须逐项核对的断言（对应本轮改动）：

- 底部胶囊 `05:00`（计时胶囊 / 展开态胶囊）是否完整、未被底边裁切。
- 任务总览四色卡：图标（左上）是否压到数字 / 标签；四卡渐变是否正常。
- FAB（右下 62dp）是否盖住「已删除」行右侧箭头。
- Dashboard 引语：是否无白卡、居中衬线、署名右对齐。
- 玻璃控件是否**透出身后内容颜色**（不是纯白块）；逐图写判断依据（例：胶囊叠在蓝色渐变卡上，内部可见淡蓝）。
- static 档（<31 降级复现）：是否半透明白罩 + 1dp 亮暗描边 + 高光带，而非灰块 / 白块。

## 4. 像素差证明玻璃真采样

**尚未执行，无可复核数字。**

计划（待出图后落地）：
1. 先读 `tools/compose_compare.py`、`tools/crop_pair.py`（已确认二者为「设计稿 vs 实现」拼版工具，
   不直接做背景采样对照；不重复造轮子，另写一次性采样统计脚本）。
2. 对照思路：同一玻璃控件分别压在彩色渐变卡区域与纯色区域上，采样控件内部像素；
   给出差异像素占比、平均通道差（RGB mean abs diff）、内部饱和度 / 方差。
3. 判定口径：若两底色下控件渲染结果差异不显著（差异像素占比 < 约 2%），应判断为**未接真采样**，
   如实写明，不美化。

> 限制说明：`MainActivity` 仅接线 `glass_tier` extra，没有主题色切换入口；按硬约束不得改业务代码，
> 因此 A/B 对照只能复用截图内自然存在的「彩色渐变底 vs 纯色底」反差（四卡渐变 / 彩色卡 vs 白底行），
> 无法做两套主题色各截一帧的强对照。

## 5. 仍未解决 / 仍需人看的项

1. **emulator-shots 仍未产出真机截图**：round 2（49343990574）结果待观察；若仍失败，需继续按日志定位。
2. 尚未逐张打开核对任何截图（胶囊裁切、四卡压字、FAB 遮箭头、引语排版、玻璃透色、static 降级）。
3. 玻璃真采样的像素级对照数字未出。
4. 本机无 /dev/kvm、无 adb 设备，所有出图只能走 CI；本地仅做了 `bash -n` 与 YAML 解析校验。
