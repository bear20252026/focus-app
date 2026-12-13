# PROTOTYPE_MAP.md · Focus 原型精确数值地图

> **遇到冲突以 focus-app.html 原文为准。**
>
> 本文件只提取 DEV_SPEC §8.1 范围内的视觉与交互事实，供并行实现代理查证；不含 Kotlin 代码，不设计 Compose 组件树。

## 0. 换算口径与阅读约定

| 项 | 口径 | 出处 |
|---|---|---|
| 视口 | 390 × 844（`.phone`） | L19 |
| 长度换算 | CSS `px` 按 **1px = 1dp** 直取（390dp 屏宽基准） | DEV_SPEC §8.3；L19 |
| 字号换算 | 字体 `px` → `sp` 同值直取 | DEV_SPEC §8.3 |
| 行号标注 | 每条数值后 `L行号`，对应 `focus-app.html` 物理行号 | — |
| 表述禁令 | 禁止「约 / 左右 / 大概 / 类似 / 适当间距」；下文数值全部照抄原型 | — |
| 双语 | 中文文案为最终版，只补英文译文；资源键与术语见 §4 | DEV_SPEC §9 |

**本轮提取范围（§8.1）**：仪表板 vDashboard、任务总览 vTasks、任务列表 vTaskList（TASK_KINDS 五种）、活动 vActivity、设置 vSettings、引导 vOnboarding、底部外壳（nav / navpill / navitem / navsearch / capsule 展开态与 compactbar 收起态）、全屏计时面板 TimerSheet。

**主题变量在原型中的写法**：`:root` 里写的是兜底值，运行时由 `applyTheme()` 按选中色重算覆盖；两者都在 §1.1 标出。

---

## 1. 全局令牌

### 1.1 CSS 变量表

| 变量 | `:root` 兜底值 | 运行时推导（applyTheme） | 行号 |
|---|---|---|---|
| `--bg` | `#F6F7F9` | 不推导，固定 | L11 |
| `--card` | `#ffffff` | 不推导，固定 | L11 |
| `--ink` | `#111214` | 不推导，固定 | L11 |
| `--accent` | `var(--accent)`（占位） | `c`（选中色原值） | L12 / L433 |
| `--accent-d`（深色） | `var(--accent-d)`（占位） | `mix(c, #000000, 0.18)` | L12 / L434 |
| `--accent-mid`（中色） | `#BFD9FB`（兜底蓝，仅未初始化时可见） | `mix(c, #ffffff, 0.72)` | L12 / L435 |
| `--accent-ring`（环浅底） | `var(--accent-ring)`（占位） | `mix(c, #ffffff, 0.80)` | L13 / L436 |
| `--accent-l`（最浅） | `var(--accent-l)`（占位） | `mix(c, #ffffff, 0.90)` | L13 / L437 |
| `--on-accent` | `#ffffff`（兜底） | `lum(c) > 0.62 ? #141414 : #ffffff` | L13 / L439 |
| `--accent-shadow` | `rgba(76,141,246,.35)`（**根节点写死的蓝色兜底**） | `rgba(r,g,b,0.35)`，按选中色 RGB 推导 | L14 / L438 |

**主题推导公式**（L419–L440）：
- `hex2rgb(h)`：去 `#`，3 位展开为 6 位，返回 `[r,g,b]`，L419–L423。
- `mixHex(a,b,t)`：逐通道 `round(v + (B[i]-v)*t)`，L424–L427。
- 亮度 `lum = (0.299*r + 0.587*g + 0.114*b)/255`，L431。
- 12 色顺序固定：`#5AA9F0 #8A12E8 #C21FDC #E0245E #EC6A5E #F08A2C #F0C13C #6FBF5A #0A0A0A #7FB8EF #7C6BF5 #EF5A9C`，L416。

> **写死、不随主题变的颜色（实现时不要联动主题）**：活动圆环轨道 `#FBE7CE` L680、圆环弧线 `#F5A83C` L681、圆环内底 `#FDF8F1` L95、圆环内数字 `#F5A83C` L95；仪表板空圆 `#F0F1F4` L61；胶囊专注态图标描边 `#FBDDB0` L85；任务总览四卡配色 `#F0CB70 / #CC6BE9 / #EBAB72 / #ADADAD` L556–L559；设置图标固定底色见 §3.5。

### 1.2 字体栈与字重

| 项 | 值 | 行号 |
|---|---|---|
| 字体栈 | `'Noto Sans SC', -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Helvetica Neue', Arial, sans-serif` | L18 |
| 加载字重 | `400;500;700;900`（CSS 内实际用到 500 / 600 / 700 / 800） | L8 |
| 正文颜色 | `#111214` | L18 |
| 引用字体 | `Georgia, 'Times New Roman', 'Songti SC', serif`，斜体 | L56 |
| 数字字体特性 | `font-variant-numeric: tabular-nums`（胶囊时间 L87、计时面板时间 L229、picker 行 L311） | L87 / L229 / L311 |

### 1.3 屏幕容器 `.screen`

| 属性 | 值 | 行号 |
|---|---|---|
| 定位 | `position:absolute; inset:0`；`overflow-y:auto; overflow-x:hidden`；滚动条隐藏 | L30 / L31 |
| 内边距 | `58px 18px 196px`（上 58 / 水平 18 / 下 196） | L30 |
| 背景 | `var(--bg)` | L30 |
| 无导航变体 | `.screen.nonav`：`padding-bottom:40px` | L32 |
| 带吸顶头变体 | `.screen:has(>.hdr)`：`padding-top:0` | L167 |
| 保留顶栏变体 | `.screen.keep-top`：滚动时不折叠 topbar（活动页使用） | L173 / L655 |

### 1.4 公共类精确数值表

> 表格列：盒模型 / 排版 / 颜色·背景·边框·阴影 / 行号。`flex` 布局类只写对齐与间距。

| 类 | 盒模型 · 尺寸 · 圆角 · 内边距 · 间距 | 字号 · 字重 · 字距 · 行高 | 颜色 / 背景 / 边框 / 阴影 | 行号 |
|---|---|---|---|---|
| `h1` | `margin:8px 0 18px` | 40px / 800 / ls `-1.4px` / line-height 1.08 | 继承 ink | L33 |
| `h2` | `margin:0` | 22px / 700 / ls `-.3px` | 继承 ink | L34 |
| `.sub` | — | 14px / 行高 1.5 | `#8A8F98` | L35 |
| `.topbar` | flex，align-items center，space-between；`margin-bottom:6px`；`height:46px`；transition `height .2s ease, opacity .16s ease, transform .2s ease, margin .2s ease` | — | — | L38 / L172 |
| `.cbtn`（圆形按钮） | 46×46，radius 50%，flex 居中，cursor pointer | — | bg `#fff`；border `1px solid #EDEFF2`；color `#111`；shadow `0 1px 2px rgba(16,24,40,.04)`；`:active` `scale(.96)` | L39 / L40 |
| `.sqbtn`（方形按钮） | 46×46，radius 16，flex 居中 | — | bg `#fff`；border `1px solid #EDEFF2`；color `#111`；shadow `0 1px 2px rgba(16,24,40,.04)` | L41 |
| `.toolbar` | flex，gap 2px，radius 999，padding 4px，shadow | — | bg `#fff`；border `1px solid #EDEFF2`；按钮 44×38、radius 999、transparent、`:active` bg `#F1F3F6` | L42 / L43 / L44 |
| `.card` | radius 26，padding 18，`margin-bottom:14px` | — | bg `#fff`；shadow `0 1px 2px rgba(16,24,40,.03)` | L47 |
| `.card-head` | flex，align-center，gap 8，`padding-bottom:14px` | — | border-bottom `1px solid #F0F2F4` | L48 |
| `.card-title` | — | 19px / 700 / ls `-.2px` | 继承 ink | L49 |
| `.rowlink` | flex，space-between，gap 10，`padding:14px 4px`，`cursor:pointer`；`:last-child` 去下边框 | — | border-bottom `1px solid #F3F4F6` | L50 / L51 |
| `.quote` | radius 26，`padding:30px 22px 24px`，`margin:2px 0 16px`，relative，overflow hidden | — | bg `#fff` | L54 |
| `.quote .mark` | — | Georgia serif，74px，line-height `.6`，ls `-4px` | `#9aa0a6` | L55 |
| `.quote p` | `margin:14px 0 0` | Georgia / Times / Songti serif，italic，17.5px，line-height 1.6，ls `.1px` | `#54585e` | L56 |
| `.quote .by` | `margin-top:12px`，右对齐 | Georgia serif，14px | `#8A8F98` | L57 |
| `.dayttl` | `margin:18px 0 4px` | 30px / 800 / ls `-.8px` | 继承 ink | L60 |
| `.zero`（空态圆） | 150×150，radius 50%，flex 居中，`margin:8px auto 22px` | 34px / 700 | bg `#F0F1F4`；color `#8A8F98` | L61 |
| `.stats` | flex，text-center，gap 6；子项 `flex:1` | — | — | L62 / L63 |
| `.stats .lab` | flex 居中，gap 5 | 12px / 700 / ls `.4px` | `#B4B9C0` | L64 |
| `.stats .val` | `margin-top:6px` | 20px / 700；`small` 13px / 500 | val 继承 ink；small `#111` | L65 / L66 |
| `.tl`（时间线） | relative，`margin-top:10px`，`padding-left:56px` | — | — | L69 |
| `.tl-hour` | absolute left 0 right 0，height 56，flex | 内层 span 13px | border-top `1px solid #F1F2F4`；span `#B4B9C0`，`top:-9px` | L70 / L71 |
| `.tl-pill` | absolute left 56 right 8，height 24，radius 8，flex 居中，`padding:0 10px` | 12px / 500 | bg `var(--accent-mid)`；color `var(--accent-d)` | L72 |
| `.pillbtn`（主胶囊按钮） | width 100%，height 62，radius 999，border 0，cursor pointer | 18px / 600 / `font-family:inherit` | bg `var(--accent)`；color `var(--on-accent)`；shadow `0 10px 22px var(--accent-shadow)` | L125 |
| `.pillbtn.ghost` | 同上 | — | bg `var(--accent-l)`；color `var(--accent)`；shadow none | L126 |
| `.pillbtn:disabled` | 同上 | — | bg `#E6E8EC`；color `#A9AEB6`；shadow none | L127 |
| `.chip` | flex，align-center，gap 5，height 42，`padding:0 13px`，radius 999，border 1px，cursor pointer，nowrap | 15px / 500；第二条规则覆盖字号 14.5px | bg `#fff`；border `#EDEFF2`；color `var(--accent)` | L279 / L280 |
| `.chip.active` | — | — | bg `var(--accent-l)`；border-color `var(--accent-ring)` | L281 |
| `.seg2`（分段控件） | bg `#F0F1F4`，radius 999，padding 3，flex，`margin:4px 0 10px`；按钮 `flex:1`，height 38，radius 999，border 0，transparent | 按钮 15px | 按钮 color `#111`；`.on` bg `#fff`，shadow `0 1px 3px rgba(16,24,40,.1)`，700 | L305 / L306 / L307 |
| `.fab`（悬浮按钮） | absolute，right 22，bottom 190，62×62，radius 50%，border 0，flex 居中，z-index 52，cursor pointer；`:active` `scale(.95)` | — | bg `var(--accent)`；color `var(--on-accent)`；shadow `0 10px 24px var(--accent-shadow)` | L112 / L113 |
| `.taskrow`（任务行） | flex，align-center，gap 14，`padding:17px 16px`，radius 24，`margin-bottom:12px`，cursor pointer；transition `background .16s ease, color .16s ease, transform .12s ease` | — | bg `#fff`；`:active` bg `var(--accent)`、color `var(--on-accent)`、`scale(.985)`；子文字 `:active` 转 `--on-accent`；chev `rgba(255,255,255,.8)`；ringdot 描边 `rgba(255,255,255,.9)` | L108 / L260 / L261 / L262 / L263 / L264 |
| `.ringdot` | 24×24，radius 50%，flex-none；`border:2px solid var(--accent)` | — | 未完成：透明底；`.done`：bg `var(--accent)`，border-color `var(--accent)`，color `#fff`，flex 居中 | L109 / L110 |
| `.taskttl` | — | 16px / 600 | 继承 ink；灰色覆盖条件见 §3.3 | L111 / L585 |
| `.chev`（右尖角） | flex | 图标 svg 18×18 | `#C4C8CE` | L341 / L388 |
| `.pops`（排序/确认浮层） | absolute，right 14，top 92，width 250，z-index 40 | — | — | L204 |
| `.popclose`（浮层遮罩点击层） | absolute，inset 0，z-index 60 | — | — | L205 |
| `.popcard` | radius 24，padding 9，animation `menuIn .16s cubic-bezier(.2,.9,.3,1)` | — | bg `#fff`；shadow `0 18px 46px rgba(12,18,30,.18)` | L206 |
| `.popitem` | flex，align-center，gap 8，width 100%，height 52，radius 16，border 0，`padding:0 12px`，text-align left，cursor pointer；`:active` bg `#F4F6F9` | 17px | color `#111`；`.ck` width 24，flex 居中，color `#111` | L207 / L208 / L209 |
| `.cfm`（确认卡） | `padding:18px 16px 16px`；按钮 width 100%，height 54，radius 999，border 0，cursor pointer；`:active` bg `#E1E3E6` | 正文 17px / 行高 1.52；按钮 18px / 600 | 正文 ink；按钮 bg `#E9EAEC`，color `#FF3B30` | L210 / L211 / L212 / L213 |
| `.tempty`（列表空态） | flex，column，align-center，gap 15，`margin-top:150px` | `.lbl` 22px / 700；`.ico` svg 62×62 | `.ico` `#9A9FA6`，opacity `.95`；`.lbl` 继承 ink | L200 / L201 / L202 / L203 |
| `.empty`（通用空态） | flex，column，align-center，gap 10，`padding:150px 0` | — | color `#111`；`.ico` opacity `.85` | L106 / L107 |
| `.tgrid`（任务总览网格） | grid，2 列，gap 8，`margin-top:18px` | — | — | L190 |
| `.statcard`（总览统计卡） | height 98，border 0，radius 26，`padding:13px 15px`，flex column，justify-between，align-start，text-align left，cursor pointer；transition `transform .12s ease, filter .12s ease`；`:active` `scale(.972)`、`brightness(.96)` | `.sc-num` 25px / 700 / 行高 1.05 / ls `-.6px`；`.sc-lab` 17px / 500 / opacity `.95` | color `#fff`；`.sc-ico` opacity `.92`；背景色按卡写死（§3.2） | L191 / L192 / L193 / L194 / L195 / L196 |
| `.delrow`（已删除入口行） | flex，align-center，gap 12，radius 24，`padding:19px 16px`，`margin-top:18px`，cursor pointer | `.t` 17px / 600，flex 1 | bg `#fff` | L197 / L198 |
| `.tpage-sub` | `margin-top:7px` | 14px | `#9AA0A8` | L199 |
| `.hr` | height 1px，`margin:26px 8px` | — | bg `#E2E5E9` | L340 |
| `.hidden` | `display:none !important` | — | — | L342 |

