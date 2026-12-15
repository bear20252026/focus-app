# backdrop 采样链对照诊断（feat/glass-backdrop-diag）

## 1. 开关实现位置（默认关闭，可回滚）
- `app/src/main/java/com/focus/app/ui/common/Glass.kt`
  - `GlassConfig.backdropDisabled: @Volatile Boolean = false`（默认关）。
  - 双通道：Intent extra `glass_backdrop=off`（`applyBackdropFromIntent`，同 `applyTierFromIntent` 通道）；
    系统属性 `focus.glass.backdrop=off`（`applyBackdropFromSystemProperty`，反射读 `android.os.SystemProperties`，
    回退 JVM 属性 / 环境变量；读不到即忽略，未设置不覆盖 Intent 已置位状态）。
  - 修复：系统属性空值不再把 Intent 置位的开关回覆盖为 false。
- `app/src/main/java/com/focus/app/ui/shell/AppShell.kt`
  - 开关为真：不建 `rememberLayerBackdrop()`、`LocalBackdrop` 传 null、不挂 `Modifier.layerBackdrop(...)`；
    尺寸 / 间距 / 动画 / 颜色 / 布局 / 转场 / 缩放原样保留。
  - 结构修法（生产路径不靠开关）：`LocalBackdrop` 只在浮层兄弟子树内 provide；内容子树不再回读同一录制层。
- CI：`.github/workflows/shots.yml` 加 `workflow_dispatch` input `glass_extra`（env `GLASS_EXTRA`）；
  `tools/shots.sh` 在冷启 / 回前台每次 `am start` 追加该 extra；matrix 本轮临时收 `[auto]`。

## 2. A/B/C 对照表（判定：`grep -c prepareTreeImpl crash-buffer.txt` + Read 打开 04 PNG 亲眼看）

| 组 | run | commit | glass_extra | 开关实际生效 | prepareTreeImpl 栈溢出 | 截到真仪表板 |
|---|---|---|---|---|---|---|
| A 基线 | 49468138333 | 605ae7e | `""` | 否（基线） | 有：105 次 SIGSEGV，40016 帧 | 否（04=拨号器） |
| B 摘采样 | 49468141822 | 605ae7e | `--es glass_backdrop off` | **否**（被空属性回覆盖，探针证 backdropDisabled=false） | 有：99 次，42029 帧 | 否（04=引导完成残留） |
| C 摘采样+static | 49468145450 | 605ae7e | `--es glass_backdrop off --es glass_tier static` | **否**（同上） | 有：99 次，40057 帧 | 否（04=引导完成残留） |
| B2 探针 | 49472726319 | 648dba4 | `--es glass_backdrop off` | 探针读 false（extras 存在），定位到回覆盖 bug | 有：106 次，44210 帧 | 否（04=拨号器） |
| B3 开关已生效 | 49476222560 | ab2f8a6 | `--es glass_backdrop off` | **是**：探针 `backdropDisabled=true extras=glass_backdrop=〈off〉` | **无：0 SIGSEGV，0 prepareTreeImpl** | **是**（04=真仪表板，已 Read 确认） |
| FIX 生产路径 | 49478344870 | d87b454 | `""` | 否（生产真采样），探针 `backdropDisabled=false` | **无：0 SIGSEGV，0 prepareTreeImpl** | 04 未在 settle 内进到（引导完成残留）；真仪表板已在 B3 同构版本确认 |

> 说明：B/C 首轮"仍崩"**不能**作为采样链排除结论——探针证明开关当时根本没生效（系统属性空串把 Intent 置位回覆盖为 false）。
> 开关生效后的 B3 零崩溃，配合 FIX 结构修法在生产路径零崩溃，才把采样链钉死。

## 3. 是否钉死采样链：是
- 崩溃签名：`SIGSEGV (SEGV_ACCERR) stack overflow`，RenderThread，backtrace 纯 `libhwui RenderNode::prepareTreeImpl` 交替自递归，无 App .so / Java 异常栈。
- 对照证据：同一录制层实例被根 `LocalBackdrop` 下发给整棵树，内容子树内的 `drawBackdrop` 消费者回读同一录制源 → 录制层 ↔ 消费层互为父子，prepareTreeImpl 沿 A→B→A 递归到 512 帧封顶。
- 切断开关（B3）后 0 崩溃；结构切断（FIX）生产路径 0 崩溃。两条独立路径互证。

## 4. 真修法（一句话因果 + 改动点）
**因果**：被录制的内容子树内不再持有任何回读同一录制层的节点，录制层与消费层不再互为父子，hwui 不再沿 A→B→A 交替递归。
- 改动：`AppShell.kt` 根 provider 只留 `LocalContext`；录制内容分支不拿 `LocalBackdrop`；浮层根内单独 `CompositionLocalProvider(LocalBackdrop provides backdrop)` 包住 `GlassOverlayLayer`。
- `Glass.kt` 未改；`GlassSurface` 的 source==null 兜底白罩分支沿用既有实现。

