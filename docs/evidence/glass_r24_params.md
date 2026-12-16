# R24 液态玻璃「去灰提白」参数对照（专家 R24 第 2 项）

> 基线：`origin/main` @ `fd648f1`；分支 `r24/b-glass`。
> 范围：只改 `ui/common/Glass.kt`、`GlassDraw.kt`、`core/Tokens.kt`、相关 Glass 测试；未改其它屏 / 壳文件。
> 本机未执行任何 gradle / 编译 / 单测；下列闸门均为纯 Python 静态检查。

## 1. 根因

- **边缘发灰发脏**：`GlassSurface` 同时叠了 `Shadow.Default`（24dp 黑 @10% 外投影）与
  `InnerShadow.Default`（24dp 黑 @15% 暗色内阴影）。暗色内阴影从玻璃面内部压灰，外投影在圆角边缘
  积成一圈雾霾灰边。
- **底字透穿打架**：白罩 `veilAlpha` 只有 0.06~0.14（STATIC 0.40），罩不住身后采样，底层黑字
  透上来与底栏 / 胶囊自身文字糊在一起。

## 2. 改前 / 改后参数对照

### 2.1 白罩 veilAlpha（核心：提白到 0.65~0.78）

| 用途档 / 状态 | 改前 whiteAlpha | 改后 whiteAlpha | 说明 |
| --- | ---: | ---: | --- |
| `SmallButton`（小圆钮） | 0.06 | **0.76** | AGSL/BLUR 档基准 |
| `Bar`（顶栏胶囊 / 底栏 pill） | 0.10 | **0.78** | AGSL/BLUR 档基准 |
| `Capsule`（胶囊 / 气泡 / Sheet 底板） | 0.10 | **0.78** | AGSL/BLUR 档基准 |
| `TabIndicator`（底栏选中片） | 0.14 | **0.78** | 抬最高，压住底层 tab 文字 |
| STATIC 档（<31，无模糊 / 透镜） | 0.40 | **0.78**（`STATIC_VEIL_ALPHA`） | 无模糊透镜，白罩单独担洁净度 |
| 按压态 Pressed | 基准 +0.04，封顶 0.20 | 基准 +0.04（`PRESSED_VEIL_BONUS`），封顶 **0.78** | 钳制在 `[0.65, 0.78]` |

- 区间常量：`VEIL_ALPHA_MIN = 0.65f`、`VEIL_ALPHA_MAX = 0.78f`（`GlassDraw.kt`）。
- 取值收口到纯函数 `glassVeilAlpha(tier, state, role)`，JVM 单测锁定区间与档位 / 按压行为。
- 采样缺失兜底白罩 `FALLBACK_VEIL_ALPHA = 0.18f` **保持不变**（不走 R24 提白口径，见 `glassFallbackBase`）。

### 2.2 阴影（去重阴影 / 暗色内阴影）

| 项 | 改前 | 改后 |
| --- | --- | --- |
| 外投影 `shadow` | `Shadow.Default`：radius 24dp，offset `(0, 4dp)`，黑 @10%，alpha 1 | **极轻中性黑**：radius 10dp，offset `DpOffset(0, 1dp)`，`Tok.glassShadow`（黑），alpha `Tok.glassShadowAlpha = 0.05f`，blendMode 默认 |
| 内阴影 `innerShadow` | `InnerShadow.Default`：radius 24dp，offset `(0, 24dp)`，黑 @15%，alpha 1 | **摘除**：`innerShadow = null`，不再画暗色内阴影 |

- 改前两个默认值取自 `io.github.kyant0:backdrop:2.0.2` 的 `Shadow.Default` / `InnerShadow.Default`。
- 外投影只保留一层低 alpha 柔和接地影，不在圆角边缘堆灰边；深色内阴影是发灰主因，直接移除。

### 2.3 高光描边（细亮白，随形状圆角）

| 项 | 改前 | 改后 |
| --- | --- | --- |
| 常态 `highlight` | `Highlight.Default`：width 0.5dp，blurRadius 0.25dp，alpha 1，style Default（白 @0.5，Plus） | width **1dp**，blurRadius **0.5dp**，alpha `Tok.glassRimAlpha = 0.9f`，`HighlightStyle.Default` |
| 按压 / 选中 | `Highlight.Plain`（style Plain，白 @0.38，Plus） | width **1dp**，blurRadius **0.5dp**，alpha **1f**，`HighlightStyle.Plain` |

- 描边由库的 `HighlightElement` 按 `shape` 轮廓描边，圆角跟随形状；描边色取 `Tok.glassRimWhite`（白）。

### 2.4 模糊 / 透镜（保持，不改性能档位语义）

| 用途档 | blurDp（改前=改后） | lensWidth / lensHeight（改前=改后） | 色散 |
| --- | ---: | ---: | --- |
| `SmallButton` | 6 | 10 / 10 | 否 |
| `Bar` | 8 | 24 / 24 | 否 |
| `Capsule` | 6 | 16 / 16 | 否 |
| `TabIndicator` | 0 | 10 / 14 | 是 |

模糊半径 / 透镜带宽沿用原值；只做白罩与阴影 / 描边的洁净度收敛，未改动三档（AGSL / BLUR / STATIC）
的性能档位语义。

## 3. 改动文件与行号

