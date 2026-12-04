package com.pocketbox.app.ui.settings

import androidx.compose.runtime.Immutable

/** 一条第三方条目：依赖、参考项目、设计参考都用它描述。 */
@Immutable
data class CreditEntry(
    val name: String,
    /** 版本号或用途，直接跟在许可后面显示在副标题里。 */
    val detail: String,
    val license: String,
    val url: String?,
)

@Immutable
data class ChangelogEntry(
    val version: String,
    val date: String,
    val summary: String,
    val items: List<String>,
)

/**
 * 「关于」页里的第三方清单。
 *
 * 这里只列真实进入 APK 的依赖（见 gradle/libs.versions.toml），
 * 以及启发了信息架构 / 交互 / 视觉的参考项目；参考项目没有复制任何源码，
 * verifin 是 GPL-3.0，复制代码会把本项目也拖进 GPL，所以只借鉴结构。
 */
object Credits {

    val dependencies: List<CreditEntry> = listOf(
        CreditEntry(
            name = "Kotlin",
            detail = "2.3.21 · 语言与编译器",
            license = "Apache-2.0",
            url = "https://kotlinlang.org",
        ),
        CreditEntry(
            name = "Compose Multiplatform",
            detail = "1.11.0 · 界面与动画运行时",
            license = "Apache-2.0",
            url = "https://www.jetbrains.com/compose-multiplatform/",
        ),
        CreditEntry(
            name = "Miuix",
            detail = "0.9.1 · HyperOS 风格组件与配色",
            license = "Apache-2.0",
            url = "https://github.com/miuix-kotlin-multiplatform/miuix",
        ),
        CreditEntry(
            name = "Haze",
            detail = "1.7.2 · 液态玻璃的背景模糊",
            license = "Apache-2.0",
            url = "https://github.com/chrisbanes/haze",
        ),
        CreditEntry(
            name = "KotlinX Coroutines",
            detail = "1.11.0 · 协程与异步任务",
            license = "Apache-2.0",
            url = "https://github.com/Kotlin/kotlinx.coroutines",
        ),
        CreditEntry(
            name = "KotlinX DateTime",
            detail = "0.6.2 · 日期与月份计算",
            license = "Apache-2.0",
            url = "https://github.com/Kotlin/kotlinx-datetime",
        ),
        CreditEntry(
            name = "KotlinX Serialization",
            detail = "1.13.0 · 备份 JSON 编解码",
            license = "Apache-2.0",
            url = "https://github.com/Kotlin/kotlinx.serialization",
        ),
        CreditEntry(
            name = "SQLDelight",
            detail = "2.4.1 · SQLite 类型安全查询",
            license = "Apache-2.0",
            url = "https://github.com/sqldelight/sqldelight",
        ),
        CreditEntry(
            name = "AndroidX Activity",
            detail = "1.10.1 · 组件宿主与 edge-to-edge",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack/androidx/releases/activity",
        ),
        CreditEntry(
            name = "AndroidX Core",
            detail = "1.16.0 · 系统栏与窗口兼容",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack/androidx/releases/core",
        ),
        CreditEntry(
            name = "SQLite",
            detail = "Android 系统内置 · 数据库引擎",
            license = "Public Domain",
            url = "https://www.sqlite.org/copyright.html",
        ),
    )

    val references: List<CreditEntry> = listOf(
        CreditEntry(
            name = "pickupcode",
            detail = "取件码的信息架构：快递房归类 / 货架自然排序 / 批量管理 / 撤销 / 历史包裹",
            license = "MIT",
            url = "https://github.com/MashiroJKB/pickupcode",
        ),
        CreditEntry(
            name = "verifin",
            detail = "记账的信息架构：支出 / 收入 / 转账 / 多级分类 / 账户余额 / 预算 / 统计",
            license = "GPL-3.0-or-later",
            url = "https://github.com/LumiDesk/verifin",
        ),
        CreditEntry(
            name = "HyperOS / Miuix 设计语言",
            detail = "视觉基线：折叠大标题 / 卡片列表 / 分段控件 / 悬浮导航 / 弹簧按压",
            license = "设计参考",
            url = null,
        ),
    )

    const val REFERENCE_NOTE =
        "两个参考项目只借鉴信息架构与交互流程，没有复制任何源码。verifin 采用 GPL-3.0，" +
            "若复制其代码会把本项目一并纳入 GPL；界面按 Miuix（HyperOS 风格）的组件规范重做，" +
            "未复制其源码之外的资源。"
}

/**
 * 更新日志。发版时在列表最前面追加一条，并把 composeApp/build.gradle.kts 的
 * versionName / versionCode 一起改掉，设置页与更新检查都读同一份版本号。
 *
 * 写法约定：每版最多三条，只写「用户能感知到的变化」，内部重构不进这里。
 */
object Changelog {