### 退化清单（内容子树 13 处玻璃退化为半透明白罩，失背景模糊/折射）
| # | 文件:行 | 控件 |
|---|---|---|
| 1 | Dashboard.kt:104 | CircleBtn（设置头像钮） |
| 2 | Dashboard.kt:108 | SquareBtn（编辑网格钮） |
| 3 | TasksOverview.kt:69 | CircleBtn |
| 4 | ActivityScreen.kt:128 | CircleBtn（进设置） |
| 5 | ActivityScreen.kt:133 | GlassSurface（工具胶囊底板） |
| 6 | TaskListScreens.kt:77 | CircleBtn（返回） |
| 7 | TaskListScreens.kt:82 | CircleBtn（回收站） |
| 8 | TaskListScreens.kt:86 | CircleBtn（排序） |
| 9 | AddActivity.kt:152 | CircleBtn（放弃/关闭） |
| 10 | AddActivityParts.kt:224 | GlassSurface（保存确认钮） |
| 11 | SettingsScreen.kt:98 | CircleBtn（返回） |
| 12 | TaskDetail.kt:112 | CircleBtn |
| 13 | ActivityExtras.kt:353 | CircleBtn（年度概览返回） |

### 仍保持真采样（浮层侧，16 处）
底栏 pill、tab 指示器、顶栏胶囊、Sheet 底板、FAB、删除/排序/操作气泡、提示行、计时胶囊底板、顶栏工具钮等——均在 `GlassOverlayLayer` 浮层兄弟子树内，结构修法不影响其采样。

## 5. 出图验收（FIX 构建，逐张 Read 看过）
期望 M：仪表板、任务总览、活动顶/中/底、添加活动七态、设置、年度概览、计时面板。

FIX 轮已 Read 的帧与发现：
- 01 onboarding-color：真。标题「选择你的颜色」，9 个色块（蓝/紫/紫/玫红/珊瑚/橙/黄/绿/黑），底部「下一步」，右上「跳过」。
- 02 onboarding-icon：真。标题「选择你的应用图标」，3 个圆形图标（FOCUS 实底 / FOCUS 描边 / 台灯），副文案「更多选项可在设置中找到」，三圆点指示，下一步。
- 03 onboarding-done：真。「设置完成 / 现在，让我们开始专注吧！」，蓝色对勾大圆，「打开 Focus」胶囊钮。
- 04 dashboard：**无效**。仍是 03 引导完成残留（进入主界面 settle 窗口内未跳转）；真仪表板见 B3 04（标题「仪表板」，Steve Jobs 引言，活动概要卡，星期二，05:00 / 0 计数，底栏 仪表板/任务/活动 + FOCUS/休息/读书）。
- 05 zoom-nav-pill：**无效**。纯白（zoom 裁剪几何未命中，与已知 density 160/420 几何偏差一致）。
- 06 tasks：真。标题「任务」，四色分类卡 今日/即将到期/全部/已完成（各 0），已删除行，FAB +，底部 05:00 胶囊，底栏 仪表板/任务/活动 + 搜索钮。
- 07 tasks-today：真。「今日 / 今天到期或已逾期」，空态「无今日任务」+ 星标，返回 + 排序钮，底栏保留。
- 08/09/10/11/12/13/14/15/16/17/18/19/20/21/22：**无效**。从 07 起导航停在「今日」子页，后续帧全部为该页残留（含整页灰色遮罩）；13 zoom 为纯色灰裁剪失败。
  - 未达页面：活动顶/中/底、添加活动七态、设置、年度概览、计时面板。

**有效图 4 / 期望主界面页 7**（01/02/03 为引导三屏，不计入主界面期望；主界面真图仅 06 任务总览、07 今日子页；仪表板真图来自同构 B3 轮，FIX 轮自身 04 未拍到）。

### 未决 / 无法确认
1. **子页返回后导航卡死（与崩溃无关的独立阻塞）**：进入「今日」后，返回钮点击未回到任务总览，后续落点全部停留在该页；整页存在灰色遮罩，疑似某 PopOverlay/BubbleOverlay 未 dismiss 的 matchParentSize 遮罩拦截了后续触点。本机无 adb / /dev/kvm，未能 dump 层级复核遮罩归属；需下一轮在可调试环境定位是哪个浮层未关闭。
2. 出图几何：AVD 实测 density 160 / locale en-US，`wm density 420` 与 locale 未生效，zoom 裁剪偏（05/13 空白/纯色），本轮按已知问题未处理。
3. 诊断探针（`glass-diag` 写文件 + `GlassDiag` logcat）目前保留在 AppShell.kt，作为开关生效性核对入口；上线前可移除。
4. 真机（用户手机）表现未验证；以上结论仅来自 CI AVD artifact。
