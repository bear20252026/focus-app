# R25 B 线：引导页第 2/3 枚应用图标重绘为 squircle 圆润方卡（含 launcher 同步）

- 基线：`origin/main` `493e234`（v1.4）；分支 `r25/b-icons`
- 硬约束遵守：本机仅做静态检查 + PIL/python 纯脚本重绘图标；**未执行 gradle / 编译 / 单测**，编译与出图由 CI 完成。
- 范围：只动第 2 / 3 枚图标资源；**第 1 枚 `ic_onb_1` / `ic_launcher_1*` 一个像素未改**（已逐文件 `git diff --quiet HEAD` 核验为一致）。

## 一、问题与口径

| 枚 | 旧版实测问题 | 重绘口径 |
| --- | --- | --- |
| ① `ic_onb_1` / `ic_launcher_1*` | 基准样本：四角外透明、圆润方卡、蓝圆白字标，合格 | **不改动**；其 alpha 蒙版作为 ②③ 的几何基准 |
| ② `ic_onb_2` / `ic_launcher_2*` | alpha 全不透明、直角白方块 + 灰线 `#EDEFF2` 边框，内嵌小蓝 FOCUS，白卡上贴小方块显留空 | 白色圆润方卡（圆角半径与 ① 一致，四角外透明；无灰描边、无内嵌白框、无内边距留空），中央主蓝 `#55A5F8` 系 FOCUS 字标，大而居中、饱满 |
| ③ `ic_onb_3` / `ic_launcher_3*` | alpha 全不透明、直角蓝方块，内部台灯图形偏小 | 主蓝渐变（`#55A5F8` → 向黑混 0.18 的 accentDark）圆润方卡（同半径、四角外透明），中央白色台灯（path 与 `drawable/ic_lamp.xml` 的 `Ico.Lamp` 同口径），放大铺满、居中 |

## 二、交付文件

- 生成脚本（可复跑）：`scripts/gen_r25_icons.py`
  - `python3 scripts/gen_r25_icons.py`　生成资源 + 自检 + 对照图
  - `python3 scripts/gen_r25_icons.py --check`　只跑自检
- 引导页预览位图（尺寸与旧版一致，192×192）：
  - `app/src/main/res/drawable-nodpi/ic_onb_2.png`、`ic_onb_3.png`
- 桌面 launcher（5 密度 × 方形/round）：
  - `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_2.png`、`ic_launcher_2_round.png`、`ic_launcher_3.png`、`ic_launcher_3_round.png`
  - 边长 48 / 72 / 96 / 144 / 192；方形位图蒙版沿用 ① 的 squircle 几何（按密度等比缩放）；round 沿用旧版 ②③ 的圆形掩码（与 squircle 蒙版相交）。
- 对照图：`docs/evidence/r25_icons_before_after.png`（上排重绘前 / 下排重绘后，三枚并排）。

## 三、自检数值（PIL 实测）

引导页三枚（192×192，alpha>10 可见像素）：

| 图标 | 可见像素覆盖 | bbox | bbox 占画布 | 顶行首不透明 x（行 0/1/2/4/8/16/24/32/48） |
| --- | --- | --- | --- | --- |
| ① 基准（未改） | 90.45% | 2,2 – 190,190 | 97.9% × 97.9% | 192 / 192 / 49 / 35 / 26 / 15 / 9 / 5 / 3 |
| ② 重绘 | 90.45% | 2,2 – 190,190 | 97.9% × 97.9% | 192 / 192 / 49 / 35 / 26 / 15 / 9 / 5 / 3 |
| ③ 重绘 | 90.45% | 2,2 – 190,190 | 97.9% × 97.9% | 192 / 192 / 49 / 35 / 26 / 15 / 9 / 5 / 3 |

- 三枚 alpha 圆角几何逐行一致（首不透明 x 偏差 0px，门禁阈值 ±1px）。
- ② 无灰描边像素（`#EDEFF2` 计数 0）；蓝字标 bbox 宽 59.9% 画布，均值色 ≈ `#56A6F8`。
- ③ 渐变 TL ≈ `#53A0F1`、BR ≈ `#488CD2`；白台灯 bbox 55.7% × 68.8% 画布。
- launcher 各密度尺寸全部匹配；方形覆盖 90.4%–93.8%，round 覆盖 77.9%–78.3%（圆形 π/4 几何）。

> 说明：① 基准自身边缘抗锯齿外留有约 2px 透明边，bbox 占比 97.9%；②③ 按同一方卡几何沿用，铺满度与基准偏差 0%（自检按与基准 ≤1% 对齐判定）。

## 四、静态闸门（本地纯 Python）

| 闸门 | 退出码 | 结果 |
| --- | --- | --- |
| `tools/check_launcher_assets.py` | 0 | 全部桌面图标资源断言通过 |
| `tools/spec_lint.py` | 0 | FAIL 0 / WARN 895（WARN 为既有基线，无 FAIL） |
| `tools/path_lint.py` | 0 | checked=57 bad=0 |
| `tools/color_gate.py` | 0 | 全部通过 |
| `tools/icon_gate.py` | 0 | 41/41 PASS（面积比 / 错配率阈值内） |
| `scripts/gen_r25_icons.py --check` | 0 | 自检全部通过 |

> `icon_gate` 本地缺少 CI 产出的 `docs/shots/impl/icons-impl.png`（gitignored，由 `Shots_Icons` 出图）；本次用 main 同版本快照跑通 41/41，CI 会用新出图复跑。

## 五、引导页排版核对（Onboarding.kt，未改代码）

- `IconCard`（`Onboarding.kt:274-296`）：`contentAlignment = Center`，无额外 padding；`AppIcon`（`:300-307`）三枚同为 `76.dp`、`ContentScale.Fit`，无裁剪 / 无内边距留空。
- 三枚同尺寸、同缩放；视觉留空来自旧版位图本身（已在 ②③ 重绘中消除），**Compose 侧无需改代码**。

## 六、CI 风险点

- 位图资源变更不影响 Kotlin 编译；风险集中在 launcher 位图在不同 ROM / 启动器下的裁切观感，需真机 / emulator-shots 复核引导页三枚预览与切换后桌面图标。
- 未改 `app/build.gradle.kts`、`Glass*`、`shots.sh`、shell/screens 其他文件；未新增颜色字面量到 Kotlin/XML（PNG 不被颜色门禁扫描）。