### 1.5 吸顶头 `.hdr` 与滚动收起

| 属性 | 展开态 | `.screen.scrolled` 收起态 | 行号 |
|---|---|---|---|
| 定位 | sticky，top 0，z-index 25，`margin:0 -18px` | 同左 | L168 |
| 内边距 | `58px 18px 6px` | `padding-top:56px; padding-bottom:2px` | L168 / L170 |
| 背景 / 模糊 | `rgba(246,247,249,.94)`，`backdrop-filter:blur(16px)` | 同左；新增 shadow `0 1px 0 rgba(16,24,40,.05)` | L168 / L170 |
| `.hdr h1` | 跟随全局 h1 | 20px，ls `-.3px`，`margin:0 0 6px` | L169 / L171 |
| `.topbar` | height 46，`margin-bottom:6px` | `height:0; margin:0; opacity:0; transform:translateY(-12px); overflow:hidden`（`.keep-top` 除外） | L172 / L173 |
| transition | `padding .2s ease, box-shadow .2s ease`；h1 `font-size .2s ease, margin .2s ease, letter-spacing .2s ease` | — | L168 / L169 |

---

## 2. 底部外壳（nav / navpill / navitem / navsearch / capsule）

### 2.1 结构树（render 组装，L1097–L1126）

```
#nav（L359，L75）
├─ .navpill（L1103）
│   ├─ button.navitem[data-route="dashboard"] 图标 + <span>仪表板</span>（L1104）
│   ├─ button.navitem[data-route="tasks"]     图标 + <span>任务</span>（L1105）
│   └─ button.navitem[data-route="activity"] 图标 + <span>活动</span>（L1106）
└─ button.navsearch[data-act="open-search"]  搜索图标（L1108）

#capsule（L360，L82，初始 .hidden）
├─ button.cap-icon#capIcon[data-act="toggle-mode"]
│   └─ span.cap-ico-in（专注=lamp 图标 / 休息=coffee 图标）（L1119）
├─ .cap-mid
│   ├─ .cap-time#capTime（L1121）
│   └─ .cap-sub（仅 focus 态渲染：任务标题，缺省「专注」）（L1122）
├─ button.cap-dots[data-act="noop"]（L1124）
└─ button.cap-play[data-act="toggle-timer"]（running=pause 图标，否则 play 图标）（L1125）
```

### 2.2 展开态数值

| 部件 | 位置 / 尺寸 | 内边距 / 间距 | 圆角 | 字号 / 字重 | 颜色 / 背景 / 边框 / 阴影 | 行号 |
|---|---|---|---|---|---|---|
| `#nav` | absolute，left 0，right 0，bottom 14，z-index 50，flex，align-center，gap 8 | `padding:0 14px` | — | — | — | L75 |
| `.navpill` | `flex:1`，height 64，flex，align-center，space-around | — | 999 | — | bg `#fff`；border `1px solid rgba(16,24,40,.03)`；shadow `0 8px 26px rgba(16,24,40,.1)` | L76 |
| `.navitem` | width 96，flex column，align-center，justify-center，gap 2，border 0，cursor pointer | `padding:8px 14px` | 999 | 11px | color `#6B7280`；`.on` bg `#EEF0F3`、color `#111`、600 | L77 / L78 |
| `.navsearch` | `margin-left:auto`，64×64，radius 50%，flex 居中，cursor pointer | — | 50% | — | bg `#fff`；border `1px solid rgba(16,24,40,.03)`；shadow `0 8px 26px rgba(16,24,40,.1)` | L79 |
| `#capsule` | absolute，left 14，right 14，bottom 88，height 72，z-index 51，flex，align-center | `padding:6px 14px 6px 6px` | 999 | — | bg `#fff`；border `1px solid rgba(16,24,40,.03)`；shadow `0 8px 26px rgba(16,24,40,.1)` | L82 |
| `.cap-icon` | 58×58，radius 50%，flex-none，border 0，cursor pointer，flex 居中 | — | 50% | — | bg `var(--accent-ring)`；color `#111`；`.focus` 描边 `#FBDDB0`；实际内联背景为 conic-gradient（见 §5.4） | L83 / L85 / L1119 |
| `.cap-ico-in` | 48×48，radius 50%，flex 居中 | — | 50% | — | bg `#fff` | L84 |
| `.cap-mid` | `flex:1`，overflow hidden | `padding-left:12px` | — | — | — | L86 |
| `.cap-time` | — | — | — | 24px / 700 / ls `-.5px` / tabular-nums | 继承 ink | L87 |
| `.cap-sub` | `white-space:nowrap`，ellipsis，`margin-top:-2px` | — | — | 11px | `#8A8F98` | L88 |
| `.cap-dots` | 34×40，border 0，flex 居中，cursor pointer | — | — | — | transparent；color `#111` | L89 |
| `.cap-play` | 44×44，border 0，flex 居中，cursor pointer | — | — | — | transparent；color `#111` | L90 |

### 2.3 `compactbar` 收起态数值（`.phone.compactbar`，L176–L187）

触发条件：导航可见 **且** `scrollTop > 56`（L1160）。

| 部件 | 收起态值（相对展开态的变化） | 行号 |
|---|---|---|
| `#capsule` | bottom 14，left 86，right 92，height 64；`padding:4px 10px 4px 4px` | L176 |
| `.cap-icon` | 52×52（展开 58×58） | L177 |
| `.cap-ico-in` | 44×44（展开 48×48） | L178 |
| `.cap-time` | 20px，`text-align:center`（展开 24px 左对齐） | L179 |
| `.cap-mid` | `padding-left:2px`（展开 12px） | L180 |
| `.cap-dots` | `display:none` | L181 |
| `.cap-sub` | `display:none` | L182 |
| `.cap-play` | width 40（height 仍为 44，未覆盖） | L183 / L90 |
| `.navpill` | `flex:0 0 64px; padding:0`（展开 `flex:1`） | L184 |
| `.navitem` | width 0，padding 0，opacity 0，overflow hidden | L185 |
| `.navitem.on` | width 52，opacity 1，bg `transparent`，color `var(--accent)`（**不是白底圆**） | L186 |
| `.navitem span` | `display:none` | L187 |
| `.navsearch` | **无收起态覆盖**，保持 64×64（L79） | L79 / L176–L187 |

### 2.4 全部 transition（property + duration + curve）

