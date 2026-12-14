# 导航返回栈根因修复证据（nav_root_cause）

> 范围：Android 原生 App（Kotlin + Jetpack Compose）。本次只改导航栈相关三处源码 + 新增导航矩阵单测。
> 构建环境：`JAVA_HOME=/home/user/.toolchain/jdk-17.0.21.1+2`，`ANDROID_HOME=/home/user/.toolchain/sdk`，`--offline`。
> 验证结果：`:app:testDebugUnitTest --offline --rerun-tasks` → **75 个单测全部通过（failures=0, errors=0）**，其中导航栈专项 **6/6**；`:app:assembleDebug --offline` → **BUILD SUCCESSFUL**，`app-debug.apk` 已打包。完整日志见同目录 `nav_test.log`。

## 一、缺陷逐条对照

### Bug 1 — pop 回退目标没用真栈，只靠单层 `_prev`（深链跳层）

- **原位置**：`app/src/main/java/com/focus/app/core/State.kt` 原 219–223 行（导航段原 208–223）。
- **原代码（改前）**：

```kotlin
fun pop() {
    val t = backTarget(_prev.value, _route.value)
    if (backStack.isNotEmpty()) backStack.removeAt(backStack.size - 1)
    _route.value = t; _prev.value = backPrev(t)
}
```

- **缺陷**：回退目标 `t` 由单层状态 `_prev.value` 经 `backTarget` 推断，`backStack` 只在末尾被 `removeAt` 删一项，**取目标时完全没读栈**。深度 3 时第一次 pop 后 `_prev.value = backPrev(t)`，而 `backPrev` 对非 `TaskList` 一律返回 `null`；第二次 pop 时 `backTarget(null, …)` 兜底成 `Route.Tasks`，中间层（Detail / TaskList 等）被直接跳过，出现“返回一下跳两层 / 退不回上一页”。
- **改后行为**：回退目标只能从真栈末位 `removeLastOrNull()` 取；栈空时才走 `fallbackRoute` 兜底，tab 页栈空不动（交系统退出）。`_prev` 只保留为转场动画读取的“上一屏”提示，不再充当回退依据。
- **改后代码（State.kt 230–243）**：

```kotlin
fun pop() {
    val target = backStack.removeLastOrNull()
    if (target != null) {
        _prev.value = _route.value
        _route.value = target
    } else {
        val fallback = fallbackRoute(_route.value)
        if (fallback != null) {
            _prev.value = _route.value
            _route.value = fallback
        } else {
            _prev.value = null
        }
    }
}
```

- **锁定单测**：
  - `depth2_tasksToListToDetail_twoPopsBackToTab_thirdReleases`（深度 2：Detail→TaskList→Tasks，逐层回退，第 3 次放行）
  - `depth3_tasksChain_threePopsBackToTab_fourthReleases`（深度 3：Search→Detail→TaskList→Tasks，逐层回退，第 4 次放行）
  - `depth3_activityChain_threePopsBackToTab`（活动侧深度 3：Search→YearOverview→ActivityAdd→Activity）

### Bug 2 — `backTarget` / `backPrev` 用单层 prev 猜目标，兜底恒回 Tasks（State.kt 旧推断辅助函数）

- **原位置**：`app/src/main/java/com/focus/app/core/Nav.kt` 原 49–55 行。
- **原代码（改前）**：

```kotlin
fun backTarget(prev: Route?, current: Route): Route {
    val target = prev ?: Route.Tasks
    return if (target is Route.TaskList) Route.Tasks else target
}

fun backPrev(target: Route): Route? = if (target is Route.TaskList) Route.Tasks else null
```

- **缺陷**：`prev` 为空时兜底恒落 `Route.Tasks`；`backPrev` 除 `TaskList` 外一律置 `null`，栈深信息在一次 pop 后即丢失，与 Bug 1 叠加导致跳层。这两个函数被 `State.kt.pop()` 当唯一回退依据。
- **改后行为**：删除 `backTarget` / `backPrev`；回退目标由 `backStack` 决定。栈空防御只保留一个归属 tab 收束函数 `fallbackRoute`（Nav.kt 49–51），且只在栈空防御分支调用。
- **改后代码（Nav.kt 45–51）**：

