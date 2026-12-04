package com.pocketbox.core.data.platform

import app.cash.sqldelight.db.SqlDriver

/** 键值存储：设置项数量少、结构简单，不值得为它开一张表。 */
interface SettingsStore {
    fun getString(key: String, default: String): String
    fun putString(key: String, value: String)
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getLong(key: String, default: Long): Long
    fun putLong(key: String, value: Long)
    fun getInt(key: String, default: Int): Int
    fun putInt(key: String, value: Int)
    fun remove(key: String)
    fun clear()
}

/** 一次 HTTP 往返的结果。WebDAV 需要区分 401 / 404 / 409 这些状态码，所以把码原样带回来。 */
data class HttpResponse(val code: Int, val body: String) {
    val ok: Boolean get() = code in 200..299
}

/**
 * 平台能力边界。业务代码只依赖这个接口，
 * 因此 Android / 桌面两端共享全部界面与数据逻辑。
 */
interface Platform {
    val osName: String
    val appVersion: String

    /** 厂商名（Android 上是 Build.MANUFACTURER），只用于外观自动适配与设置页展示。 */
    val deviceBrand: String get() = ""

    /**
     * 是否是澎湃 OS（HyperOS / MIUI）。液态玻璃的「自动」模式据此决定开不开：
     * 这类系统的窗口与控件本身就是玻璃质感，跟着走才不违和。
     */
    val isHyperOs: Boolean get() = false

    fun settingsStore(): SettingsStore

    /** 创建 SQLDelight 驱动；首次调用时由各自实现负责建库建表。 */
    fun driver(databaseName: String): SqlDriver

    suspend fun httpGet(url: String, timeoutMillis: Int = 15_000): String

    suspend fun httpGetBytes(url: String, timeoutMillis: Int = 60_000): ByteArray

    /**
     * 任意方法的 HTTP 请求（WebDAV 的 PUT / PROPFIND / MKCOL 都走这里）。
     * 非 2xx 不抛异常，交给调用方按状态码解释，错误信息更准确。
     */
    suspend fun httpExchange(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        contentType: String? = null,
        timeoutMillis: Int = 30_000,
    ): HttpResponse

    fun copyToClipboard(text: String)

    /** 读取剪贴板纯文本；读不到（空、无权限、非文本）返回空串。 */
    fun readClipboard(): String

    /** 只写出文件（不弹分享），返回给用户看的落地路径；失败返回 null。 */
    fun writeExportFile(fileName: String, content: String): String?

    /** 用系统「打开方式」打开已写出的文件（可另存到网盘 / 用编辑器查看）。 */
    fun openFile(path: String, mime: String = "application/json"): Boolean

    /** 调起系统分享面板，把已写出的文件发出去。 */
    fun shareFile(path: String, mime: String = "application/json"): Boolean

    /** 安装已下载到本地的 APK；桌面端返回 false。 */
    fun installApk(fileName: String, bytes: ByteArray): Boolean

    fun openUrl(url: String)
}

expect fun createPlatform(): Platform