    val entries: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "1.9.0",
            date = "2026-12-04",
            summary = "玻璃换成真实背景模糊，签名固定，项目主页归到更新",
            items = listOf(
                "液态玻璃：接入 Haze，导航条、对话框、半屏面板不再只是半透明，而是真正模糊背后的列表（Android 12 以下自动降级为半透明）",
                "签名：release 改用仓库里那把固定钥匙，本机与 CI 出的包指纹一致，覆盖安装不再报「签名不同」",
                "设置：项目主页移到「软件更新」栏，和检查更新、下载镜像放在一起",
            ),
        ),
        ChangelogEntry(
            version = "1.8.0",
            date = "2026-12-04",
            summary = "液态玻璃材质、修好检查更新、快递房可多选",
            items = listOf(
                "外观：新增液态玻璃材质（自动/开启/关闭），HyperOS 设备默认开启，导航栏与对话框变为半透明玻璃",
                "设置：修好「检查更新」一直报失败的问题，并让「启动时自动检查」真正生效；关于页新增「项目主页」入口",
                "快递房：长按任意一行进入多选，可全选后批量删除；工时当天明细里每条记录可一键删除",
            ),
        ),
        ChangelogEntry(
            version = "1.7.0",
            date = "2026-12-04",
            summary = "工时页换成整月日历，一屏看得完",
            items = listOf(
                "工时：时长选项与日期选项各压成一行，金额和「记一笔」并排，整月日历能在首屏露出",
                "工时：日历每格显示当天的金额或工时，右上角可切换；点某一天看当天明细，也能在那天补一笔",
                "工时：记在哪天除今天/昨天/前天，新增任意日期选择（月历面板）",
            ),
        ),
        ChangelogEntry(
            version = "1.6.0",
            date = "2026-12-04",
            summary = "工时页改成选时薪、选时长，一下记一笔",
            items = listOf(
                "工时：去掉上下班打卡，主界面直接填时薪、点工作时长（1/2/4/8/10/12 小时或自定义），一键记一笔并当场看到金额",
                "工时：改时薪会同时存成默认值；编辑面板按「日期 + 开工时刻 + 时长」填写，跨夜班次自动按次日计算",
                "移除秒表与下班结算，长列表只保留每笔的时段、时长、时薪与金额",
            ),
        ),
        ChangelogEntry(
            version = "1.5.0",
            date = "2026-12-03",
            summary = "新增工时记账、WebDAV 备份，识别规则可调",
            items = listOf(
                "新增「工时」页，按时薪估算收入，每笔保存当时的时薪，改默认值不动历史",
                "设置：可指定冷启动后直接进入的页面；导出改为先生成 JSON 再问「打开 / 分享 / 复制」",
                "设置：新增 WebDAV 备份，上传或下载全部数据；密码不写进文件，覆盖前自动另存一份",
            ),
        ),
        ChangelogEntry(
            version = "1.4.0",
            date = "2026-12-03",
            summary = "记一笔看得见金额，取件码支持快递柜",
            items = listOf(
                "记一笔：金额读数与数字键盘钉在面板底部相邻处，按键时金额不会被滚出屏幕",
                "取件码：新增「快递柜」类型，可读出「3号柜」「柜机号：3」与 8 位开箱码，并支持一键读剪贴板",
                "设置：导出可选「全部 / 仅记账 / 仅取件码」，主题与导航的分段控件改为实底强调色",
            ),
        ),
        ChangelogEntry(
            version = "1.3.0",
            date = "2026-12-03",
            summary = "去掉顶部横条，更新入口合一，换新图标",
            items = listOf(
                "删掉滚动时浮出的顶部标题栏，只保留列表顶部的大标题；批量选择的全选移到标题右侧",
                "设置里的「软件更新」与「关于」合并为一组：当前版本 / 检查更新 / 更新日志 / 下载镜像",
                "应用图标改为黑底白色工具箱，同步更新单色主题图标；补上日间主题定义",
            ),
        ),
        ChangelogEntry(
            version = "1.2.0",
            date = "2026-12-03",
            summary = "界面改用 Miuix，安装包明显变小",
            items = listOf(
                "整界面改为 Miuix（HyperOS 风格），卡片、列表行、开关、按钮、输入框全部换成上游组件",
                "release 打开 R8 代码与资源压缩，只保留 ARM 两种 ABI",
                "应用名改为「工具盒」（包名仍为 com.pocketbox.app，可直接覆盖安装）",
            ),
        ),
        ChangelogEntry(
            version = "1.1.0",
            date = "2026-12-03",
            summary = "交互打磨、主题修正与关于页",
            items = listOf(
                "三个页面支持左右滑动切换；提供 release 变体，帧率不再受调试进程影响",
                "窗口钉在屏幕最高刷新率，修掉切深色后系统栏与窗口的错色、按钮按压残留白框",
                "「关于」改为一页式：检查更新、更新日志、开源依赖与参考项目许可",
            ),
        ),
        ChangelogEntry(
            version = "1.0.0",
            date = "2026-12-02",
            summary = "首个版本：纯本地记账 + 取件码",
            items = listOf(
                "记账：支出 / 收入 / 转账，多级分类、账户余额联动、预算进度、分类统计与 6 个月趋势",
                "取件码：快递房归类、货架号自然升序、批量管理、误操作撤销、历史包裹恢复",
                "数据全部保存在本机 SQLite，支持 JSON 导出；更新检查支持 GitHub 镜像前缀",
            ),
        ),
    )
}
