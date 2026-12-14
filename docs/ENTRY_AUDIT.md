# 入口闭环清单（A3 假入口清零）

> 扫描命令：`grep -rn "onClick = {}\|onClick = { }\|noop\|TODO()" app/src/main/java/`
> 结论：主源码内已无空 `onClick = {}` / noop / TODO 静默入口。
> 每条有明确去向的入口都真跳转或真改数据；原型未落地的入口统一走 `AppState.showHint(key)`，
> 由 `HintBar` 渲染可见提示行，文案走 string 资源（`values/strings_hint.xml` ↔ `values-en/strings_hint.xml` 中英成对）。

## 一、真跳转（导航）

| # | 入口 | 现状（改前） | 现在行为 | 证据（代码 / 测试 / 截图） |
|---|------|------------|---------|--------------------------|
| 1 | 任务页 FAB 加号 | 空按压 | `push(Route.Detail(null, true))` 新建草稿 | `TasksOverview.kt:129`；单测 `createTask_addsTaskToListAndPersists` |
| 2 | 底部搜索圆钮 | 空按压 | `push(Route.Search)` 搜索页 | `BottomCluster.kt:168` |
| 3 | 任务行（未删除） | 行 `onClick = {}` | `push(Route.Detail(id, false))` 进详情 | `TaskListScreens.kt:114` |
| 4 | 任务页设置钮 | 已接 | `push(Route.Settings)` | `TasksOverview.kt:66` |
| 5 | 今日 / 即将到期 / 全部 / 已完成 统计卡 | 已接 | `push(Route.TaskList(kind))` | `TasksOverview.kt:86,94,109,117` |
| 6 | 已删除入口行 | 已接 | `push(Route.TaskList(DELETED))` | `TasksOverview.kt:122` |
| 7 | 活动页日历钮 | 已接 | `setTab(Route.Dashboard)` | `ActivityScreen.kt:92` |
| 8 | 活动页加号 | 空按压 | `push(Route.ActivityAdd)` 添加活动页 | `ActivityScreen.kt:98` |
| 9 | 活动「全部」trailing | 空按压 | `push(Route.YearOverview)` 年度概览 | `ActivityParts.kt:230` |
| 10 | 活动关联任务行 | 空按压 | 有任务 `push(Route.Detail)`；任务缺失给提示 | `ActivityScreen.kt:201-202` |
| 11 | 搜索结果行 | 已接 | `push(Route.Detail)` | `SearchScreen.kt:97` |
| 12 | 设置-活动行 | 空按压 | `setTab(Route.Activity)` | `SettingsScreen.kt:126` |
| 13 | 仪表板右上用户 / 格子钮 | 已接 | `push(Route.Settings)` | `Dashboard.kt:79,83` |
| 14 | 详情 / 各子页返回钮 | 已接 | `pop()` | `TaskDetail.kt:97` 等 |

## 二、真改数据