| 部件 | property | duration | curve | 行号 |
|---|---|---|---|---|
| `.navpill` | `flex-basis` | `.4s` | `cubic-bezier(.16,1,.3,1)` | L76 |
| `.navpill` | `padding`, `background` | `.3s` | `ease` | L76 |
| `.navitem` | `width` | `.34s` | `cubic-bezier(.3,.9,.3,1)` | L77 |
| `.navitem` | `opacity` | `.2s` | `ease` | L77 |
| `.navitem` | `padding`, `background`, `color` | `.3s` | `ease` | L77 |
| `#capsule` | `bottom`, `left`, `right`, `height` | `.42s` | `cubic-bezier(.16,1,.3,1)` | L82 |
| `#capsule` | `padding` | `.3s` | `ease` | L82 |
| `.cap-icon` | `width`, `height` | `.4s` | `cubic-bezier(.16,1,.3,1)` | L83 |
| `.cap-ico-in` | `width`, `height` | `.4s` | `cubic-bezier(.16,1,.3,1)` | L84 |
| `.cap-time` | `font-size` | `.3s` | `ease` | L87 |

> 收起/展开为同一组属性的双向插值；反向滚动由同一 `upd()` 函数移除 `compactbar` class，动画可逆（L1157–L1163）。

### 2.5 外壳可见性规则（render L1098–L1112）

| 路由 | `#nav` | `#capsule` |
|---|---|---|
| `onboarding` / `search` / `settings` / `detail` | `innerHTML=''`，`display:none`（L1098） | 加 `.hidden`（L1112） |
| 其余路由 | `display:flex`（L1100） | 移除 `.hidden`（L1114） |

- 当前 tab 判定：`tasks` 与 `t-*` 均归到 `tasks`，其余按路由名（L1101）。
- 搜索圆钮 `data-act="open-search"`：本轮只保留按压反馈，**不绑定跳转**（DEV_SPEC §8.2）。

---

## 3. 屏幕元素树（按视觉从上到下）

> 每个元素标注尺寸 / 间距 / 圆角 / 字号 / 字重 / 字距 / 字色 / 背景 / 边框 / 阴影 / 图标 / 文案。公共类数值见 §1，本节只写页面内联值与差异。

### 3.1 vDashboard（L483–L523）

```
.screen
├─ .hdr
│   ├─ .topbar
│   │   ├─ button.cbtn[data-act="settings"]            图标 user 22×22（L368）
│   │   └─ button.sqbtn[data-act="settings"]           图标 grid 22×22（L369）
│   └─ h1「仪表板」                                     L501
├─ .quote
│   ├─ .mark「“」                                       L504
│   ├─ p 英文名言（见 §4.2 dash_quote_text）            L505
│   └─ .by「– Steve Jobs」                              L506
├─ .card（活动概要）
│   ├─ .card-head：bars 图标 18×18（L370，accent 色）+ .card-title「活动概要」  L509
│   ├─ .dayttl「星期日」                                L510（LocaleHelper，见 §4.4）
│   ├─ .zero：sessions 计数，150×150 圆                L511
│   └─ .stats 三列（gap 6）
│       ├─ 列1：lab「FOCUS」+ lamp 图标 26×26（L371，#B4B9C0）；val=minutes + small「 分钟」  L513
│       ├─ 列2：lab「休息」+ coffee 图标 24×24（L372）；val=0 + small「 分钟」        L514
│       └─ 列3：lab「休息」+ book 图标 32×32（L397）；val=0 + small「 分钟」        L515
└─ .card（时间线）
    ├─ .card-head：calendar 图标 22×22（L373，accent 色）+ .card-title「2026年12月13日」 L519
    └─ .tl（height 13×56=728px，内联）                   L520
        ├─ .tl-hour ×13（08:00–20:00，每格 56px）       L492–L494
        └─ .tl-pill 记录条（见 §5.4 位置/高度公式）      L489
```

**可点区域与结果**：两个顶栏按钮均 `data-act="settings"` → `navigate('settings','sheet')`（L1260）。其余元素纯展示。

**状态**：`.zero` 恒展示会话数；第三列图标为 book 但文案为「休息」（原型如此，见 §9 DOUBTS D14）。

### 3.2 vTasks（L540–L568）

```
.screen
├─ .topbar（内联 justify-content:flex-end）
│   └─ button.cbtn[data-act="settings"]                图标 user 22×22  L552
├─ h1（内联 margin-top:10px）「任务」                   L554
├─ .tgrid（2×2，gap 8，margin-top 18）
│   ├─ button.statcard[data-act="go-tasks" data-kind="today"]
│   │     背景 #F0CB70；sc-ico star 18×18（L407）；sc-num=todayCnt；sc-lab「今日」      L556
│   ├─ button.statcard[data-kind="due"]
│   │     背景 #CC6BE9；sc-ico caldots 26×26（L378）；sc-num=dueCnt；sc-lab「即将到期」  L557
│   ├─ button.statcard[data-kind="all"]
│   │     背景 #EBAB72；sc-ico tray 26×26（L377）；sc-num=allCnt；sc-lab「全部」        L558
│   └─ button.statcard[data-kind="done"]
│         背景 #ADADAD；sc-ico checkcircle 26×26（L379）；sc-num=doneCnt；sc-lab「已完成」 L559
├─ .delrow[data-act="go-tasks" data-kind="del"]
│   ├─ trashfill 图标 24×24（fill #EE7B7B，L381）
│   ├─ .t「已删除」
│   └─ .chev（chev 18×18）
└─ button.fab[data-act="new-task"]                     plus 图标 26×26（L375）  L567
```

**计数规则**（L541–L544）：
- `todayCnt`：`due === today && !done`
- `dueCnt`：`due && due > today && !done`
- `allCnt`：`S.tasks.length`
- `doneCnt`：`done` 为真

**可点区域与结果**：四张统计卡 + 已删除行 → `go-tasks`，`navigate('t-'+kind,'push')`，并清空 `sortOpen / delConfirm`（L1319–L1323）；fab → `new-task`（本轮 §8.2 不落地详情页，仅保留按压反馈，L1273–L1277）。

**按压态**：statcard `scale(.972)` + `brightness(.96)`（L192）；fab `scale(.95)`（L113）。

### 3.3 vTaskList（L570–L616，五种 kind 共用骨架）

```
.screen
├─ .popclose（menuOpen 或 delConfirm 时渲染，覆盖整屏，z-index 60）   L600
├─ .pops（排序浮层 / 删除确认浮层，right 14 top 92 width 250）        L591 / L594
├─ .topbar
│   ├─ button.cbtn[data-act="back"]                    chevL 20×20（L389）  L603
│   └─ 右侧按钮（三选一）：
│       ├─ kind=del：button.cbtn[data-act="del-ask"]  trash 22×22（L380）
│       ├─ cfg.sort 非空：button.cbtn[data-act="sort-toggle"]  sort 22×22（L394）
│       └─ 否则：<span></span> 占位
├─ h1（内联 margin-top:12px）= cfg.title               L607
├─ .tpage-sub（cfg.sub 非空时渲染）                     L608
├─ 列表容器（内联 margin-top: cfg.sub?16:18）           L609
│   ├─ kind=del 且有数据：.sub 分组头「今天」（17px #8A8F98，margin 0 0 12px 4px）  L610
│   └─ 任务行 .taskrow（见下）
├─ .tempty（无数据且有 empty 配置时）：.ico + .lbl      L613
└─ button.fab（cfg.fab 为真时渲染）plus 26×26          L615
```

**任务行 `.taskrow` 结构**（L582–L587）：
- 非删除行：`data-act="open-task" data-id=<id>`；前置 `.ringdot`（done 时内嵌 check 图标，24×24 被缩为 14×14，L584）；标题 `.taskttl`；后置 `.chev`。
- 删除行（kind=del）：无 ringdot、无 `data-act`；标题同样灰色规则。
- 标题灰色条件：`deleted || !title || title==='新任务'` → 文字色 `#8A8F98`；缺省文案 `新任务`（L585）。

**五种 kind 配置**（TASK_KINDS，L526–L532；完整表见 §6.3）：

| kind | 标题 | 副标题 | 排序选项 | fab | 空态 | 特殊 |
|---|---|---|---|---|---|---|
| `all` | 全部任务 | （空） | 手动 / 最早任务优先 / 最近任务优先 / 名称 | 是 | inbox「无任务」（L578） | — |
| `today` | 今日 | 今天到期或已逾期 | 最早任务优先 / 最近任务优先 / 名称 | 是 | star「无今日任务」（L579） | — |
| `due` | 即将到期 | 未来到期 | 最早任务优先 / 最近任务优先 / 名称 | 是 | caldots「无即将到期的任务」（L580） | — |
| `done` | 已完成 | （空） | （空） | 否 | inbox「无任务」（L530） | — |
| `del` | 已删除 | （空） | （空） | 否 | 无空态配置 | `trash:true`，右侧为删除按钮 |

**排序浮层 `.popcard`**（L591–L593）：每个 `.popitem` 高 52，左侧 `.ck` 宽 24；当前项内嵌 check 图标（24×24 缩为 18×18，L592）；文案为排序选项名。

**删除确认 `.popcard.cfm`**（L594–L597）：正文 17px / 行高 1.52；按钮高 54，bg `#E9EAEC`，文字 `#FF3B30`，18px / 600。

**可点区域与结果**：
- 返回 `back` → `goBack()`（L1262）。
- 排序按钮 `sort-toggle`：切换 `S.sortOpen`，关闭确认框（L1324）。
- 排序项 `sort-pick`：写入 `S.sortBy[kind]`，关闭浮层（L1325–L1327）。
- 遮罩 `pop-close`：关闭两个浮层（L1328）。
- 已删除页 `del-ask`：打开确认框（L1329）；确认按钮 `del-all`：清空 `S.deleted`，关闭（L1330）。
- 非删除行 `open-task`：本轮不绑定详情页跳转（§8.2）。

### 3.4 vActivity（L635–L729，`.screen.keep-top`）

