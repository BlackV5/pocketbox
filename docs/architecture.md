# 架构说明

## 1. 设计目标

| 目标 | 落地方式 |
| --- | --- |
| 完全本地、无后端 | 只有 SQLite + 本地设置存储；唯一的出网动作是「检查更新」，且可关闭 |
| 一套 UI 跑两端 | Compose Multiplatform，UI 全部写在 `commonMain`，平台差异收敛到 `expect/actual` |
| 业务规则可测 | 金额、排序、解析、版本比较、统计全部为纯函数，放在 `core/model` 与 `core/data` 的无副作用层 |
| 换主题/换导航形态不改页面 | 导航形态由 `settings.navPosition` 驱动，页面只声明内容与浮动按钮 |

## 2. 分层与依赖方向

```
composeApp  ──────────────►  core/designsystem
    │                              │
    ├──────────────►  core/data ───┤
    │                    │         │
    └──────────────►  core/model ◄─┘
```

- `core/model`：零依赖（仅 kotlinx-datetime / coroutines）。**不允许**出现 Android 或 Compose 类型。
- `core/data`：依赖 model；负责 SQL、仓储、统计、解析、更新、导出。对外只暴露挂起函数与 `StateFlow`。
- `core/designsystem`：只依赖 Compose，不认识业务模型，因此可以整体替换或复用。
- `composeApp`：唯一知道「四个页面之间如何切换」的模块。

依赖方向严格单向，`core/data` 不引用 designsystem，保证数据层可以在无 UI 环境下跑测试。

## 3. 平台边界（expect / actual）

当前只构建 Android 目标，`actual` 只有一份；保留 `expect` 是为了把平台相关代码集中在三个文件里：

| expect 声明 | Android actual |
| --- | --- |
| `createPlatform(): Platform` | `AndroidPlatform`（`AndroidSqliteDriver`、`SharedPreferences`、`HttpURLConnection`、`FileProvider`） |
| `Platform.driver(name)` | 应用 `filesDir` 下的 `pocketbox.db` |
| `Platform.installApk(...)` | 写入 `cache/updates/` 后经 FileProvider 触发安装 |
| `ApplySystemBars(darkTheme)` | 设置状态栏/导航栏图标明暗（edge-to-edge） |
| `PlatformBackHandler` | `androidx.activity.compose.BackHandler` |

`Platform` 接口刻意保持小而扁平（HTTP GET/任意方法、剪贴板、写文件/打开/分享、装包、开链接），这样以后接 iOS / 鸿蒙时只需要再写一个 `actual`。

## 4. 状态管理

单容器 `PocketBoxAppState`（`composeApp/AppState.kt`）承担三件事：

1. **持有**：数据库、四个仓储（记账 / 取件码 / 工时 / 设置）、更新服务、WebDAV 客户端；
2. **快照**：把仓储结果折算成 UI 直接可渲染的不可变数据（`dayGroups`、`monthSummary`、`categoryStats`、`trend`、`stationGroups`…），用 `mutableStateOf` 暴露；
3. **动作**：`addEntry`、`markSelectedPicked`、`startShift`/`stopShift`、`exportJson`/`restoreBackup`、`updateSettings` 等，执行后统一调用对应的 `refreshXxx()` 重新取数。

没有引入额外的 MVVM 框架：页面是无状态的 `@Composable`，状态与动作由参数注入。好处是页面可以脱离数据库直接渲染（便于预览），坏处是 `AppState` 会比较大——这是有意为之的取舍，换来的是「想定位某个交互，只需要看两个文件」。

月份切换、批量选择等纯 UI 状态留在页面内部（`remember`），不进全局状态。

页面之间的切换由 `HorizontalPager` 承载，`PagerState` 是唯一数据源：导航点击调用 `animateScrollToPage`，手势滑动直接改页码，选中态读 `currentPage`，因此两条路径天然一致。冷启动的初始页读设置里的 `startPage`，只在 `rememberPagerState` 的 `initialPage` 生效。

