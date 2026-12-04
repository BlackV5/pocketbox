package com.pocketbox.core.model

/** 主导航栏位置。用户要求在设置页可切换。 */
enum class NavPosition { TOP, BOTTOM }

/**
 * 启动后默认停留的页面。
 * id 与界面层的 AppTab 一一对应，模型层不反向依赖界面。
 */
enum class StartPage(val id: String, val label: String) {
    LEDGER("ledger", "记账"),
    PICKUP("pickup", "取件码"),
    WORK("work", "工时"),
    SETTINGS("settings", "设置"),
    ;

    companion object {
        fun of(id: String): StartPage = entries.firstOrNull { it.id == id } ?: LEDGER
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

/**
 * 液态玻璃材质的开关。
 *
 * 小米 HyperOS 3 的系统界面默认就是这种「半透明 + 顶部高光 + 边缘折射」的材质，
 * 所以 AUTO 在小米设备上直接开启，其它机型保持原来的不透明卡片 —— 玻璃在没有
 * 底色的页面上只会显得发灰，不如不开。
 */
enum class GlassMode(val label: String) {
    AUTO("自动"),
    ON("开启"),
    OFF("关闭"),
}

/**
 * GitHub 下载镜像。约定与主流加速站一致：把原始链接整段拼在前缀之后。
 * 例：https://ghfast.top/https://github.com/o/r/releases/download/v1/app.apk
 */
data class MirrorPreset(
    val id: String,
    val name: String,
    val prefix: String,
    val note: String,
)

object Mirrors {

    const val CUSTOM_ID = "custom"
    const val DIRECT_ID = "direct"

    val presets: List<MirrorPreset> = listOf(
        MirrorPreset(
            id = "ghfast",
            name = "GHFast",
            prefix = "https://ghfast.top/",
            note = "国内多数网络可直连，Release 与 raw 均可加速",
        ),
        MirrorPreset(
            id = "ghproxy",
            name = "GH-Proxy",
            prefix = "https://gh-proxy.com/",
            note = "老牌前缀代理，支持 Releases / archive / git clone",
        ),
        MirrorPreset(
            id = "hiwiki",
            name = "HiWiki",
            prefix = "https://gh-proxy.hiwiki.com/",
            note = "地址可能随维护方调整，可切到「自定义」填写当前可用前缀",
        ),
        MirrorPreset(
            id = DIRECT_ID,
            name = "直连 GitHub",
            prefix = "",
            note = "不使用镜像，仅在网络可直连 GitHub 时使用",
        ),
    )

    fun presetOf(id: String): MirrorPreset =
        presets.firstOrNull { it.id == id } ?: presets.first()

    /**
     * 计算最终下载地址。
     * @param prefix 已生效的前缀（可能是预设，也可能是用户覆盖值）
     */
    fun downloadUrl(prefix: String, originalUrl: String): String {
        val normalized = normalize(prefix)
        if (normalized.isEmpty()) return originalUrl
        if (originalUrl.startsWith(normalized)) return originalUrl
        return normalized + originalUrl
    }

    /** 统一补尾斜杠并去掉首尾空白。 */
    fun normalize(prefix: String): String {
        val trimmed = prefix.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun isValid(prefix: String): Boolean {
        val trimmed = prefix.trim()
        if (trimmed.isEmpty()) return true // 空 = 直连
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false
        return trimmed.length > "https://".length
    }
}

data class AppSettings(
    val navPosition: NavPosition = NavPosition.BOTTOM,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentId: String = "blue",
    /** 液态玻璃材质：自动（小米设备开启）/ 开启 / 关闭。 */
    val glassMode: GlassMode = GlassMode.AUTO,
    /** 冷启动后直接落在哪一页。 */
    val startPage: String = StartPage.LEDGER.id,
    val currencySymbol: String = "¥",
    val monthlyBudgetCents: Long = 0L,
    val pickupRetentionDays: Int = 30,
    /** 小时工记账的默认时薪，新建班次时作为初始值。 */
    val hourlyRateCents: Long = 0L,
    val mirrorId: String = "ghfast",
    val customMirrorPrefix: String = "",
    /** 非空时覆盖预设前缀，用于镜像地址临时失效时的手动修正。 */
    val mirrorPrefixOverride: String = "",
    val autoCheckUpdate: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val lastUpdateCheckAt: Long = 0L,
    // ---------- WebDAV 备份 ----------
    /** 服务器地址，例如 https://dav.example.com/dav/。为空表示未配置。 */
    val webdavUrl: String = "",
    val webdavUser: String = "",
    /** 只存在本机偏好里，不写入导出的备份文件。 */
    val webdavPassword: String = "",
    /** 云端文件路径（相对服务器地址），默认 pocketbox/backup.json。 */
    val webdavPath: String = DEFAULT_WEBDAV_PATH,
    // ---------- 取件码识别规则 ----------
    val parse: ParseOptions = ParseOptions(),
) {
    val preset: MirrorPreset get() = Mirrors.presetOf(mirrorId)

    val startTab: StartPage get() = StartPage.of(startPage)

    /** [isHyperOs] 由平台层给出（识别小米 / HyperOS），自动模式下据此决定是否开玻璃。 */
    fun glassEnabled(isHyperOs: Boolean): Boolean = when (glassMode) {
        GlassMode.AUTO -> isHyperOs
        GlassMode.ON -> true
        GlassMode.OFF -> false
    }

    val webdavConfigured: Boolean get() = webdavUrl.isNotBlank()

    /** 设置页里显示的简短地址，去掉协议头省空间。 */
    val webdavDisplay: String
        get() = if (webdavUrl.isBlank()) {
            "未配置"
        } else {
            webdavUrl.removePrefix("https://").removePrefix("http://").trimEnd('/')
        }

    /** 当前真正参与拼接的前缀。 */
    val effectiveMirrorPrefix: String
        get() = when {
            mirrorPrefixOverride.isNotBlank() -> mirrorPrefixOverride
            mirrorId == Mirrors.CUSTOM_ID -> customMirrorPrefix
            else -> preset.prefix
        }

    val mirrorDisplayName: String
        get() = when {
            mirrorId == Mirrors.CUSTOM_ID -> "自定义"
            mirrorPrefixOverride.isNotBlank() -> "${preset.name}（已修正）"
            else -> preset.name
        }

    companion object {
        const val DEFAULT_WEBDAV_PATH = "pocketbox/backup.json"
    }
}