```
.screen.keep-top
├─ .hdr（内联 padding-bottom:8px）
│   ├─ .topbar（内联 align-center / space-between / margin-bottom:2px）
│   │   ├─ button.cbtn[data-act="settings"]  user 22×22
│   │   └─ .toolbar（44×38 按钮 ×4）
│   │       ├─ button[data-act="tab" data-route="dashboard"]  calendar 22×22
│   │       ├─ button[data-act="noop"]                        share 22×22（L374）
│   │       ├─ button[data-act="new-task"]                   plus 26×26
│   │       └─ button[data-act="noop"]                       dots 22×22（L376）
│   ├─ h1（内联 margin:8px 0 8px）「今天」                     L666
│   └─ 星期日期条（flex，gap 6，space-between，padding:2px 0 2px）  L667–L673
│       └─ 7 个单元格（flex:1，text-center，padding:10px 0，radius 18）
│           ├─ 非今日：星期色 #C4C8CE；日期圆 color #C4C8CE
│           └─ i=0（今日）：单元格 bg #fff，shadow 0 1px 4px rgba(16,24,40,.07)
│               星期色 #8A8F98；日期圆 38×38，line-height 38，radius 50%，13px/600，
│               bg var(--accent)，color #fff；文案「<i+13>日」
├─ .card（内联 margin-top:14px，每日目标）
│   ├─ .card-head：star 18×18 + 「每日目标」
│   └─ .ringwrap > .ring 190×190
│       ├─ svg 190×190（rotate -90）：轨道圆 r88 描边 14 #FBE7CE；弧线圆 r88 描边 14 #F5A83C round
│       └─ .inner 172×172：bg #FDF8F1，44px/700/#F5A83C，数字=sessions
├─ .card（概要）
│   ├─ .card-head：pie 18×18（L395）+「概要」+ 右侧 .chev
│   ├─ .pairstat（gap 10，margin-top 16）
│   │   ├─ k「Focus 时段」/ v=sessions + 绿色「⌃」#3FBF6A（L690）
│   │   └─ k「专注时间」/ v=minutes + 「 分钟」+ 绿色「⌃」（L691）
│   └─ .pairstat（内联 margin-top:20px）
│       ├─ k「短暂休息」/ v=0（L694）
│       └─ k「长时间休息」/ v=0（L695）
├─ .card（近期活动）
│   ├─ .card-head：bars 18×18 +「近期活动」+ 右侧「全部」+ chev（15px #B4B9C0，gap 2）
│   ├─ .seg2（内联 margin:14px 0 6px）：.on「本周」/「过去 10 天」/「本月」
│   ├─ 文本区（padding:8px 4px 0）
│   │   ├─ .sub 13px「本周」
│   │   ├─ 22px/700，margin:4px 0 2px：「<n> 个 Focus 时段 / <m> 分钟」
│   │   └─ .sub 12px「12月13日至 19日」
│   └─ 图表行（flex，align-end，gap 2px）
│       ├─ .chart（flex:1，height 120，padding:10px 4px 0）：7 个 .barcol
│       │   └─ .bar（width 24，radius 6 6 2 2，min-height 3，bg var(--accent)）+ .barlab 11px #8A8F98
│       └─ 纵轴列（width 14，height 120，flex column justify-between，padding:8px 0 28，11px #C4C8CE）：3 / 2 / 1 / 0
├─ .card（任务活动）
│   ├─ .card-head：pie 18×18 +「任务活动」+ 右侧 .chev
│   └─ .rowlink（border 0）
│       ├─ flex:1：17px/600「读一章书」+ .sub（block，margin-top 4）「<n> 个 Focus 时段 / <m> 分钟」
│       ├─ 26×26 圆 bg var(--accent)
│       └─ .chev
├─ .card（时间线）
│   ├─ .card-head：calendar 22×22 +「时间线」+ 右侧「全部」+ chev
│   └─ 记录列表（每条 flex，align-start，gap 12，padding:14px 0）
│       ├─ 10×10 圆 bg var(--accent)，margin-top 8
│       └─ flex:1
│           ├─ 行1：accent 色 600 17px「⤴ Focus 时段」；右侧 #8A8F98 14px「HH:MM – HH:MM」
│           └─ 行2：block，24px/700，margin-top 4：时长（mm 分钟 ss 秒，缺省「0 秒」）
├─ .hr
├─ button.pillbtn[data-act="noop"]（内联 margin-bottom:14px）「分享」
└─ button.pillbtn.ghost[data-act="noop"]「编辑活动」
```

**可点区域与结果**：user 按钮 → settings（L1260）；calendar 按钮 → `tab` 回 dashboard（L1250–L1256）；share / dots → `noop` 不响应；plus → `new-task`（本轮不落地）；分享 / 编辑活动按钮 → `noop`。

**状态**：seg2 仅「本周」带 `.on`；纵轴 0–3 对应目标 `goal=3`（L637）；柱状图为 0 的柱子 `opacity:.2`（L642）。

### 3.5 vSettings（L732–L777，`.screen.nonav`，内联 padding-top:70px）

```
.screen.nonav（padding-top:70px）
├─ button.cbtn[data-act="close-settings"]（内联 margin-bottom:12px）  x 20×20（L391）
├─ .setttl「设置」                                       L736
├─ .sub（内联 margin:0 0 10px 4px，600）「我们的新 App」  L737
├─ .promo
│   ├─ .x（absolute right 14 top 14，#fff opacity .9）xcircle 20×20（L410）
│   ├─ .plogo 78×78（bg rgba(255,255,255,.9)，margin-bottom 12）sun 图标（18→34，改色 #EFA82C）
│   ├─ .pt「探索 Moment」
│   ├─ .pd「减少屏幕时间，提升专注力，<br>享受健康的数字生活。」
│   └─ .pbtn「在 App Store 中查看」
├─ .setgroup（账户 / 订阅）
│   └─ .setrow ×2（见下表）
├─ .sub（600）「同步」
├─ .setgroup：iCloud 行（chev 前额外加 18×18 check，accent 色，margin-right 4）
├─ .setgroup：学习行（带 sub）
├─ .sub（600）「通用」
├─ .setgroup：时段 / 通知和闹钟 / 声音 / 活动 / 外观 / 实时活动 / 智能提醒
├─ .setgroup：隐私 / 无障碍
├─ .setgroup：关于行（图标位为渐变文字 FOCUS）
└─ .setgroup：评价行（无 chev）
```

**`.setrow` 结构**（L733）：flex，align-center，gap 14，`padding:14px 16px`，border-bottom `1px solid #F3F4F6`（末行去掉）；`.seticon` 34×34 圆、color `#fff`、flex-none；`.setlabel` 17px block；`.setsub` 12px `#8A8F98` block，margin-top 3；右侧 `.chev`。

**设置行全表**（图标 / 图标底色 / 文案 / 副文案 / 行号）：

| # | 图标 | 图标底色 | label | sub | 行号 |
|---|---|---|---|---|---|
| 1 | user 22×22 | `var(--accent)` | 账户 | — | L746 |
| 2 | star 18×18 | `#B44BE0` | 订阅 | — | L747 |
| 3 | cloud 18×18（L408） | `var(--accent)` | iCloud | —（chev 前加 accent 色 check） | L751 |
| 4 | bulb 18×18（L409） | `#F08A2C` | 学习 | 了解 Focus 如何为你发挥最佳效果。 | L754 |
| 5 | hourglass 18×18（L398） | `var(--accent)` | 时段 | — | L758 |
| 6 | bell 18×18（L399） | `#E8474C` | 通知和闹钟 | — | L759 |
| 7 | speaker 18×18（L400） | `#E8474C` | 声音 | — | L760 |
| 8 | bars 18×18 | `var(--accent)` | 活动 | — | L761 |
| 9 | sun 18×18（L401） | `var(--accent)` | 外观 | — | L762 |
| 10 | realtime 18×18（L402） | `var(--accent)` | 实时活动 | — | L763 |
| 11 | alarm 18×18（L403） | `#B44BE0` | 智能提醒 | — | L764 |
| 12 | lock 18×18（L404） | `var(--accent)` | 隐私 | — | L767 |
| 13 | access 18×18（L405） | `var(--accent)` | 无障碍 | — | L768 |
| 14 | 文字「FOCUS」 | `linear-gradient(160deg, var(--accent), var(--accent-d))`；9px / 800 / ls `.3px` | 关于 | — | L771 |
| 15 | heart 18×18（L406） | `#E8474C` | 喜欢 Focus 吗？留下评价 | —（无 chev） | L774 |

**分组标题**：`.setgroup .gtitle` 14px `#8A8F98`，`padding:6px 6px 10px`（L324）；页面内分组标题用 `.sub` 600 渲染（L737 / L749 / L756）。

**promo 卡片数值**：bg `linear-gradient(150deg,#F7C14B,#EFA82C)`，radius 26，padding 18，margin-bottom 22；`.pt` 24px / 800 / ls `-.4px`；`.pd` 14px / 行高 1.5 / margin-top 6 / opacity `.95`；`.pbtn` margin-top 16，height 48，radius 999，bg `rgba(255,255,255,.55)`，border `1px solid rgba(255,255,255,.6)`，700，color `#7A4E00`（L325–L329）。

**可点区域与结果**：关闭按钮 → `goBack()`（L1261）；其余行原型内无 `data-act`（纯展示）。

### 3.6 vOnboarding（L780–L823，三步进）

**共享装饰** `.onb-deco`：absolute top 0 left 0，width 100%，height 230（L117）；svg viewBox `0 0 390 240`，三层：白底矩形、accent 色波浪 path（`M0 0 H390 V132 C288 176 102 176 0 132 Z`）、accent-mid 波浪 path（`V58 C288 98 102 98 0 58 Z`）（L781–L785）。
**.onb-body**：absolute inset 0，`padding:176px 26px 40px`，flex column（L118）。

**步进 0 — 选色**（L786–L797）：
```
.onb
├─ .onb-deco
└─ .onb-body
    ├─ h1「选择你的颜色」（34px，margin:0 0 40px）
    ├─ .colorgrid（grid 3 列，gap 26px 30px，padding:0 8px）
    │   └─ .swatch ×12（aspect 1/1，radius 22；背景=COLORS[i]）
    │       └─ .sel：shadow 0 0 0 3px #fff, 0 0 0 6px var(--accent-d)
    ├─ .grow（flex:1）
    └─ button.pillbtn[data-act="onb-next"]「下一步」
```
- 点选色块 `data-act="color" data-i`：写 `S.theme`，持久化 `localStorage('focus-theme')`，重渲染（L1264–L1268）。
- `.swatch` 按压 `scale(.94)`（L122）；transition `transform .15s`（L121）。

**步进 1 — 选应用图标**（L798–L812）：
```
.onb-body
├─ h1「选择你的应用图标」
├─ .iconopts（flex，gap 22，justify-center，margin-top 6）
│   ├─ .iconopt[data-i="0"].sel?：.appicon「FOCUS」（accent→accent-d 渐变，88×88 圆，800/15px/ls .5）
│   ├─ .iconopt[data-i="1"]：.appicon.white「FOCUS」（bg #fff，color accent，border 1px #EDEFF2）
│   └─ .iconopt[data-i="2"]：.appicon 内嵌 lamp 图标 26×26
├─ .grow
├─ .sub.center（margin-bottom:18px）「更多选项可在设置中找到。」
└─ button.pillbtn[data-act="onb-next"]「下一步」（S.appIcon===null 时 disabled）
```
- `.iconopt` width 112，padding 10，radius 26，bg #fff，border `1px solid #EDEFF2`；`.sel` shadow `0 0 0 2.5px var(--accent-d)`（L129–L130）。
- 点选 `data-act="appicon" data-i`：写 `S.appIcon`，重渲染（L1269）。