提示条（Toast）用深色磨砂胶囊而不是浅色玻璃：浅色主题下白色玻璃与页面底色几乎同色，点完按钮只会看到一个「白框」，既不像提示也看不清文字。

## 5. 关键交互的时序

### 5.1 保存一笔账

```
AddEntrySheet 校验金额 -> state.addEntry(...)
   -> LedgerRepository.addEntry()           写入 entry
   -> applyBalanceDelta(kind, amount, ...)  按类型联动账户余额
   -> lastInsertedId()                      返回新 id
   -> refreshLedger()                       重取当月账目 + 汇总 + 统计
```

转账按 `EXPENSE`/`INCOME` 的对偶处理：源账户 `-amount`，目标账户 `+amount`；编辑时**先冲销旧账再记新账**，删除时反向冲销，保证「账户余额 = 初始余额 + Σ账目」这一不变量恒成立。

### 5.2 确认已取 + 撤销

```
长按/点击条目 -> PickupActionSheet -> 确认已取
   -> markPicked(ids)   状态 PENDING -> PICKED，写入 pickedAt
   -> 展示 3 秒 UndoBar；期间在内存里保留被改动的 id 列表
   -> 用户点撤销 -> restorePickups(ids) 状态回 PENDING
   -> 超时后 UndoBar 消失，记录进入历史
```

撤销只依赖 ids，不复制整行数据，因此即使期间有新包裹进来也不会被误删。

### 5.3 检查更新

```
SettingsScreen.checkForUpdate()
   -> UpdateService.check(currentVersion)
        GET api.github.com/repos/{owner}/{repo}/releases?per_page=10
        取第一个非 draft / 非 prerelease 的 tag，与本地 versionName 做语义化比较
   -> Available(info, currentVersion)  -> UpdateDialog
        下载地址 = Mirrors.downloadUrl(settings.effectiveMirrorPrefix, info.assetUrl)
   -> 下载字节 -> Platform.installApk() -> fileprovider 安装
```

镜像前缀只影响**下载**，不影响 API 查询；这是刻意的，因为镜像站通常只代理 `github.com` 的资源路径，不代理 `api.github.com`。

## 6. 扩展点

| 想加什么 | 改哪里 |
| --- | --- |
| 新的账目类型 | `EntryKind` + `applyBalanceDelta` 的 `when` + 记账面板的分段控件 |
| 新的统计维度 | `LedgerAnalytics` 新增纯函数，页面新增 `CouiBarChart` / `CouiDonut` 区块 |
| 新的短信模板 | `PickupSmsParser` 里加正则，并补一条 `PickupSmsParserTest` 用例 |
| 新的镜像预设 | `Mirrors.presets` 追加一项即可，设置页自动出现 |
| 新的强调色 | `CouiAccent` 枚举追加 |

## 7. 验收清单

- [x] `:composeApp:assembleDebug` 通过（仅 Android 目标，桌面端已移除）
- [x] `./gradlew :core:model:testDebugUnitTest :core:data:testDebugUnitTest` 全部通过（49 个用例）
- [x] 三页支持左右滑动切换，滑动与点击导航状态一致
- [x] 导航栏在顶部/底部之间切换后布局不重叠（顶部模式隐藏底栏与浮动按钮下移）
- [x] 按压动画不残留白框（投影改为自绘轮廓层并缓存 outline，Toast 改为深色胶囊）
- [x] 分段控件改为单滑块迁移，切换不留残影
- [x] 浮动按钮不再遮挡列表末尾内容（`CouiPage` 为其预留高度）
- [x] 记账日期支持任意一天（内联月历，未来日期不可选）
- [x] 启动图标为自适应矢量图标，含 Android 13 单色主题图标层
- [x] 记账：新增/编辑/删除后账户余额与账目一致
- [x] 取件码：一信多码拆分、重复码去重、货架号自然升序
- [x] Android APK 产出：`tools/build-apk.sh` 构建通过，产物 `composeApp/build/outputs/apk/debug/composeApp-debug.apk`，`aapt2 dump badging` 校验包名/版本/权限/应用名均正确
- [ ] 真机安装验证：当前开发机未连接设备，`adb devices` 为空