```kotlin
/**
 * 栈空兜底：当前为非 tab 根页且栈空时，收束到其归属 tab。
 * 任务子页归任务总览；tab 页本身与无归属根页返回 null，交系统返回。
 */
fun fallbackRoute(route: Route): Route? = when (route) {
    is Route.TaskList -> Route.Tasks
    else -> null
}
```

- **锁定单测**：同 Bug 1 的三条深度矩阵；`setTab_clearsStack_backReleases` 验证栈空后不再被旧兜底误带回 Tasks。

### Bug 3 — BackHandler 逐路由枚举且依赖 `prevRoute != null`，漏子页、清 prev 后误退出

- **原位置**：`app/src/main/java/com/focus/app/ui/shell/AppShell.kt` 原 132–134 行（BackHandler 原 122–133 区间）。
- **原代码（改前）**：

```kotlin
val intercept = st.timerOpen || st.actSheet != ActSheet.NONE ||
    route is Route.TaskList || route is Route.Settings || route is Route.Onboarding ||
    st.prevRoute != null
BackHandler(enabled = intercept) {
    when {
        st.timerOpen -> st.closeTimer()
        st.actSheet != ActSheet.NONE -> st.closeActSheet()
        else -> st.pop()
    }
}
```

- **缺陷**：
  1. 逐路由枚举，**漏了 `Route.Detail` / `Route.Search` / `Route.YearOverview` / `Route.ActivityAdd` / `Route.ActivityShare`**，这些页面返回键不被拦截；
  2. 拦截条件含 `st.prevRoute != null`，一旦 `prev` 被旧逻辑清成 `null`，深度 ≥2 时第二次按返回 `intercept=false`，直接放行系统退出应用（用户感知“直接退出 / 退不出去”）。
- **改后行为**：拦截判定收口到 `AppState.canGoBack()` 一处：`栈非空 || 计时面板打开 || 活动弹层打开`。Detail / Search / YearOverview / ActivityAdd / ActivityShare 不再靠枚举覆盖，只要被 push 进栈就由栈态统一拦截。
- **改后代码（AppShell.kt 131–139）**：

```kotlin
// 拦截只看真栈与浮层：栈非空或计时面板 / 活动弹层打开时由应用收掉；
// 不再逐路由枚举，Detail / Search / YearOverview / ActivityAdd / ActivityShare 由栈态统一覆盖。
BackHandler(enabled = st.canGoBack()) {
    when {
        st.timerOpen -> st.closeTimer()
        st.actSheet != ActSheet.NONE -> st.closeActSheet()
        else -> st.pop()
    }
}
```

- **判定实现（State.kt 224）**：

```kotlin
fun canGoBack(): Boolean = backStack.isNotEmpty() || timerOpen || actSheet != ActSheet.NONE
```

- **锁定单测**：
  - 各深度测试在回到 tab 后断言 `canGoBack()==false`（放行系统）；
  - `overlayOpen_countsAsCanGoBack` 锁定计时面板 / 活动弹层计入拦截、关闭后放行。

### Bug 4 — setTab 清栈语义需保证无脏栈残留、切 tab 后返回放行

- **原位置**：`State.kt` 原 217 行 `fun setTab(r: Route) { backStack.clear(); _prev.value = null; _route.value = r }`。
- **缺陷**：tab 间切换清栈本身合理，但旧实现没有可被测试锁定的“清栈后返回放行”保证；子页 push 后切 tab、再切回该 tab 时可能残留脏栈。
- **改后行为**：保留 `setTab` 清空 `backStack` 与 `_prev` 的语义；补测试断言：子页内切 tab 后栈为空、`canGoBack()==false`，再防御性 pop 路由不漂移。
- **改后代码（State.kt 218）**：

