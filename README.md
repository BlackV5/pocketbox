# 工具盒 pocketbox

[![Android CI](https://github.com/BlackV5/pocketbox/actions/workflows/android.yml/badge.svg)](https://github.com/BlackV5/pocketbox/actions/workflows/android.yml)

一个**完全本地运行**的 Android 应用：记账 + 取件码 + 工时。
无后端、无账号、无遥测；除「检查更新」与你自己触发的 WebDAV 备份外不联网。

Kotlin Multiplatform + Compose Multiplatform，UI 基于 [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix)（HyperOS 风格组件库，不依赖 Material），`core/designsystem` 在其上做了一层主题与业务组件适配。当前只构建 Android 目标，minSdk 26。

## 功能

四个页面由 Pager 承载，**点导航和左右滑动共用同一个状态源**；设置里可以指定冷启动后直接进入哪一页。

**记账** —— 支出 / 收入 / 转账，多级分类，账户余额随账目自动增减与冲销；月度看板（预算环形进度、分类占比、6 个月趋势）；按天分组的流水；自绘数字键盘，金额读数钉在键盘上沿不动。

**取件码** —— 驿站代收（取件码 + 货架）与快递柜（取件码 + 柜号）两类；粘贴短信或读剪贴板后本地正则解析，识别取件码、货架/柜号、手机尾号并归入对应快递房；货架号**自然升序**（`A-2` 在 `A-10` 前）；批量管理、已取撤销、历史包裹按保留期清理。解析规则可在设置里逐项开关并现场预览；快递房规则支持长按多选、批量删除。

**工时** —— 直接填时薪、点工作时长（1/2/4/8/10/12 小时或自定义），一键记一笔并当场看到金额；日期可选今天/昨天/前天或月历里任一天。收入 = `时长 ÷ 60 × 时薪`，每笔保存**当时的时薪快照**，改默认值不影响历史。下面是一整张月历，每格显示当天的**金额或工时**（右上角切换），点某天看明细、也能在那天补一笔。工时收入只做估算，不自动写进账本。

**设置** —— 主题、强调色与液态玻璃材质（自动 / 开启 / 关闭，HyperOS 设备自动开启；导航条、对话框、半屏面板用 [Haze](https://github.com/chrisbanes/haze) 做**真实背景模糊**，Android 12 以下自动退回半透明材质）、导航栏位置（顶/底）、启动页面、货币符号、默认时薪、取件码识别规则、软件更新（镜像源可换，项目主页入口也在这里）、数据导出与 WebDAV 备份、关于。

## 构建

| 组件 | 版本 |
| --- | --- |
| JDK | 21（AGP 8.13 不支持 JDK 25） |
| Gradle | 8.14.3 |
| AGP / Kotlin | 8.13.0 / 2.3.21 |
| compileSdk / targetSdk / minSdk | 37 / 36 / 26 |

`local.properties` 里写 `sdk.dir`，然后：

```bash
./gradlew :core:model:testDebugUnitTest :core:data:testDebugUnitTest   # 单测
./gradlew :composeApp:assembleRelease                                  # 装机包（固定签名，可覆盖安装）
```

release 开 R8 与资源压缩，产物约 1.5 MB；debug 约 9.6 MB，`debuggable` 进程在 ART 上会关掉大量优化，**测流畅度请只用 release**。

CI 见 [`.github/workflows/android.yml`](.github/workflows/android.yml)：跑单测 → 打包 → 按版本号命名产物（`pocketbox-v1.9.0.apk`）→ 上传；打 tag 时自动建 Release 并附上同名 APK。

### 签名

`keys/pocketbox.jks` **随仓库提交**，本机与 CI 都用它签 release，所以任何一处出的包都能覆盖另一处装的包。

这不是疏忽。以前 release 直接沿用 AGP 的 debug 签名，而 debug keystore 是「谁构建谁生成」的：本机一把、GitHub runner 每次跑作业又新生成一把，指纹不同，覆盖安装必然报「签名不同、无法安装」。自签名侧载应用没别的办法，只能把钥匙固定下来。

这把钥匙没有任何保密价值（`storePassword` / `keyPassword` 都写在 `composeApp/build.gradle.kts` 里，别名 `androiddebugkey`），它只负责「同一个应用的更新装得上」。**不要拿它签别的应用，也不要上架任何商店**；真要发布请换一把自己的钥匙，代价是老用户需要卸载重装一次（先导出备份）。

从旧的 debug 签名版本升上来时，如果仍提示签名冲突，说明机器上装的是另一把钥匙签的包：卸载一次再装即可，数据用「导出备份」→「导入」搬过去。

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