**步进 2 — 完成**（L813–L822）：
```
.onb-body（内联 justify-content:center，padding-bottom:60px）
├─ .grow
├─ .doneico 132×132 圆（bg accent，color on-accent，margin:0 auto 26）内嵌 check 62×62
├─ .center 38px/800/ls -1px「设置完成」
├─ .center.sub（margin-top:10px，17px）「现在，让我们开始专注吧！」
├─ .grow
└─ button.pillbtn[data-act="finish-onb"]（内联 margin-top:20px）「打开 Focus」
```
- `onb-next`：`S.onb = min(2, onb+1)`（L1270）；`finish-onb`：route=dashboard，`onb=0`（L1271）。

### 3.7 全屏计时面板 TimerSheet（§8.1，Shell；L1003–L1041，样式 L216–L245）

> 本轮随 BottomCluster 一并交付；此处只列原型事实。

**结构树**：
```
#tsheet（absolute inset 0，z-index 86，pointer-events:none；.on 时 auto）
├─ .tscrim[data-act="close-timer"]
└─ .tsheet（absolute left 0 right 0 top 58 bottom 0）
    ├─ .tsgrab（40×5，radius 3，bg #DDE1E7，margin:9px auto 0）
    ├─ .tshead（flex space-between，padding:6px 22px 0）
    │   ├─ .tstitle「计时器」
    │   └─ button.tsext[data-act="ext-toggle"]  extend 22×22（L384）
    ├─ .tsmenu（extOpen 时；absolute right 16 top 62，width 196）
    │   ├─ 按钮 ×4「延长 5/10/15/20 分钟」
    │   ├─ .sep（height 1，bg #EFF1F4，margin:4px 8px）
    │   └─ button.cus：clock 18×18 +「自定义」
    ├─ .tsring 316×316（margin:132px auto 0）
    │   ├─ svg 316×316（rotate -90）：轨道 r154 描边 9 accent-ring；弧线 r154 描边 9 accent round
    │   └─ .tscenter（absolute inset 0，column center，gap 8，pointer-events:none）
    │       ├─ .tstime#tsTime（58px/800/ls -2.4px，accent，tabular-nums，line-height 1）
    │       └─ .tssub#tsSub（17px/#8A8F98/500）
    ├─ .tsdots（flex，gap 9，justify-center，margin-top 34）：.tsdot ×4（7×7 圆，#DCE0E6；.on=accent）
    └─ .tsctrl（margin-top:auto，flex center，gap 54，padding:0 0 44）
        ├─ button.tsbtn.ghost[data-act="ts-prev"]  prev 24×24（phase===0 时 disabled）
        ├─ button.tsbtn.solid[data-act="ts-toggle"]  play 22×22 / pause 20×22
        └─ button.tsbtn.soft[data-act="ts-next"]  next 24×24（L383）
```

**按钮样式**：`.tsbtn` 64×64 圆，transition `transform .14s ease, background .2s ease`，color `#fff`；`:active` `scale(.93)`。`.solid` bg accent / color on-accent / shadow `0 10px 24px var(--accent-shadow)`；`.soft` 同色，shadow `0 8px 20px var(--accent-shadow)`，opacity `.9`；`.ghost` bg `#ECEEF2`，color `#9AA0A8`，无阴影；`:disabled` opacity `.7`（L235–L240）。

**子标题规则**：running 时显示当前阶段名；否则 `下一时段：<下一阶段名>`（L1029）。

**拖拽关闭**：仅 `.tsgrab` 与 `.tshead` 可作为拖拽起点（L1047）；下拉位移 `dy=max(0, clientY-sy)`；抬手 `dy>90` 关闭，否则回弹（L1053–L1063）。

---

## 4. 双语文案资源表（DEV_SPEC §9）

> 中文为原型最终版，**不得改中文措辞**；英文仅补译文。同名同义只给一个键，跨屏复用见「复用」列。日期 / 星期 / 月份 / 时长数值不进本表，见 §4.4。

### 4.1 统一术语表（全文必须一致）

| 中文术语 | 英文译法 | 说明 |
|---|---|---|
| 专注 | Focus | 品牌词 FOCUS 全大写保留 |
| 休息 | Break | 胶囊 / 统计通用 |
| 短暂休息 | Short break | — |
| 长时间休息 | Long break | — |
| 任务 | Task | — |
| 时段（Focus session） | Session | 「N 个 Focus 时段」用 session |
| 时段（设置项 / 计时阶段） | Session | 设置页「时段」行 |
| 到期 / 即将到期 | Due / Upcoming | — |
| 已完成 | Completed | — |
| 已删除 | Deleted | — |
| 仪表板 | Dashboard | — |
| 活动 | Activity | — |
| 设置 | Settings | — |
| 排序 | Sort | — |
| 名称 | Name | 排序项 |
| 手动 | Manual | 排序项 |
| 分钟 | min | 时长单位，plurals 见 §4.3 |
| 秒 | sec | 时长单位 |
| 今日 / 今天 | Today | 相对日 |
| 全部 | All | — |

### 4.2 资源键全表

> 「风险」：`L-RISK` = 英文长度 ≥ 中文 1.5 倍且在 390dp 内容易截断，括号内为容器；`观察` = 偏长但容器可换行/弹性；空 = 无风险。

| 提议资源键 | 中文原文（照抄） | 英文译文 | 出处行号 | 风险 / 容器 | 复用 |
|---|---|---|---|---|---|
| `nav_dashboard` | 仪表板 | Dashboard | L1104；h1 复用 L501 | L-RISK（底部 tab，11sp；§9.5 允许图标-文字间距 4→2dp，不得改字号） | dash h1 |
| `nav_tasks` | 任务 | Tasks | L1105；h1 复用 L554 | L-RISK（底部 tab） | tasks h1 |
| `nav_activity` | 活动 | Activity | L1106；设置行复用 L761 | L-RISK（底部 tab） | set 行 |
| `common_all` | 全部 | All | L699（两处） | — | act 卡片标题 trailing |
| `common_today` | 今天 | Today | L610；h1 复用 L666 | — | act h1、删除分组头 |
| `common_minutes` | 分钟 | min | L473；small「 分钟」L513–L515；L691；L705；L716 | plurals，见 §4.3 | 多屏 |
| `common_seconds` | 秒 | sec | L489；L646；L652 | plurals，见 §4.3 | dash 时间线、act 时间线 |
| `common_delete` | 删除 | Delete | L596 | 观察（确认按钮 54dp 全宽） | — |
| `timer_break` | 休息 | Break | L991；统计列 L514 / L515 | — | dash 两列 |
| `timer_focus` | Focus | Focus | L992 | — | — |
| `timer_short_break` | 短暂休息 | Short break | L993；L694 | 观察（统计 k 标签 12sp） | act 概要 |
| `timer_long_break` | 长时间休息 | Long break | L994；L695 | 观察（统计 k 标签 12sp） | act 概要 |
| `timer_title` | 计时器 | Timer | L1013 | — | — |
| `timer_next_phase` | 下一时段：%1$s | Next: %1$s | L1029；L1074 | — | 占位符=阶段名 |
| `timer_extend` | 延长 %1$d 分钟 | Extend by %1$d min | L1017 | — | 分钟走 common_minutes |
| `timer_custom` | 自定义 | Custom | L1019 | — | — |
| `onb_color_title` | 选择你的颜色 | Choose your color | L789 | L-RISK（h1 34sp，全宽可换行） | — |
| `onb_next` | 下一步 | Next | L794；L809 | — | — |
| `onb_icon_title` | 选择你的应用图标 | Choose your app icon | L801 | L-RISK（h1 34sp，全宽可换行） | — |
| `onb_icon_hint` | 更多选项可在设置中找到。 | More options are available in Settings. | L808 | 观察（sub 17sp，全宽） | — |
| `onb_done_title` | 设置完成 | All set | L817 | — | — |
| `onb_done_sub` | 现在，让我们开始专注吧！ | Let's get focused. | L818 | 观察（sub 17sp；英文不带感叹号，§9.5） | — |
| `onb_finish` | 打开 Focus | Open Focus | L820 | — | — |
| `onb_wordmark` | FOCUS | FOCUS | L803；L804；L805；L771 | — | 品牌字标，双语言保持 |
| `dash_summary_title` | 活动概要 | Activity summary | L509 | 观察（卡片标题 19sp，图标+标题行） | — |
| `dash_stat_focus` | FOCUS | Focus | L513 | — | 英文标题式大小写 |
| `dash_quote_text` | Your work is going to fill a large part of your life, and the only way to be truly satisfied is to do what you believe is great work. | （同左，英文名言原文保留） | L505 | — | 见 §9 DOUBTS D17 |
| `dash_quote_author` | – Steve Jobs | – Steve Jobs | L506 | — | 人名不译；连接号为 `–`（en dash） |
| `dash_timeline_record_fmt` | %1$s – %2$s（%3$d 分钟%4$d 秒） | %1$s – %2$s (%3$d min %4$d sec) | L489（种子记录特例） | 观察（pill 高 24，12sp，ellipsis） | 时间走 LocaleHelper |
| `tasks_title` | 任务 | Tasks | L554 | — | 复用 `nav_tasks` |
| `tasks_today` | 今日 | Today | L556 | — | — |
| `tasks_due` | 即将到期 | Upcoming | L557 | — | — |
| `tasks_all` | 全部 | All | L558 | — | 复用 `common_all` |
| `tasks_done` | 已完成 | Completed | L559 | — | — |
| `tasks_deleted` | 已删除 | Deleted | L563 | — | — |
| `tasks_sub_today` | 今天到期或已逾期 | Due today or overdue | L528 | 观察（页副 14sp） | — |
| `tasks_sub_due` | 未来到期 | Due later | L529 | — | — |
| `tasks_empty_all` | 无任务 | No tasks | L530；L578 | — | — |
| `tasks_empty_today` | 无今日任务 | No tasks today | L579 | — | — |
| `tasks_empty_due` | 无即将到期的任务 | No upcoming tasks | L580 | L-RISK（空态 lbl 22sp，居中全宽） | — |
| `tasks_sort_manual` | 手动 | Manual | L527；L466 | — | — |
| `tasks_sort_due_early` | 最早任务优先 | Earliest due date first | L527–L529；L466 | L-RISK（浮层 popitem 高 52，17sp，width 250） | — |
| `tasks_sort_recent` | 最近任务优先 | Most recent first | L527–L529 | L-RISK（浮层 popitem） | — |
| `tasks_sort_name` | 名称 | Name | L527 | — | — |
| `tasks_confirm_body` | 这将永久删除所有已删除的任务和相关的时间跟踪记录。此操作无法撤销。要继续吗？ | This will permanently delete all deleted tasks and their time-tracking records. This action can't be undone. Continue? | L595 | L-RISK（确认卡正文 17sp，popcard 宽 250） | — |
| `tasks_group_today` | 今天 | Today | L610 | — | 复用 `common_today` |
| `tasks_new_task` | 新任务 | New task | L451；L585；L1280 | — | 缺省标题 |
| `act_title` | 今天 | Today | L666 | — | 复用 `common_today` |
| `act_daily_goal` | 每日目标 | Daily goal | L676 | — | — |
| `act_summary` | 概要 | Summary | L688 | — | — |
| `act_stat_focus_session` | Focus 时段 | Focus session | L690 | — | — |
| `act_stat_focus_time` | 专注时间 | Focus time | L691 | — | — |
| `act_recent` | 近期活动 | Recent activity | L699 | 观察（卡片标题 19sp） | — |
| `act_range_week` | 本周 | This week | L701；L704 | — | — |
| `act_range_10d` | 过去 10 天 | Past 10 days | L701 | L-RISK（seg2 三栏，15sp） | — |
| `act_range_month` | 本月 | This month | L701 | — | — |
| `act_focus_sessions` | %1$d 个 Focus 时段 | plurals，见 §4.3 | L705；L716 | — | — |
| `act_task_activity` | 任务活动 | Task activity | L714 | — | — |
| `act_timeline` | 时间线 | Timeline | L722 | — | — |
| `act_focus_session_label` | ⤴ Focus 时段 | Focus session | L651 | — | 「⤴」为装饰箭头，a11y 不取词 |
| `act_duration_fmt` | %1$d 分钟 %2$d 秒 | %1$d min %2$d sec | L646；L652 | — | 缺省 `0 秒` / `0 sec` |
| `act_share` | 分享 | Share | L726 | — | — |
| `act_edit` | 编辑活动 | Edit activity | L727 | 观察（全宽 pillbtn 18sp，可换行） | — |
| `set_title` | 设置 | Settings | L736 | — | — |
| `set_new_app_group` | 我们的新 App | Our new app | L737 | — | `App` 保留原词 |
| `set_promo_title` | 探索 Moment | Discover Moment | L741 | — | `Moment` 产品名保留 |
| `set_promo_desc` | 减少屏幕时间，提升专注力，享受健康的数字生活。 | Reduce screen time, improve focus, and enjoy a healthier digital life. | L742（原型内含 `<br>` 换行） | L-RISK（promo 正文 14sp） | — |
| `set_promo_action` | 在 App Store 中查看 | View on the App Store | L743 | 观察（按钮高 48，700，全宽） | — |
| `set_account` | 账户 | Account | L746 | — | — |
| `set_subscription` | 订阅 | Subscription | L747 | L-RISK（列表行 17sp，图标 34 + 文案弹性） | — |
| `set_sync_group` | 同步 | Sync | L749 | — | — |
| `set_icloud` | iCloud | iCloud | L751 | — | 品牌名保留 |
| `set_learn` | 学习 | Learn | L754 | — | — |
| `set_learn_sub` | 了解 Focus 如何为你发挥最佳效果。 | See how Focus works best for you. | L754 | L-RISK（列表副文 12sp） | — |
| `set_general_group` | 通用 | General | L756 | — | — |
| `set_session` | 时段 | Session | L758 | — | — |
| `set_notifications` | 通知和闹钟 | Notifications & Alarms | L759 | L-RISK（列表行 17sp） | — |
| `set_sound` | 声音 | Sound | L760 | — | — |
| `set_activity` | 活动 | Activity | L761 | — | 复用 `nav_activity` |
| `set_appearance` | 外观 | Appearance | L762 | — | — |
| `set_live_activity` | 实时活动 | Live Activities | L763 | L-RISK（列表行 17sp） | — |
| `set_smart_reminder` | 智能提醒 | Smart Reminders | L764 | 观察（列表行 17sp） | — |
| `set_privacy` | 隐私 | Privacy | L767 | — | — |
| `set_accessibility` | 无障碍 | Accessibility | L768 | L-RISK（列表行 17sp） | — |
| `set_about` | 关于 | About | L771 | — | — |
| `set_rate` | 喜欢 Focus 吗？留下评价 | Enjoy Focus? Leave a review. | L774 | L-RISK（列表行 17sp，无 chev） | — |