```kotlin
fun setTab(r: Route) { backStack.clear(); _prev.value = null; _route.value = r }
```

- **锁定单测**：`setTab_clearsStack_backReleases`。

## 二、左缘跟手返回手势审计

- **审计范围**：`ui/common/Interactions.kt` 与 `ui/shell/AppShell.kt`。
- **结论**：`Interactions.kt` 内**没有**自定义左缘 / 水平边缘返回手势（`BottomSheetHost` 为竖直拖动，`BubbleOverlay` 为点按遮罩）。唯一的自定义边缘手势在 `AppShell.kt` 内容层（原 283–311 行）。
- **原问题**：旧手势门控写 `st.prevRoute != null`（依赖单层 prev），松手达标后直接 `st.pop()`，在手势层自行改路由，绕过了返回链。
- **改后行为**：
  - 门控改为 `st.canGoBack()`（栈态判定）；
  - 松手达标后经 `LocalOnBackPressedDispatcherOwner` 的 `OnBackPressedDispatcher` 派发 `onBackPressed()`，由 `BackHandler` 按 `canGoBack()` 决定收栈或放行；仅当 dispatcher 缺失（纯预览 / 测试）时才回退直接 `pop()`。手势层不再自行改路由，也不吞掉系统边缘返回手势。
- **改后代码（AppShell.kt 189、284、305）**：

```kotlin
val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
...
if (st.canGoBack()) {
    ...
    onDragStopped = { velocityPx ->
        ...
        if (far || fast) {
            backDispatcher?.onBackPressed() ?: st.pop()
        } else {
            scope.launch { dragX.animateTo(0f, pushSpec) }
        }
    },
}
```

## 三、导航矩阵（单测锁定的行为约定）

| 用例 | 链路 | 按返回次数 | 预期 |
| --- | --- | --- | --- |
| `depth1_…` | Dashboard → TaskList(TODAY) | 1 次回 Dashboard；第 2 次 `canGoBack=false` | 深度 1 回 tab，第 2 次放行系统 |
| `depth2_…` | Tasks → TaskList(TODAY) → Detail | 1 次回 TaskList，2 次回 Tasks；第 3 次放行 | 深度 2 逐层回 tab，第 3 次放行 |
| `depth3_tasksChain_…` | Tasks → TaskList(TODAY) → Detail → Search | 1 次回 Detail，2 次回 TaskList，3 次回 Tasks；第 4 次放行 | 深度 3 逐层回 tab，第 4 次放行 |
| `depth3_activityChain_…` | Activity → ActivityAdd → YearOverview → Search | 1 次回 YearOverview，2 次回 ActivityAdd，3 次回 Activity | 活动侧深度 3 逐层回 tab |
| `setTab_…` | Tasks 内 push 两层后 `setTab(Activity)` | — | 栈清空、`canGoBack=false`，无脏栈残留 |
| `overlayOpen_…` | tab 页打开计时面板 / 活动弹层 | — | 打开期间 `canGoBack=true`，关闭后 `false` |

矩阵判定口径：**深度 N 连按 N 次回到对应 tab，第 N+1 次放行系统**；pop 目标只来自 `backStack`，`_prev` 不作为回退依据。

## 四、改动文件清单（绝对路径）

- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/core/State.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/core/Nav.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/main/java/com/focus/app/ui/shell/AppShell.kt`
- `/home/user/Doubao/chats/38460199372331266/FocusApp/app/src/test/java/com/focus/app/core/NavigationStackTest.kt`（新增）
- `/home/user/Doubao/chats/38460199372331266/FocusApp/docs/evidence/nav_test.log`（测试日志，新增）
- `/home/user/Doubao/chats/38460199372331266/FocusApp/docs/evidence/nav_root_cause.md`（本文件，新增）

未改动：`ui/common/Glass.kt`、`core/LauncherIcon.kt`、`MainActivity.kt`、`ui/screens/` 下任何文件、`tools/`、`res/`。未执行任何 git 写操作。