| # | 入口 | 现状（改前） | 现在行为 | 证据（代码 / 测试） |
|---|------|------------|---------|---------------------|
| 15 | 行内完成圆点 | 空按压 | `toggleTaskDone(id)` 真翻转完成态 | `TaskListScreens.kt:113`；单测 `completeTask_flipsDoneAndMovesCount` |
| 16 | 详情保存对勾 | 已接 | 新建 `create` 或 `updateTask` 落库后返回 | `TaskDetail.kt:61-79,127`；单测 `createTask_addsTaskToListAndPersists` |
| 17 | 回收站条目-恢复 | 无操作 | 浮层内 `restoreTask(id)` 回到任务列表 | `TaskListScreens.kt:147`；单测 `restoreTask_bringsBackFromBin` |
| 18 | 回收站条目-彻底删除 | 无操作 | 浮层内 `purgeTask(id)` 永久移除 | `TaskListScreens.kt:155`；单测 `purgeTask_removesFromBinPermanently` |
| 19 | 回收站-清空全部 | 已接 | `clearDeleted()` | `TaskListScreens.kt:131`；单测 `deleteTask_movesToRecycleBin` |
| 20 | 详情-到期日 / 分配 / 时长 芯片 | 已接 | 弹对应选择层，回写 due / slot / minutes | `TaskDetail.kt:162,172,178,192-208` |
| 21 | 胶囊播放 / 暂停 | 已接 | `toggleTimer()` 真切计时运行态 | `BottomCluster.kt:237`；`TimerSheet.kt:199` |
| 22 | 胶囊阶段圆环 | 已接 | `toggleMode()` 切阶段 | `BottomCluster.kt:280` |
| 23 | 胶囊省略号 | 空按压 | `openTimer()` 打开计时面板 | `BottomCluster.kt:232` |
| 24 | 计时面板上一段 / 下一段 | 已接 | `prev()` / `next()` 切阶段 | `TimerSheet.kt:196,204` |
| 25 | 计时面板 +5/+10/+15 分钟 | 已接 | `addMinutes(mins)` 真加时 | `TimerSheet.kt:135` |
| 26 | 设置-通知开关 | 仅开关自身 | 行点击同步 `setReminders(!reminders)` | `SettingsScreen.kt:122,208` |
| 27 | 设置-时段目标 / 短休 / 长休 步进 | 已接 | `setGoal` / `setShortBreakMin` / `setLongBreakMin` | `SettingsScreen.kt:336-350` |
| 28 | 设置-外观色板 | 已接 | `setTheme(i)` 真改主题并持久化 | `SettingsScreen.kt:423`；单测 `switchTheme_persistsAcrossColdStart` |
| 29 | 设置-语言 中 / EN | 已接 | `setLang` 真改语言并持久化 | `SettingsScreen.kt:246`；单测 `switchLanguage_persistsAcrossColdStart` |
| 30 | 引导页主题 / 图标选择 | 已接 | `setTheme` / 图标落库 | `Onboarding.kt:125` |
| 31 | 活动页分享弹层-复制 / 系统分享 | 已接 | 剪贴板写入 / `ACTION_SEND` 真实执行 | `ActivityExtras.kt:147-162` |
| 32 | 添加活动表单保存 | 已接 | `addReadingActivity(label, minutes)` 落库 | `ActivityExtras.kt:94-97` |

## 三、未接入 → 明确提示（不再静默）

提示键 → 文案资源（中英成对）；触发后顶部弹出黑色提示行，约 2.2s 自动消失。
单测 `hint_firesForNotWiredEntryAndClears` 断言提示被触发并可清除；出图 `docs/shots/impl/hintbar.png` 可见提示行。