### 4.3 plurals（数量类，禁止字符串拼接）

| plurals 键 | 中文（other） | 英文 one | 英文 other | 出处 |
|---|---|---|---|---|
| `common_minutes` | `%1$d 分钟` | `%1$d min` | `%1$d min` | L473；L513–L515；L691；L705 |
| `common_seconds` | `%1$d 秒` | `%1$d sec` | `%1$d secs` | L489；L646；L652 |
| `act_focus_sessions` | `%1$d 个 Focus 时段` | `%1$d Focus session` | `%1$d Focus sessions` | L705；L716 |

> 读取用 `pluralStringResource(R.plurals.x, n, n)`（DEV_SPEC §9.3）。

### 4.4 不进资源表：由 `core/LocaleHelper.kt` 生成

| 类别 | 原型文案 / 格式 | 出处 | 中文 pattern | 英文 pattern |
|---|---|---|---|---|
| 星期全称 | 星期日 | L510 | `EEEE` | `EEEE` |
| 星期短称 | 周日 / 周一 / 周二 / 周三 / 周四 / 周五 / 周六 | L640；L668；L916 | `EEE` | `EEE` |
| 日期标题 | 2026年12月13日 | L519 | `yyyy年M月d日` | `MMM d, yyyy` |
| 日号 | 13日 … 19日 | L671 | `d日` | `d` |
| 日期范围 | 12月13日至 19日 | L706 | `M月d日至 d日` | `MMM d – MMM d` |
| 相对日 | 今天 | L610；L666 | 由 LocaleHelper 按相对日期返回（「今天 / Yesterday / Tomorrow」类），不拼日期资源 | — |
| 时刻 | `HH:MM`（11:59、12:01） | L472；L651 | `HH:mm` | `HH:mm` |
| 时长（钟面） | `mm:ss`（fmt） | L472 | `mm:ss` | `mm:ss` |
| 月份 / 年份 | 2026年12月（日历，§8.2 不实现） | L910 | `yyyy年M月` | `MMM yyyy` |

### 4.5 规范新增、原型无文案（实现时补资源，原型查不到）

| 提议键 | 用途 | 依据 |
|---|---|---|
| `set_language` | 设置页「语言」行 | DEV_SPEC §9.4 L257；原型设置页无此行 |
| `set_lang_system` | 选项「跟随系统」 | DEV_SPEC §9.4 L257 |
| `set_lang_zh` | 选项「中文」 | DEV_SPEC §9.4 L257 |
| `set_lang_en` | 选项「English」 | DEV_SPEC §9.4 L257 |
| `timer_previous` / `timer_next` / `timer_play` / `timer_pause` / `timer_close` | 图标按钮 contentDescription | §6.7 可点区域 ≥44dp 与 contentDescription 要求；原型按钮无文字 |
| `common_close` | 关闭按钮 contentDescription | L735；L391 |

---

## 5. 交互与动效清单

> 每条：触发条件 → 视觉结果 → 时长 / 曲线。

### 5.1 滚动阈值与外壳合并

| 项 | 触发条件 | 视觉结果 | 时长 / 曲线 | 行号 |
|---|---|---|---|---|
| `scrolled` 吸顶折叠 | `scrollTop > 26` | `.hdr` 内边距 / h1 字号收缩；非 `.keep-top` 的 topbar 高度→0、opacity→0、上移 12px | padding/height/opacity/transform `.2s ease`（opacity `.16s ease`） | L1158；L168–L173 |
| `compactbar` 合并 | 导航可见 **且** `scrollTop > 56` | 进入 §2.3 收起态；反向滚动 `scrollTop ≤ 56` 完全可逆 | 见 §2.4 各 transition | L1160；L176–L187 |
| 监听方式 | `scroll` 事件，`passive:true`；渲染后立即执行一次 `upd()` | — | — | L1162–L1163 |

### 5.2 Tab 切换入场

- 触发：`data-act="tab"` 且目标路由 ≠ 当前路由；先清空 `sortOpen / delConfirm`、`prevRoute=null`，切换后给新 `.screen` 加 `tab-in`（L1250–L1255）。
- 视觉：`opacity .35 → 1`，`translateY 8px → 0`。
- 时长 / 曲线：`.22s`，`cubic-bezier(.25,.8,.35,1)`（L158–L159）。
- 禁止用纯淡入淡出替代（DEV_SPEC §3.3）。

### 5.3 主题切换影响范围

- 触发：引导页选色 `data-act="color"`（L1264–L1268）；启动时读 `localStorage('focus-theme')`（L442）。
- `applyTheme()` 重写 7 个变量：`--accent / --accent-d / --accent-mid / --accent-ring / --accent-l / --accent-shadow / --on-accent`（L433–L439）。
- 受影响界面：所有引用 `var(--accent*)` 的按钮、环、柱、胶囊图标底、选中态、图标色（引用清单见 §1.4 / §3 各节）。
- **不随主题变**：§1.1 末列出的写死色；任务总览四卡配色；设置图标固定底色。

### 5.4 圆环进度与柱状图

| 项 | 计算 / 视觉 | 时长 / 曲线 | 行号 |
|---|---|---|---|
| 仪表板/活动环 | `goal=3`；`pct=min(1, sessions/goal)`；`C=2π×88`；`stroke-dashoffset=C×(1-pct)`；轨道 `#FBE7CE`，弧线 `#F5A83C`，描边 14，r88 | 弧线 `stroke-dashoffset` `.9s cubic-bezier(.2,.9,.3,1)`；首帧先置 `C` 再 `requestAnimationFrame` 到目标值 | L637–L639；L679–L681；L268；L1165–L1170 |
| 计时面板环 | `R=154`；`C=2πR`；`pct=min(1,(total-left)/max(1,total))`；描边 9，round | 由 `paintTimer` 直接写 `stroke-dashoffset`（`toFixed(1)`） | L1007；L1023–L1025；L1075–L1076 |
| 胶囊图标进度 | conic-gradient：`var(--accent) round((total-left)/max(1,total)×360)deg, var(--accent-ring) 0` | 随 `paintTimer` 每秒刷新 | L1071；L1119 |
| 周柱状图 | `maxW=max(1,…week)`；柱高 `max(4,(v/maxW)×88)px`；`v===0` 时 `opacity:.2`；柱宽 24，radius `6 6 2 2`，min-height 3；列间隔 `i×0.045s` 延迟 | `barUp .6s cubic-bezier(.2,.9,.3,1) both`：`scaleY(.04) opacity .45 → scaleY(1) opacity 1` | L641–L642；L101；L266–L267 |
| 仪表板时间线 | 小时格：`top=(h-8)×56`，h=8…20；记录条 `top=(start-480)/60×56`；高度 `max(24, sec/60/60×56)` | 无入场动画 | L487–L489；L492–L493 |