- `app/src/main/java/com/focus/app/core/Tokens.kt`
  - 106–114：新增玻璃 R24 中性令牌 `glassRimWhite` / `glassShadow` / `glassShadowAlpha=0.05f` / `glassRimAlpha=0.9f`；未改任何既有主色值（主蓝 `#55A5F8` 不动）。
- `app/src/main/java/com/focus/app/ui/common/GlassDraw.kt`
  - 69 / 72 / 75 / 78：新增区间与档位常量 `VEIL_ALPHA_MIN` / `VEIL_ALPHA_MAX` / `STATIC_VEIL_ALPHA` / `PRESSED_VEIL_BONUS`。
  - 88–91：新增纯函数 `glassVeilAlpha(tier, state, role)`。
- `app/src/main/java/com/focus/app/ui/common/Glass.kt`
  - 27 / 39：新增 import `DpOffset` / `HighlightStyle`；移除未再使用的 `InnerShadow` import。
  - 43–67：顶部 KDoc 写入 R24 参数口径。
  - 104：`whiteAlpha` 参数注释更新为 R24 区间。
  - 118 / 121 / 124 / 127：四档 `whiteAlpha` 提白（0.76 / 0.78 / 0.78 / 0.78；首版 0.66/0.70/0.68/0.76，CI 出图 04/13 目检仍有底字透出后抬到区间上界 0.78）。
  - 200：`veilAlpha` 改走 `glassVeilAlpha(...)`。
  - 234–251：细亮白描边高光、极轻外投影、`innerShadow = null` 摘除暗色内阴影。
- 测试：新增 `app/src/test/java/com/focus/app/ui/common/GlassR24ParamsTest.kt`（见 §4）。

## 4. 测试（更新 / 新增）

既有测试未断言旧 veil / whiteAlpha 数值，无需改期望；保留并通过口径：

- `GlassEffectsPlanTest`：档位 → 效果序列（`COLOR_FILTER, BLUR, LENS`）不变。
- `GlassFallbackTest`：采样缺失兜底 `glassFallbackBase` 行为不变（亮度 >0.8、浅色基底 alpha ≤0.26、透明返回 tint）。
- `GlassShapeSafeTest`：形状安全转换（百分比角 → 绝对圆角 999dp）不变。

**新增** `GlassR24ParamsTest`，锁定：

- `everyRole_whiteAlpha_isWithinR24VeilRange`：四档白罩都在 `[0.65, 0.78]`。
- `agslBlur_veilAlpha_followsRole`：AGSL / BLUR 档跟随用途档基准。
- `staticTier_veilAlpha_usesStaticVeil`：STATIC 档取 `0.78`。
- `pressed_veilAlpha_bonusCappedAtMax`：按压 +0.04 且封顶 `0.78`。
- `allTiersStates_veilAlphaStayInRange`：三档 × 四态 × 四档用途白罩全部落区间。
- `tabIndicator_veilAlpha_keepsSelectedLabelFromPunchThrough`：选中片白罩 `0.78`。
- `fallbackVeilAlpha_keptLowForSamplingMissing`：兜底白罩 `0.18` 不被误抬。

## 5. 闸门结果（纯 Python 静态检查）

| 闸门 | 命令 | 结果 |
| --- | --- | --- |
| `spec_lint` | `python3 tools/spec_lint.py` | **exit 0，FAIL 0**（WARN 880，较基线 +3，均为新增裸 dp 字面量的 WARN，不判 FAIL） |
| `path_lint` | `python3 tools/path_lint.py` | **PASS**（checked=57，bad=0） |
| `color_gate` | `python3 tools/color_gate.py` | **PASS**（exit 0；实现截图缺失，全部 N/A，不计 FAIL） |

## 6. 三档 / 降级 / 熔断保持

- 三档解析 `rememberGlassTier()`（AGSL ≥33 / BLUR 31–32 / STATIC 24–30）与 `GlassConfig.forceTier` 强制覆盖未动。
- 采样摘除 `backdropDisabled`、panic 熔断 `panicDisabled` 路径未动：采样不存活时仍走
  `Modifier.background(tint.copy(alpha = veilAlpha))` 兜底分支，不碰 `drawBackdrop`。
- `glassOps(tier)` 效果序列、`glassFallbackBase` 深色基底降级、`toBackdropSafe` 形状收口均未改行为。

## 7. CI 风险点

- **未本地编译**：按约束本机未跑 `./gradlew assembleDebug` / 单测；`Shadow(...)` / `Highlight(...)`
  构造参数已对照 `backdrop 2.0.2` sources 核对（`radius/width/blurRadius: Dp`、`offset: DpOffset`、
  `color: Color`、`alpha: Float`、`style: HighlightStyle`），CI 编译需复核。
- **提白后的观感**：白罩 0.65~0.78 比旧 0.06~0.14 明显更乳白，玻璃通透度下降；若真机出图偏闷，
  优先在区间内下调用途档 `whiteAlpha`（不得低于 0.65），不要回退暗色内阴影。
- **极轻外投影**：黑 @0.05 在浅色底上几乎不可见，主要起接地作用；深色主题 / 深底上需真机复核
  不出现灰边。
- **截图门禁**：`color_gate` 当前实现截图缺失，全部 N/A；落地 impl 出图后需复测主蓝 `#55A5F8` 与
  中性灰未被玻璃改动带偏。
