# R29 仓库与工程卫生

记录日期：2026-12-18

## 1. worktree 清理（D-10）

- R28 审计时 `git worktree list` 共 35 行（33 个已合并/过期残留 worktree）。
- R29 启动时对 `wt-r20-*`、`wt-r21-*`、`wt-r22`、`wt-r23-*`、`wt-r24-*`、`wt-r25-*`、`wt-r26`/`wt-hotfix`、`wt-r28-*` 等全部已合并分支的残留 worktree 执行 `git worktree remove` + `git worktree prune`。
- 清理后仅保留当前 R29 活动的 worktree（`wt-r29-*`）与主工作树。
- 另发现 1 个历史子代理目录内的私有 worktree（`agents/s_000ODkLHryf/wt-icons`，分支 `fix/r17-icons`，早已并入 main），不属于主仓 worktree 管理路径，保留不动。

## 2. 分支处理（D-10）

- `r25/c-glass`（`f9f1c01`，领先 main 1 commit）：内容为 R25 时期玻璃白罩 0.78→0.90–0.94 / blur 加强的调参。该实现已被 R28 的玻璃方案（实色面板 + 6 深色令牌 + 透明层重构）取代，不再合并。
- 处理（2026-12-18 已执行）：确认 `f9f1c01` 已在本文件记录可追溯后，执行 `git push origin --delete r25/c-glass` 删除远端分支，并 `git branch -D r25/c-glass` 删除本地分支；`git ls-remote --origin` 已无 `r25/c-glass`。commit `f9f1c01` 仍保留在本地 reflog 直至常规 GC，哈希留存备查。
- 其余历史分支（`r28/*` 已并入 main；`wip/resume-1214`、`crash-check` 等）本轮不动，留待后续统一盘点。

## 3. 字体体积评估（D-10）

- 现状：`app/src/main/res/font/` 4 个字重（regular/medium/bold/black）`noto_sans_sc_*.ttf`，共 41MB，均入库并打入 APK。
- 不可做「仅保留 UI 文案字形」的子集化：应用内任务标题、活动工作内容、引言等内容为用户输入/动态中文，必须保留完整 CJK 覆盖，否则会出现缺字方块。
- 可选方向：改用可变字体（单文件覆盖多字重）可显著降体积，但 Compose 在 API 24/25 上通过 `FontVariation` 选择字重需额外兼容处理（minSdk=24 未开启可变字体字重 API 时只能使用默认实例），且需重新验证所有排版/行高/宽度断言。
- 结论：本轮不做字体替换/子集（风险高于收益），作为后续性能/包体优化候选记录在案。

## 4. `.git` 体积

- `.git` 约 69MB（含历史轮次大 blob）。本轮不做 `git filter-repo` 重写历史（会改变全部 commit sha，影响 CI 追溯与已发布产物校验），仅记录。

## 5. 发布就绪与性能记录（P1-07 / D-11）

- release 签名改为条件读取 CI Secrets（`RELEASE_KEYSTORE_FILE` / `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD`），缺失时不挂 release signingConfig，不影响 debug 构建与单测；私钥不入库。
- release 开启 R8 代码混淆（`shrinkResources` 暂关），保守 ProGuard 规则见 `app/proguard-rules.pro`；发布流水线 `.github/workflows/release.yml`（workflow_dispatch）。
- 仓库当前未配置生产 release Secrets（`gh secret list` 为空）；R8 编译与签名链路已用 runner 临时测试 keystore 在 CI 验证，生产签名包未实测。
- 冷启耗时采样、Baseline Profile 评估与 debug/release 包体记录见 `docs/evidence/r29_perf.md`。