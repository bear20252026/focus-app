# R28 验收记录（补档）

- 记录日期：2026-12-18（R29 启动时补档，原 R28 收尾遗漏）
- 基线提交：`b4f30b1`（`merge: R28 code optimization (share export, dark tokens, UI split, repo hygiene)`），`origin/main`
- 审计报告：`docs/evidence/r28_audit.md`（分支 `r28/audit` `8f2fb6c`，含 `docs/evidence/audit/{A,B,C,D}_*.md`）

## 1. R28 交付内容

| 子线 | 分支 | 内容 |
|---|---|---|
| 分享导出 | `r28/share-export` | 分享图导出逻辑收敛、命名/LIKE/保留 12 张/API29 门控、四页规格 |
| 深色令牌 | `r28/dark-tokens` | 深色 6 令牌成对定义与各屏消费 |
| UI 拆分 | `r28/refactor-screens` | 核心 UI 文件瘦身拆分（parts） |
| 仓库卫生 | `r28/integrate` (`6200151`) | 清理诊断产物，记录分支清理 |

## 2. CI 结果（sha `b4f30b1`）

| Workflow | Run | 结论 | 说明 |
|---|---|---|---|
| Build APK | [50093448548](https://github.com/bear20252026/focus-app/actions/runs/50093448548) | SUCCESS | 344 个单测全绿（62 个测试 XML 文件），assembleDebug 成功；产物 `app-debug.apk` 39,930,213 字节（versionCode 8 / versionName 1.7） |
| crash-check | [50093448720](https://github.com/bear20252026/focus-app/actions/runs/50093448720) | SUCCESS | API 34 / 30 冷启首帧通过 |
| emulator-shots | [50093448563](https://github.com/bear20252026/focus-app/actions/runs/50093448563) | FAILURE | auto 与 static 双档同挂：step 11 `Capture screens on emulator` 失败，`有效图 9 / 期望 28`（有效率 0.32 < 0.90），FATAL |

## 3. 遗留问题与后续

R28 收尾时 emulator-shots 全量模式已连续 3 次在 main 失败（50079459806 / 50080667832 / 50093448563）。根因与全部 2 P0 / 7 P1 / 62 P2 问题见 `docs/evidence/r28_audit.md`，统一纳入 R29「全面修复 + 整体架构升级」处理。

- P0-01 API 24/25 `java.time` 未脱糖 + `NotificationChannel` 无门禁
- P0-02 添加活动脏态保存链路断裂
- P1-01~P1-07（旧版分享权限、紧凑态计时入口、提醒假生效、搜索截断、shots 持续红、测试缺口、发布就绪）
- emulator-shots 在 R28 基线上没有任何成功全量帧可作为验收依据，R29 修复 CI 止血后重新取证。