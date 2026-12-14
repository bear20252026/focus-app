# 模拟器出图流水线 — 当前状态（截至迭代 5，commit fb2525b）

## 产物（已推送分支 `emulator-shots`）
- `tools/shots.sh`：bounds 定位 + 到达断言 + BACK 关层 + md5 去重门槛。
- `.github/workflows/shots.yml`：API 34 emulator，`gradle :app:assembleDebug`（无 wrapper、不依赖 Paparazzi），上传 `shots/` artifact。
- 待核验 run：https://github.com/bear20252026/focus-app/actions/runs/49266506721 （推送时尚在 in_progress，artifact 尚未拉回）。

## 迭代 5 相对旧版的修法
1. 每步先 `uiautomator dump`，按 `text` / `content-desc` 找节点真实 bounds，点中心；不再硬编码设计稿坐标。
2. `shot()` 带期望文案断言，命中写 manifest 第 4 列；不命中记 MISS，不用别屏充数。
3. 关弹层一律 `keyevent 4`（BACK），每关一层 dump 核验。
4. 不可达屏只写 manifest 行（MISSING），不截当前屏占位。
5. 收尾跑 md5 去重，输出 `duplicates.txt`，报「PNG 总数 / 唯一 md5 数」。

## 上一轮已核验证据（run 49263458629，旧包，仅供定位问题）
本地 md5 去重结果：

| 画面 | 涉及文件 | 结论 |
|---|---|---|
| 活动页 `d6320ace` | 09-activity / 11-share-ring / 12-share-progress / 13-share-month / 20-add-discard / 22-settings | 分享 2/3/4 页、放弃、设置均未到达 |
| 添加默认 `a0f30170` | 14-add-default / 16-add-wheel-end / 17-add-kind-menu / 18-add-long / 19-add-short | 结束滚轮/类型菜单/长休/短休未变态 |
| 唯一画面 | 01 onb-color、02 dashboard、03 tasks、04 today、05 due、06 all、07 done、08 deleted、10 share-quote、15 wheel-start、21 timer、23 year | 23 张中 15 个不同 md5 |

## 对照生产源码的可达性结论（HEAD = ab81913）
- **可达**：引导三步、仪表板、任务总览及五子页、活动页、分享 sheet 引语页、添加活动默认/开始滚轮/结束滚轮、计时器面板、设置页、年度概览（入口：近期活动卡「全部」尾钮，text=全部）。
- **不可达（生产 UI 无入口，非坐标问题）**：
  - `add-kind-menu` / `add-long` / `add-short`：`AddActivity.kt` 类型行未挂 `clickable`，`KIND_MENU` 只能由 `initialOverlay` 测试参数预置；长/短休依赖该菜单。按硬边界未自行加深链/后门。
  - `add-discard`：需脏态；类型切换无入口，本轮尝试时间线拖拽打脏态，以断言结果为准。
- **分享 2/3/4 页**：基线已有 `HorizontalPager(pageCount=4)`；旧轮 swipe 后 sheet 被关，迭代 5 改为翻页前后 md5 比对校验，待新 run 复验。

## 未完成（下一轮）
- 拉回 run 49266506721 artifact，核对 manifest 断言、md5 去重、逐屏拼版证据图。
- 若 pager 翻页仍被关，需在脚本里改为页内中部起滑并校验圆点/文案变化。
