# 设计系统（Miuix / HyperOS 风格）

`core/designsystem` 现在是 **Miuix 的一层薄适配**，不再自己实现一套组件。

- 底层：`top.yukonga.miuix.kmp:miuix-ui`（0.9.1，与 Compose 1.11.0 / Kotlin 2.3.21 对齐），提供卡片、行、按钮、开关、勾选框、输入框、TabRow、悬浮导航、标题栏、半屏面板。
- 本层：`CouiTheme` 把 Miuix 的语义色与字阶翻译成项目自己的槽位，页面只认 `CouiTheme.colors` / `CouiTheme.type`；图表、状态胶囊、业务浮层这类上游没有的元素继续由本层提供。
- 这样换库只改本层，页面不用动；同时所有组件（含图表）永远与 Miuix 卡片同一套配色。

## 1. 主题

```kotlin
CouiTheme(darkTheme = dark, accent = CouiAccent.of(settings.accentId)) { ... }
```

内部是 `MiuixTheme(colors = miuixColors(accent, dark))`，再 `CompositionLocalProvider` 注入 `CouiColors` / `CouiTypography` / `CouiDimens`。

配色实例 **必须 `remember(主题, 强调色)`**：`CouiColors` 挂在 `staticCompositionLocal` 上，每次新建都会让三个页面 + 导航整体重组，表现为切页闪烁。

### 1.1 颜色槽位

值来自 Miuix，不再自己写死：

| 槽位 | 来源 | 用途 |
| --- | --- | --- |
| `page` | `surface` | 页面底色 |
| `card` | `surfaceContainer` | 卡片 |
| `field` | `secondaryContainer` | 输入框、内嵌区块 |
| `textPrimary` / `textSecondary` / `textTertiary` | `onSurface` / `onSurfaceVariantSummary` / `onSurfaceVariantActions` | 三级文本 |
| `separator` | `dividerLine` | 发丝分隔线 |
| `accent` / `accentContainer` / `onAccent` | `primary` / `tertiaryContainer` / `onPrimary` | 主操作、选中态 |
| `danger` / `success` / `warning` | `error` / 自算 | 语义色 |
| `glass` / `glassHighlight` / `shadow` | 自算 | 提示条、浮动面板的材质 |
| `scrim` | `windowDimming` | 浮层遮罩 |

强调色 6 档（蓝/绿/橙/红/紫/青），`miuixColors()` 只覆盖 `primary` 一族，`tertiaryContainer` 按强调色 12%（浅色）/ 22%（深色）与容器色混合，作为「强调色浅底」。

### 1.2 字阶

`CouiTypography` 直接映射 Miuix 的字阶，标题位补字重（上游字阶只有字号）：

| 令牌 | 来源 | 用途 |
| --- | --- | --- |
| `largeTitle` | `title1` + Bold | 页面大标题 |
| `title` / `title2` | `title2` / `title3` | 面板标题、金额大字 |
| `headline` | `title4` + SemiBold | 卡片主文本 |
| `body` / `bodyStrong` | `main` | 正文（17sp，不是 `body1` 的 16sp） |
| `subhead` | `body2` | 行副标题 |
| `footnote` / `caption` | `footnote1` / `footnote2` | 说明、标签 |
| `mono` | `title4` + Monospace | **取件码**，等宽保证多位码不串行 |

### 1.3 尺寸

`CouiDimens` 只剩三个还在用的常量：`iconTile`(34dp)、`navHeight`(62dp)、`hairline`(0.6dp)。
其余圆角、行高、内边距都交给 Miuix 组件自己的默认值——两套尺寸并存只会让同一屏出现两种行高。

## 2. 形状

`CouiSquircleShape(radius)` 用四段 `cubicTo` 画连续曲率圆角，用在 Miuix 覆盖不到的图表与面板上。

`CouiShapes` 只剩 `field` 一个单例。**必须是 `val`，不能写成 `get()`**：每次取值都 new 一个 Shape 会让
`clip` / `background` 的 modifier 每次重组都变、图层反复重建，`floatingHalo` 的 outline 缓存也按实例比对，
新实例永远不命中，滚动时每帧都在重算超椭圆 Path。

## 3. 本层保留的自定义能力

| 能力 | 实现 | 为什么还需要 |
| --- | --- | --- |
| 弹簧按压 | `Modifier.couiClickable` | 统一 0.972 缩放 + `spring` 回弹，给 Miuix 之外的点击区（图表、日期格）用 |
| 玻璃材质 | `Modifier.glassSurface` | 液态玻璃：导航条、对话框、浮动面板需要半透明材质 |

### 3.1 液态玻璃

`GlassMode`（`AUTO` / `ON` / `OFF`，存在设置里）决定 `CouiTheme(glass = …)`：`AUTO` 在小米 / Redmi / POCO 且系统属性能读到 MIUI / HyperOS 版本号时开启。

开启后有三处变化：