### 5.5 排序浮层与删除确认

| 项 | 触发 | 视觉结果 | 时长 / 曲线 | 行号 |
|---|---|---|---|---|
| 排序浮层打开 | `sort-toggle`（仅 `cfg.sort` 非空的 kind） | `.pops`（right 14 top 92 width 250）内 `.popcard`；当前项显示 check | `menuIn .16s cubic-bezier(.2,.9,.3,1)`：opacity 0 + `translateY(-6px) scale(.97)` → 常态 | L1324；L204；L206；L242 |
| 浮层遮罩 | `popclose` 覆盖整屏 z-index 60 | 点击关闭排序与确认浮层 | — | L205；L600；L1328 |
| 选择排序项 | `sort-pick` | 写 `S.sortBy[kind]`，关闭浮层并重排 | — | L1325–L1327 |
| 删除确认 | `del-ask`（仅 del 页） | `.popcard.cfm`：正文 + 红色删除按钮 | 同 `menuIn` | L1329；L594–L597 |
| 确认清空 | `del-all` | `S.deleted=[]`，关闭确认框 | — | L1330 |

### 5.6 引导页步进与选色

| 项 | 触发 | 视觉结果 | 时长 / 曲线 | 行号 |
|---|---|---|---|---|
| 步进前进 | `onb-next` | `onb=min(2, onb+1)`，整页重渲染 | 无转场动画 | L1270 |
| 选色 | 点 `.swatch` | 立即应用主题；`sel` 环：`0 0 0 3px #fff, 0 0 0 6px var(--accent-d)`；持久化 | `transform .15s`；按压 `scale(.94)` | L1264–L1268；L121–L123 |
| 选图标 | 点 `.iconopt` | `sel` 环 `0 0 0 2.5px var(--accent-d)` | — | L1269；L130 |
| 完成 | `finish-onb` | route=dashboard，`onb=0` | — | L1271 |

### 5.7 页面转场（push / sheet / 返回）

| 转场 | 触发 | 视觉结果 | 时长 / 曲线 | 行号 |
|---|---|---|---|---|
| push 进入 | `navigate(route,'push')` | 旧屏包 `.snap`（`translateX(-22%)`，opacity `.94`）；新屏 `.push-in`：`translateX(100%) → 0`，阴影 `-16px 0 40px rgba(10,14,22,.12)` | `pushIn .34s cubic-bezier(.32,.72,0,1)`；`snapOut .34s cubic-bezier(.32,.72,0,1)`；470ms 后移除 snap | L1216–L1225；L151；L153；L155–L156 |
| sheet 进入 | `navigate(route,'sheet')`（settings） | 旧屏 `.snap.dim`：opacity `.4` + `blur(2px)`；新屏 `.as-sheet`：top 30，radius `30 30 0 0`，`translateY(100%) → 0`，阴影 `0 -12px 50px rgba(10,14,22,.18)` | `sheetUp .42s cubic-bezier(.16,1,.3,1)`；`snapDim .4s ease` | L1221；L152；L154；L161–L162 |
| 返回（sheet） | `goBack()` 且当前屏 `.as-sheet` | `.sheet-down`：`translateY(100%)`，240ms 后切路由重渲染 | `sheetDown .26s cubic-bezier(.4,0,.6,1)` | L1232–L1234；L163–L164 |
| 返回（push / nonav / t-*） | `goBack()` 其余分支 | `.push-out`：`translateX(100%)`，240ms 后切路由 | `pushOut .26s cubic-bezier(.4,0,.6,1)` | L1235–L1237；L157；L160 |
| 弹层进入 | `S.sub` 渲染 sheet | scrim `opacity 0→1`（blur 3px）；sheet `translateY(110%) scale(.985) opacity .5 → 0 / scale 1 / 1` | scrim `fade .26s ease`；sheet `sheetIn .42s cubic-bezier(.16,1.02,.28,1)` | L139–L140；L143；L145 |
| 弹层关闭 | `dismissLayers` | scrim `fadeOut .22s forwards`；sheet `sheetOut .24s cubic-bezier(.4,0,.6,1)`：`translateY(110%) scale(.99) opacity 0`；210ms 后回调 | 见左 | L142；L146–L147；L1210–L1215 |
| 按压反馈 | 各按钮 `:active` | cbtn / sqbtn / navitem / navsearch / chip / swatch `scale(.94)`；taskrow `scale(.985)`；statcard `scale(.972)` + brightness `.96`；fab `scale(.95)`；tsbtn `scale(.93)` | 无统一时长（CSS transition 见各类） | L265；L261；L192；L113；L236 |

### 5.8 计时面板开合与拖拽

| 项 | 触发 | 视觉结果 | 时长 / 曲线 | 行号 |
|---|---|---|---|---|
| 打开 | `open-timer` | `#tsheet.on`；scrim opacity 0→1；面板 `translateY(103%) → 0` | scrim `opacity .3s ease`；面板 `transform .48s cubic-bezier(.16,1.02,.28,1)` | L1331；L218–L221 |
| 关闭 | `close-timer` | 面板回 `translateY(103%)` | 同上反向 | L1332；L220–L221 |
| 拖拽 | 起点限 `.tsgrab` / `.tshead`；pointerdown 起记录 `sy` | 面板跟随 `translateY(dy)`；拖拽期间移除 transition | — | L1045–L1050；L1051–L1055 |
| 抬手 | `pointerup` | `dy>90`：回 `103%`，240ms 后关闭；否则回弹 `0` | 回弹 `transform .3s cubic-bezier(.32,.72,0,1)` | L1056–L1065 |
| 阶段切换 | `ts-prev / ts-next` | `tset(i)`：阶段 `(i+4)%4`，`total=min×60`，`left=total`，`running=false` | — | L997–L1002；L1339–L1340 |

### 5.9 计时引擎（原型事实；规范要求见 §9 DOUBTS D2）

- 原型：`setInterval(...,1000)`，`running` 为真且 `left>0` 时 `left--` 并 `paintTimer()`；到 0 后：focus 阶段写一条 record（`end=721`，`start=end-round(total/60)`，`sec=total`），`week[0]+=1`；推进阶段并重置（L1354–L1373）。
- `paintTimer()` 刷新胶囊时间、胶囊图标 conic 进度、面板时间 / 副标题 / 弧线（L1067–L1077）。

---

## 6. 数据事实

### 6.1 初始状态 `const S`（L444–L469）

| 字段 | 初始值 | 行号 |
|---|---|---|
| `route` | `'onboarding'` | L445 |
| `onb` | `0` | L446 |
| `theme` | `savedTheme`（localStorage `focus-theme`，缺省 0） | L447；L441–L442 |
| `appIcon` | `0` | L448 |
| `tasks` | t1：`读一章书`，note `''`，due `2026-12-13`，segs 1，min 25，done false，color `var(--accent)`；t2：`新任务`，due `null`，segs 0，min 25，done false | L450–L451 |
| `records` | `[{taskId:'t1', date:'2026-12-13', start:719, end:721, sec:105}]` | L453 |
| `week` | `[1,0,0,0,0,0,0]`（周日…周六） | L454 |
| `timer` | `{mode:'break', running:false, left:300, total:300, taskId:'t1'}` | L455 |
| `timerOpen / timerPhase / extOpen` | `false / 0 / false` | L456 |
| `draft / sub` | `null / null` | L457–L458 |
| `calMonth` | `{y:2026, m:11}`（0-based，12 月） | L459 |
| `picker` | `{segs:2, hrs:0, mins:25, focus:25, short:5, long:20}` | L460 |
| `allocMode` | `0` | L461 |
| `durOpen` | `{focus:true, short:false, long:false}` | L462 |
| `search / filter / settingsOpen` | `'' / 0 / false` | L463–L465 |
| `sortBy` | `{all:'手动', today:'最早任务优先', due:'最早任务优先'}` | L466 |
| `sortOpen / delConfirm` | `false / false` | L467 |
| `deleted` | `[{id:'d1', title:'读一章书', when:'今天'}]` | L468 |

### 6.2 派生函数

| 函数 | 规则 | 行号 |
|---|---|---|
| `totalStats()` | `sec = Σ records.sec`；返回 `{sessions: records.length, minutes: floor(sec/60), sec}` | L476–L479 |
| `fmt(s)` | `mm:ss`，两位补零：`floor(s/60):(s%60)` | L472 |
| `hm(s)` | `floor(s/60) + ' 分钟'` | L473 |
| `today` | 常量 `'2026-12-13'` | L474 |
| `taskById(id)` | `S.tasks.find(t => t.id===id)` | L480 |
| `esc(s)` | 转义 `& < > "` | L475 |

### 6.3 TASK_KINDS 全表（L526–L532）

| kind | title | sub | sort 选项 | fab | empty | trash |
|---|---|---|---|---|---|---|
| `all` | 全部任务 | `''` | 手动 / 最早任务优先 / 最近任务优先 / 名称 | `true` | — | 否 |
| `today` | 今日 | 今天到期或已逾期 | 最早任务优先 / 最近任务优先 / 名称 | `true` | — | 否 |
| `due` | 即将到期 | 未来到期 | 最早任务优先 / 最近任务优先 / 名称 | `true` | — | 否 |
| `done` | 已完成 | `''` | `[]` | `false` | `{icon:'inbox', text:'无任务'}` | 否 |
| `del` | 已删除 | `''` | `[]` | `false` | — | `true` |

**列表过滤规则**（L573–L577）：
- `all`：全部任务，按 `sortBy.all || '手动'`
- `today`：`due===today && !done`，按 `sortBy.today || '最早任务优先'`
- `due`：`due && due>today && !done`，按 `sortBy.due || '最早任务优先'`
- `done`：`done` 为真，不排序
- `del`：`S.deleted`，不排序

**`sortTasks(list, mode)`**（L533–L539，先 `slice()` 复制）：
- `名称`：`title` 按 `localeCompare(..., 'zh')`
- `最早任务优先`：`due || '9999'` 字符串 `localeCompare`
- `最近任务优先`：`reverse()`
- 其他（手动）：原序

### 6.4 周数据与日历含义

- `S.week` 长度 7，下标 0=周日 … 6=周六（L454；L640）；柱高含义见 §5.4。
- `records[].start/end` 为当日分钟数（719=11:59，721=12:01）；`sec` 为秒（L453）。
- `calMonth {y:2026, m:11}`：0-based 月份，渲染时 `m+1`（L459；L892–L899）。

### 6.5 计时阶段 `PHASES`（L990–L995）

| 下标 | n | kind | min |
|---|---|---|---|
| 0 | 休息 | break | 5 |
| 1 | Focus | focus | 25 |
| 2 | 短暂休息 | short | 5 |
| 3 | 长时间休息 | long | 20 |