| # | 入口 | 提示键 | 文案（中 / EN） | 代码位置 |
|---|------|--------|----------------|---------|
| 33 | 设置-账户 | `account` | 账户功能暂未接入 / Account is not available yet | `SettingsScreen.kt:101` |
| 34 | 设置-订阅购买 | `subscription` | 订阅购买暂未接入 / Subscription purchase is not available yet | `SettingsScreen.kt:103`；截图 `hintbar.png` |
| 35 | 设置-iCloud 同步 | `icloud` | iCloud 同步暂未接入 / iCloud sync is not available yet | `SettingsScreen.kt:109` |
| 36 | 设置-学习统计 | `learn` | 学习统计暂未接入 / Insights are not available yet | `SettingsScreen.kt:113` |
| 37 | 设置-声音 | `sound` | 声音设置暂未接入 / Sound settings are not available yet | `SettingsScreen.kt:124` |
| 38 | 设置-实时活动 | `live_activity` | 实时活动暂未接入 / Live Activity is not available yet | `SettingsScreen.kt:130` |
| 39 | 设置-智能提醒 | `smart_reminder` | 智能提醒暂未接入 / Smart reminder is not available yet | `SettingsScreen.kt:132` |
| 40 | 设置-隐私 | `privacy` | 隐私页面暂未接入 / Privacy page is not available yet | `SettingsScreen.kt:138` |
| 41 | 设置-无障碍 | `accessibility` | 无障碍设置暂未接入 / Accessibility settings are not available yet | `SettingsScreen.kt:140` |
| 42 | 设置-关于 | `about` | 关于详情暂未接入 / About details are not available yet | `SettingsScreen.kt:262` |
| 43 | 设置-应用评价 | `rate` | 应用评价暂未接入 / App rating is not available yet | `SettingsScreen.kt:277` |
| 44 | 设置-推广卡按钮 | `promo` | 推广跳转暂未接入 / Promotion link is not available yet | `SettingsScreen.kt:467` |
| 45 | 详情-分享 | `task_share` | 任务分享暂未接入 / Task sharing is not available yet | `TaskDetail.kt:114` |
| 46 | 详情-加号（子任务） | `detail_add` | 新建子任务暂未接入 / Subtasks are not available yet | `TaskDetail.kt:115` |
| 47 | 详情-更多 | `detail_more` | 更多操作暂未接入 / More actions are not available yet | `TaskDetail.kt:116` |
| 48 | 活动页更多钮 | `activity_more` | 更多操作暂未接入 / More actions are not available yet | `ActivityScreen.kt:101` |
| 49 | 搜索-语音钮 | `voice_search` | 语音搜索暂未接入 / Voice search is not available yet | `SearchScreen.kt:143` |
| 50 | 活动区间-过去 10 天 | `range_10d` | 过去 10 天统计暂未接入 / Last 10 days stats are not available yet | `ActivityScreen.kt:158` |
| 51 | 活动区间-本月 | `range_month` | 本月统计暂未接入 / Monthly stats are not available yet | `ActivityScreen.kt:159` |
| 52 | 底部-编辑活动 | `edit_activity` | 编辑活动暂未接入 / Editing activities is not available yet | `ActivityParts.kt:243` |
| 53 | 活动行关联任务缺失 | `task_missing` | 关联任务已不存在 / The linked task no longer exists | `ActivityScreen.kt:202` |

## 四、静态展示（非入口，无需行为）

- 仪表板引语卡 `QuoteCard`：固定文案与署名，原型无交互。
- 设置-版本脚注：静态版本号展示。
- 活动页本周区间：当前唯一落地的统计区间（10 天 / 本月未接入，见 #50 #51）。

## 五、主线闭环证据（单测 `InteractionLoopTest`，8/8 通过）

| 主流程 | 测试方法 | 断言 |
|--------|---------|------|
| 新建任务 | `createTask_addsTaskToListAndPersists` | 列表 +1，冷启动重建后仍在 |
| 完成任务 | `completeTask_flipsDoneAndMovesCount` | `done=true`，已完成计数 +1；取消完成回退 |
| 删除任务 | `deleteTask_movesToRecycleBin` | 移出活动列表，回收站 +1 |
| 恢复任务 | `restoreTask_bringsBackFromBin` | 回到活动列表，回收站清空 |
| 彻底删除 | `purgeTask_removesFromBinPermanently` | 回收站与列表均为 0 |
| 切换语言 | `switchLanguage_persistsAcrossColdStart` | `lang=EN`，冷启动保持 |
| 切换主题 | `switchTheme_persistsAcrossColdStart` | `themeIndex=3`，冷启动保持，色板一致 |
| 提示触发 | `hint_firesForNotWiredEntryAndClears` | `hint` 记录键，清除后为 null |

出图证据：
- `docs/shots/impl/statusbar.png`：任务页首屏（自绘状态栏 + 全屏内容）。
- `docs/shots/impl/hintbar.png`：设置页提示行「订阅购买暂未接入」可见。
- `docs/shots/diff/statusbar.png`：设计稿 vs 实现顶部 0..60dp 带状区域，3 倍放大并排。

> 说明：无连接设备 / 无模拟器，未提供真机帧率与真机截图；电量、WiFi 在 Paparazzi 出图环境读不到系统服务，
> 降级为空轮廓 / 浅色图标，真机上分别由 `BatteryManager`、`ConnectivityManager` 读取真实值，未写死。
