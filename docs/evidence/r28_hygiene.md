# R28 仓库卫生（2026-12-17）

- 删除已合并进 main 的历史远程分支 43 个（r18/r19/r20/r21/r22/r23/r24/r25/integrate/*/feat/*/hotfix/* 等，均先经 `git merge-base --is-ancestor origin/<branch> origin/main` 确认）；保留 `main` 与 `r28/*`。
- `.gitignore` 已包含 `.kotlin/`、`docs/evidence/*.log`、`docs/evidence/**/*.log`（无已跟踪 .log/.kotlin 文件，无需追加）。
- `docs/evidence` 精简：删除 `backdrop-diag/{A,B,B2,B3,C,FIX}` 重复过程截图（387 个文件，约 29MB），保留结论文档 `backdrop-diag/REPORT.md`；删除旧运行日志 `shots-runs/r3-49576229611/errors.txt`（约 1.6MB）。保留各轮 `*_acceptance.md`、`r27_*` 关键证据与设计参考图。
