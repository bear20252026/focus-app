# nav-r2 —— 玻璃档位判别实验（static 单档）

- run id：49448381054；artifact id：16839035167 `emulator-shots-static`；sha `f7deefa`；分支 `feat/shots-nav`。
- 结论：static 档仍崩，99 次同型 SIGSEGV（RenderThread / `prepareTreeImpl` 512 帧自递归 / 栈溢出），
  未进入 Dashboard。详见 `../shots_nav_rewrite.md` §9。

## 文件清单

| 文件 | 说明 |
|---|---|
| `static-manifest.tsv` | 本轮逐屏 manifest（序号 / 屏名 / 期望文案 / hit / 前台包 / md5 / 路径 / 备注） |
| `static-crash-buffer.txt` | crash-buffer 裁剪副本：首块 tombstone 45 行 + 顶部统计行；完整 512 帧 backtrace 在 CI artifact 内，未入库 |
| `static-device.txt` | 设备 / 包名 / 档位 env 记录 |
| `static-start.txt` | `am start -W` 输出（`(has extras)`，COLD） |
| `static-FATAL.txt` | not-on-page / mismatch 明细 |
| `static-duplicates.txt` | 重复 md5 记录 |

## 未入库的产物

完整 `crash-buffer.txt`、`errors.txt`（各约 21–22 MB）、全部 PNG / `ui/*.xml` / `gfxinfo.txt` /
`dump-texts-last.txt` / `glass_tab.mp4` 保留在 CI artifact 16839035167 中；本地解压副本在
`.scratch/nav-r2/static/`（不入库）。

## 存疑项

`intent.txt`（从 `dumpsys activity top` 回捞 `glass_tier`）本轮为空：取转储时进程已崩溃，未能从运行进程
独立回读 extra 取值；`start.txt` 仅能确认 `(has extras)`，env 记录 `glass_tier: static`。
