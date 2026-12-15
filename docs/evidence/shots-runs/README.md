# CI 出图轮次文本证据

每轮归档 `device.txt`（环境回读）、`FATAL.txt`（断言失败记录）、`manifest.tsv`（逐帧前台包名/文案命中/ md5）。
截图 PNG 本体在各轮 GitHub Actions artifact（`emulator-shots-auto`），未随仓库归档。

| 轮次 | run id | 分支 sha | artifact |
|---|---|---|---|
| R1 | 49565251690 | 1203a72 | emulator-shots-auto（5.67 MB） |
| R2 | 49570892051 | 4fc13da | emulator-shots-auto（3.81 MB） |

对照结论见上层目录 `../shots_coverage.md`。
| R3 | 49576229611 | 30128ed | emulator-shots-auto（5.90 MB，integrate/r16） |
| R4 | 49581708915 | 5ec6204 | emulator-shots-auto/static（main，双档） |