- `glassSurface` 换成液态玻璃配方：竖向三段渐变（透光厚度）+ 左上斜射高光（折射）+ 底沿暗边（厚度）+ 0.9dp 高光描边；
- 底部 / 顶部导航条、`CouiConfirmDialog` 与更新弹窗改用玻璃，其余卡片仍是不透明（HyperOS 里只有浮层是玻璃）；
- `CouiPage` 的页面底色换成 `page → pageSheen → page` 的极淡渐变，给玻璃一点可透的东西——没有它，白玻璃压在纯白底上还是白的。

**这是材质模拟，不是真实背景模糊**：Compose 同一窗口内拿不到背后内容的采样，跨窗口的 `setBackgroundBlurRadius` 对页面内浮层无效。真正要上模糊，得用 `GraphicsLayer` 录制页面再模糊采样，代价是每帧多一次全屏合成。
| 悬浮光晕 | `Modifier.floatingHalo` | 多层「放大轮廓 + 下移」叠柔和投影，**不用 `Modifier.shadow`**：平台投影是独立图层，按压缩放动画中重绘不及时，浅色下会残留白框 |
| 卡片底 | `Modifier.couiCard` | 图表区、自定义面板的底色与圆角 |
| 长按 | `combinedClickable(onLongClick)` | 取件码条目长按唤出操作面板 |

`CardListPosition`（`Single` / `First` / `Middle` / `Last`）由 `cardListPositionOf(index, count)` 计算：分组卡片只有首行带上圆角、末行带下圆角，行间分隔线缩进到文字起点。

## 4. 组件

本层对外只暴露页面在用的这些：

| 组件 | 文件 | 说明 |
| --- | --- | --- |
| `CouiText` | CouiComponents.kt | 绑定 `CouiTheme.type` 的文本 |
| `GroupCard` / `SectionHeader` / `SectionFooter` | 同上 | 分组卡片与组说明 |
| `CouiRow` | 同上 | 图标 + 标题 + 右侧值/箭头，自动处理分隔线与圆角 |
| `CouiSwitch` / `CouiCheckbox` | 同上 | 开关、批量勾选 |
| `CouiButton` | 同上 | `Large` / `Small` / `Link` × `Default` / `Primary` / `Danger` |
| `CouiSegmented` | 同上 | 包一层 Miuix `TabRow`（主题、导航位置、账目类型、驿站/快递柜）。配色显式传入：轨道 = `field`，选中段 = 强调色实底 + `onAccent` 文字，10dp 圆角矩形（36dp 高），不吃上游「选中 = 卡片色」的默认值——那个在浅色卡片里几乎看不出选中 |
| `CouiTextField` | 同上 | 基于 Miuix 输入框 |
| `StatusPill` / `IconTile` | 同上 | 状态胶囊、行首图标底板 |
| `CouiBottomNavigation` / `CouiTopNavigation` | CouiNavigation.kt | 底部悬浮导航条 / 顶部分段导航 |
| `CouiPage` | CouiPage.kt | 大标题（含 subtitle 与 actions）+ 列表 + 浮动按钮。不再有滚动时浮出的第二条标题栏；`floatingLift` 传页面内底部条带的实测高度，浮动按钮自动抬到条带之上 |
| `CouiSheet` footer | CouiOverlays.kt | 底部固定区。工时页的补录面板把它当「按钮区 + 实时收入预览」，记账页用它钉住金额与键盘 |
| `CouiSheet` / `CouiConfirmDialog` | CouiOverlays.kt | 半屏面板与破坏性操作确认。`footer` 是钉在底部的固定区（记一笔把金额读数 + 数字键盘放在这里） |
| `CouiDonut` / `CouiBarChart` / `CouiProgressBar` / `CouiEmptyState` | CouiCharts.kt | 分类占比、月度趋势、预算进度、空态 |

## 5. 导航两种形态

四个页面（记账 / 取件码 / 工时 / 设置）放在 `HorizontalPager` 里，点击导航与左右滑动都能切换；导航只负责把页码滚过去，高亮读 `pagerState.currentPage`。冷启动的初始页由设置里的 `startPage` 决定，只影响 `rememberPagerState(initialPage = …)`，运行中不改变当前页。

| | 底部（默认） | 顶部 |
| --- | --- | --- |
| 形态 | 悬浮圆角导航条，距底部安全区 16dp | 吸附式分段控件，位于安全区下方 |
| 内容避让 | `CouiPageMetrics.bottomContentInset = navHeight + 24dp` | `hasTopNavigation = true`，底部只留安全区 |
| 切换 | 设置 → 导航 → 分段控件，即时生效 | 同左 |

两种形态共用同一份 `CouiNavItem(id, label, icon)` 列表，页面本身不知道导航在哪一侧。

## 6. 视觉验收要点

- [x] 卡片留白 16dp，行高由 Miuix 决定，分隔线左端与文字对齐
- [x] 只保留列表顶部的大标题：滚动不再浮出常驻标题栏（深色下那条横条会变成一块黑边）
- [x] 按压有缩放反馈，松手弹簧回弹
- [x] 深色模式下文本对比度 ≥ 4.5:1
- [x] 取件码使用等宽字体，多位数不串行
- [x] 金额右对齐、等宽数字，滚动与切换不抖动
