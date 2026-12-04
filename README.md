# 工具盒 pocketbox

[![Android CI](https://github.com/YOUR_GITHUB_USER/pocketbox/actions/workflows/android.yml/badge.svg)](https://github.com/YOUR_GITHUB_USER/pocketbox/actions/workflows/android.yml)

一个**完全本地运行**的 Android 应用：记账 + 取件码 + 工时。
无后端、无账号、无遥测；除「检查更新」与你自己触发的 WebDAV 备份外不联网。

Kotlin Multiplatform + Compose Multiplatform，UI 基于 [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)（HyperOS 风格组件库，不依赖 Material），`core/designsystem` 在其上做了一层主题与业务组件适配。当前只构建 Android 目标，minSdk 26。

## 功能

四个页面由 Pager 承载，**点导航和左右滑动共用同一个状态源**；设置里可以指定冷启动后直接进入哪一页。

**记账** —— 支出 / 收入 / 转账，多级分类，账户余额随账目自动增减与冲销；月度看板（预算环形进度、分类占比、6 个月趋势）；按天分组的流水；自绘数字键盘，金额读数钉在键盘上沿不动。

**取件码** —— 驿站代收（取件码 + 货架）与快递柜（取件码 + 柜号）两类；粘贴短信或读剪贴板后本地正则解析，识别取件码、货架/柜号、手机尾号并归入对应快递房；货架号**自然升序**（`A-2` 在 `A-10` 前）；批量管理、已取撤销、历史包裹按保留期清理。解析规则可在设置里逐项开关并现场预览。

**工时** —— 直接填时薪、点工作时长（1/2/4/8/10/12 小时或自定义），一键记一笔并当场看到金额；收入 = `时长 ÷ 60 × 时薪`，每笔保存**当时的时薪快照**，改默认值不影响历史；按月汇总出勤天数、总工时、预计收入，列表按天分组。工时收入只做估算，不自动写进账本。

**设置** —— 主题与强调色、导航栏位置（顶/底）、启动页面、货币符号、默认时薪、取件码识别规则、软件更新（镜像源可换）、数据导出与 WebDAV 备份、关于与开源致谢。

## 构建

| 组件 | 版本 |
| --- | --- |
| JDK | 21（AGP 8.13 不支持 JDK 25） |
| Gradle | 8.14.3 |
| AGP / Kotlin | 8.13.0 / 2.3.21 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |

`local.properties` 里写 `sdk.dir`，然后：

```bash
./gradlew :core:model:testDebugUnitTest :core:data:testDebugUnitTest   # 单测
./gradlew :composeApp:assembleRelease                                  # 装机包（复用 debug 签名，可覆盖安装）
```

release 开 R8 与资源压缩，产物约 1.4 MB；debug 约 9.6 MB，`debuggable` 进程在 ART 上会关掉大量优化，**测流畅度请只用 release**。

CI 见 [`.github/workflows/android.yml`](.github/workflows/android.yml)：跑单测 → 打包 → 上传 APK 产物；打 tag 时自动建 Release。把上面的 badge 与仓库地址里的 `YOUR_GITHUB_USER` 换成你自己的账号即可。

> **本机特例**：这台开发机装了按后缀加密的 DLP 代理，`.xml` 落盘即密文，`aapt2` 读到密文会报 `not well-formed`。为此仓库里有一个 aapt2 外壳（`tools/aapt2-launder/`）与包装脚本 `tools/build-apk.sh`，原理与坑见 [该目录的 README](tools/aapt2-launder/README.md)。正常环境或 CI **不需要**它，直接 `./gradlew` 即可。

## 数据

- 单库单文件 `pocketbox.db`（SQLite / SQLDelight），金额一律 **Long 分**，杜绝浮点误差；设置项存 SharedPreferences。
- 导出的备份是结构化 JSON（`schema = 2`），按范围只写选中那一段：全部 = 设置 + 账户/分类/账目 + 快递房/包裹 + 工时。
- **恢复是替换而非合并**，且只替换文件里实际存在的段 —— 拿「仅取件码」的备份恢复不会清空账本。覆盖前自动另存 `pocketbox-before-restore-日期.json`。
- WebDAV 密码只存本机，**不写进备份文件**。

细节见 [docs/architecture.md](docs/architecture.md) · [docs/data-model.md](docs/data-model.md) · [docs/design-system.md](docs/design-system.md)。

## 目录

```
core/model         纯 Kotlin 模型与纯函数（可直接单测）
core/data          SQLDelight schema、四个仓储、解析/汇总/备份/WebDAV/更新检查
core/designsystem  Miuix 之上的主题与业务组件层
composeApp         装配层：AppState 单一状态容器、四个页面、各类面板
docs/ tools/       设计文档；本机构建用的 aapt2 外壳
```

## 许可

MIT，见 [LICENSE](LICENSE)。