### 6.6 图标字典（`const I`，L367–L412；基准尺寸=svg width×height）

| 键 | 尺寸 | 键 | 尺寸 | 键 | 尺寸 |
|---|---|---|---|---|---|
| user | 22×22 L368 | grid | 22×22 L369 | bars | 18×18 L370 |
| lamp | 26×26 L371 | coffee | 24×24 L372 | calendar | 22×22 L373 |
| share | 22×22 L374 | plus | 26×26 L375 | dots | 22×22 L376 |
| tray | 26×26 L377 | caldots | 26×26 L378 | checkcircle | 26×26 L379 |
| trash | 22×22 L380 | trashfill | 24×24 L381 | prev | 24×24 L382 |
| next | 24×24 L383 | extend | 22×22 L384 | play | 22×22 L385 |
| pause | 20×20 L386 | search | 26×26 L387 | chev | 18×18 L388 |
| chevL | 20×20 L389 | check | 24×24 L390 | x | 20×20 L391 |
| home | 24×24 L392 | tasks | 24×24 L393 | sort | 22×22 L394 |
| pie | 18×18 L395 | clock | 18×18 L396 | book | 32×32 L397 |
| hourglass | 18×18 L398 | bell | 18×18 L399 | speaker | 18×18 L400 |
| sun | 18×18 L401 | realtime | 18×18 L402 | alarm | 18×18 L403 |
| lock | 18×18 L404 | access | 18×18 L405 | heart | 18×18 L406 |
| star | 18×18 L407 | cloud | 18×18 L408 | bulb | 18×18 L409 |
| xcircle | 20×20 L410 | mic | 18×18 L411 | inbox | 58×58 L412 |

> `checkcircle` 内部圆底 `#fff`、对勾 `#ADADAD`（L379）；`trashfill` 填充 `#EE7B7B`（L381）。原型内多处用 `.replace()` 临时改图标尺寸（如 check 24→14/18/62、search 26→20、sun 18→34），实现时以本基准尺寸为准，缩放由组件 `size` 参数控制。

---

## 7. 视图 / 函数行号区间

| 函数 / 常量 | 行号区间 | 本轮是否提取 |
|---|---|---|
| `const I`（图标字典） | L367–L412 | 是（§6.6） |
| `COLORS` | L416 | 是（§1.1） |
| `hex2rgb / mixHex / applyTheme` | L419–L440 | 是（§1.1 / §5.3） |
| `savedTheme` 读取 | L441–L442 | 是 |
| `const S` | L444–L469 | 是（§6.1） |
| `fmt / hm / today / esc / totalStats / taskById` | L472–L480 | 是（§6.2） |
| `vDashboard` | L483–L523 | 是（§3.1） |
| `TASK_KINDS` | L526–L532 | 是（§6.3） |
| `sortTasks` | L533–L539 | 是（§6.3） |
| `vTasks` | L540–L568 | 是（§3.2） |
| `vTaskList` | L570–L616 | 是（§3.3） |
| `vActivity` | L635–L729 | 是（§3.4） |
| `vSettings` | L732–L777 | 是（§3.5） |
| `vOnboarding` | L780–L823 | 是（§3.6） |
| `PHASES / loose / tsSet` | L990–L1002 | 是（§3.7 / §6.5） |
| `renderTimer` | L1003–L1041 | 是（§3.7） |
| `bindTSDrag` | L1042–L1066 | 是（§5.8） |
| `paintTimer` | L1067–L1077 | 是（§5.4 / §5.9） |
| `render`（外壳组装） | L1080–L1149 | 是（§2.5） |
| `afterRender` | L1153–L1176 | 是（§5.1 / §5.4） |
| `bindInputs` | L1178–L1188 | 否（详情/搜索输入，§8.2） |
| `bindPickers` | L1190–L1207 | 否（picker 弹层，§8.2） |
| `dismissLayers` | L1210–L1215 | 是（§5.7，弹层通用机制） |
| `navigate / goBack` | L1216–L1241 | 是（§5.7） |
| 点击委托（`data-act` 全分支） | L1244–L1351 | 是（各屏交互节） |
| 倒计时 `setInterval` | L1354–L1373 | 是（§5.9） |
| 状态栏时钟 `clock` | L1376–L1381 | 否（系统状态栏，非业务屏） |

---

## 8. 本轮不提取（§8.2，禁止展开实现）

`vDetail` 任务详情/编辑页（L826–L859）；`vSearch` 搜索页（L618–L632）；`sheetTask`（L862–L889）、`sheetDue`（L891–L920）、`sheetAlloc`（L933–L957）、`sheetDur`（L959–L987）四个弹层及 `pickerHTML`（L922–L931）；添加活动弹层、分享活动弹层；2026 年度概览、活动页全部子页。

---

## 9. DOUBTS · 原型与规范不一致 / 规范未覆盖项

> 供 organizer 修订 DEV_SPEC；每条给出原型事实与出处。

**D1. `--accent-shadow` 推导方式**：规范 §3.1 未写明阴影色是否随主题。原型 L14 根节点写死兜底 `rgba(76,141,246,.35)`；但 `applyTheme()` L438 运行时按选中色 RGB 覆写为 `rgba(r,g,b,0.35)`。即**运行时随主题变**，根兜底仅在脚本执行前可见。实现应按主题推导，不要写死蓝色阴影。

**D2. 计时引擎节拍**：规范 §4 L109 要求 `delay(200)` 按时间戳重算；原型 L1354 为 `setInterval(1000)` 直接 `left--`。以规范为准（单点引擎、时间戳恢复），原型数值仅作初始 `left/total` 参考。

**D3. 底栏图标尺寸**：规范 §3.2 `navItemIcon 22`；原型三图标基准不一：home 24 L392、tasks 24 L393、activity(bars) 18 L370。需规范统一基准尺寸。

**D4. 胶囊时间字号**：规范 §3.2 `capsuleTime 20sp`；原型展开态 24px L87，仅收起态 20px L179。规范需区分两态。

**D5. tab 入场曲线**：规范 §3.3 `tabIn = 220ms EaseOut`；原型 L158 为 `cubic-bezier(.25,.8,.35,1)`。时长 220ms 一致，曲线需对齐。

**D6. 合并动效时长**：规范 `morph 420ms`；胶囊四量 `.42s` L82 一致，但 navpill `flex-basis .4s` L76、navitem `width .34s` L77 时长不同。需规范明确哪些量走 420ms、哪些走各自时长。

**D7. 危险色**：规范 `danger #E5484D` L65；原型实际使用：确认按钮文字 `#FF3B30` L212、trashfill `#EE7B7B` L381、通知/声音/评价图标底 `#E8474C` L759/L760/L774。需规范补齐色板。

**D8. Chevron 颜色与尺寸**：规范 §5 默认 `#C3C7CD` / 16dp；原型 `.chev` 色 `#C4C8CE` L341，svg 18×18 L388。

**D9. `chipBg` 令牌**：规范 `chipBg #F1F3F6` L65；原型 `.chip` 底色为 `#fff` L279，`#F1F3F6` 仅作 toolbar 按压底 L44。令牌用途需澄清。

**D10. 收起态导航圆点**：规范 §5 L153 称「左侧 52dp 白圆」；原型 L186 收起态 `.navitem.on` 为 `background:transparent`、color accent，**无白底**；navpill 收起宽 64 L184。

**D11. 收起态播放键**：规范 L153「播放键 40dp」；原型 L183 仅覆盖 `width:40`，height 仍 44 L90。

**D12. 收起态搜索圆钮**：规范未提；原型 `.navsearch` 在 compactbar 下无覆盖，保持 64×64 L79。需确认收起态是否保留/缩放。

**D13. 写死但外观近似主题色的元素**（实现不得联动主题）：活动圆环轨道 `#FBE7CE` L680、弧线 `#F5A83C` L681、内底 `#FDF8F1` L95、内数字 `#F5A83C` L95；仪表板空圆 `#F0F1F4` L61；胶囊专注图标描边 `#FBDDB0` L85。

**D14. 仪表板第三列文案/图标错配**：L515 图标为 book L397，文案为「休息」（与第二列 coffee 重复）。疑似原型素材错误，需规范确认第三列应为「专注」还是另一指标。

**D15. 活动页日期条**：日期文案 `i+13` → 13日…19日 L671；范围标题 `12月13日至 19日` L706，「至」与 `19日` 之间有一个半角空格。本地化时按 LocaleHelper 规则处理，勿照抄空格。

**D16. 引导第二步禁用条件**：L809 禁用条件 `S.appIcon===null`，但初始 `appIcon:0` L448，原型内按钮永不禁用。该分支为死代码。

**D17. 英文名言本地化**：L505 引文与 L506 作者名原型即为英文，规范 §9 未覆盖外文引文是否需要中文译文。当前地图按「双语言保留原文」处理。

**D18. 设置页语言行**：规范 §9.4 L257 要求设置页提供「跟随系统 / 中文 / English」三选一；原型 vSettings L732–L777 无此行，需补原型或确认由 E owner 按规范新增。

**D19. 图标数量**：规范 §5 列 41 个 `Ico.*`；原型 `const I` 共 45 个键，按大小写归一后真正多出 4 个：`chev / chevL / extend / mic`（`caldots=CalDots`、`checkcircle=CheckCircle`、`trashfill=TrashFill`、`xcircle=XCircle` 为同名大小写差异）。需核对 Icons.kt 清单是否补齐这 4 个。

**D20. 状态栏**：原型 `.statusbar` 高 52px、`padding:0 26px`、15px/600/ls `.2px` L23；规范 §3.2 令牌未含状态栏尺寸。

**D21. `accent-mid` 兜底值**：L12 根节点 `#BFD9FB`，运行时 L435 覆写为 `mix(c,#fff,.72)`。同 D1，兜底值仅初始化前可见。

**D22. 页面底色**：规范 `bg #F6F7F9`；原型 body 设备背景 `#E7E9ED` L18，屏幕/手机壳背景 `#F6F7F9` L19。实现时设备背景不进 Compose 屏。

**D23. 设置页顶部内边距**：vSettings 内联 `padding-top:70px` L734，覆盖 `.screen` 的 58px 顶距；规范 `screenPadTop 58` 未含此特例。

**D24. 引导装饰高度**：`.onb-deco` CSS 高 230px L117，svg viewBox 高 240 L781，存在 10px 差（`preserveAspectRatio="none"` 拉伸）。

**D25. 活动页 toolbar 行为**：share / dots 为 `noop` L661/L663，plus 跳 `new-task`；按 §8.2 这些入口本轮不绑定跳转，仅保留按压反馈。

**D26. 持久化键名**：规范 §4 列 `theme / tasks / timerLeft`；原型实际键为 `focus-theme` L442，且无 tasks/timerLeft 持久化实现（原型仅内存态）。需以规范键名为准并补持久化。
