package com.pocketbox.core.data.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.pocketbox.core.data.db.PocketBoxDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Android 侧需要在 Application/Activity 启动时注入 Context。
 * 放在这里而不是构造函数里，是为了让业务层用同一份 `createPlatform()`。
 */
object AndroidPlatformContext {
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
    }

    fun require(): Context = appContext ?: error("AndroidPlatformContext.install() 尚未调用")

    fun optional(): Context? = appContext
}

actual fun createPlatform(): Platform = AndroidPlatform(AndroidPlatformContext.require())

class AndroidPlatform(private val context: Context) : Platform {

    override val osName: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    override val deviceBrand: String = Build.MANUFACTURER.orEmpty()

    /**
     * HyperOS / MIUI 的判定：厂商标识是小米系的几个名字，且系统属性里带 MIUI 或 HyperOS 版本号。
     * 属性只能通过反射读，读不到就当不是 —— 判错的代价只是玻璃默认不开，用户可以手动打开。
     */
    override val isHyperOs: Boolean by lazy {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        val xiaomi = brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")
        xiaomi && (systemProp("ro.mi.os.version.name") != null ||
            systemProp("ro.miui.ui.version.name") != null)
    }

    private fun systemProp(key: String): String? = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        val get = clazz.getMethod("get", String::class.java)
        (get.invoke(null, key) as? String)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    override val appVersion: String by lazy {
        @Suppress("DEPRECATION")
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    override fun settingsStore(): SettingsStore =
        AndroidSettingsStore(context.getSharedPreferences("pocketbox.settings", Context.MODE_PRIVATE))

    override fun driver(databaseName: String): SqlDriver =
        AndroidSqliteDriver(PocketBoxDatabase.Schema, context, databaseName)

    override suspend fun httpGet(url: String, timeoutMillis: Int): String = withContext(Dispatchers.IO) {
        val connection = openConnection(url, timeoutMillis)
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun httpGetBytes(url: String, timeoutMillis: Int): ByteArray = withContext(Dispatchers.IO) {
        val connection = openConnection(url, timeoutMillis)
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun httpExchange(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        contentType: String?,
        timeoutMillis: Int,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val connection = openConnection(url, timeoutMillis)
        try {
            connection.requestMethod = method
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (contentType != null) connection.setRequestProperty("Content-Type", contentType)
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            HttpResponse(code, text)
        } finally {
            connection.disconnect()
        }
    }

    override fun copyToClipboard(text: String) {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        manager.setPrimaryClip(ClipData.newPlainText("PocketBox", text))
    }

    /**
     * 读取剪贴板：Android 10 起只允许前台应用读，这里由用户点「从剪贴板识别」触发，
     * 正好处在前台；读不到就返回空串，让界面提示「剪贴板里没有文本」。
     */
    override fun readClipboard(): String = runCatching {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = manager?.primaryClip
        if (clip == null) {
            ""
        } else {
            (0 until clip.itemCount)
                .mapNotNull { index -> clip.getItemAt(index).coerceToText(context)?.toString() }
                .joinToString("\n")
                .trim()
        }
    }.getOrDefault("")

    /**
     * 只写文件、不调起分享：导出后先问用户「打开还是分享」，
     * 选完了才由 [openFile] / [shareFile] 发起对应的 Intent。
     */
    override fun writeExportFile(fileName: String, content: String): String? = runCatching {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content)
        file.absolutePath
    }.getOrNull()

    override fun openFile(path: String, mime: String): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    override fun shareFile(path: String, mime: String): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享备份").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    override fun installApk(fileName: String, bytes: ByteArray): Boolean = runCatching {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    override fun openUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun openConnection(url: String, timeoutMillis: Int): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = timeoutMillis
        connection.readTimeout = timeoutMillis
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PocketBox/$appVersion")
        connection.setRequestProperty("Accept", "application/vnd.github+json, */*")
        return connection
    }
}

private class AndroidSettingsStore(
    private val preferences: android.content.SharedPreferences,
) : SettingsStore {

    override fun getString(key: String, default: String): String = preferences.getString(key, default) ?: default

    override fun putString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }

    override fun getBoolean(key: String, default: Boolean): Boolean = preferences.getBoolean(key, default)

    override fun putBoolean(key: String, value: Boolean) {
        preferences.edit().putBoolean(key, value).apply()
    }

    override fun getLong(key: String, default: Long): Long = preferences.getLong(key, default)

    override fun putLong(key: String, value: Long) {
        preferences.edit().putLong(key, value).apply()
    }

    override fun getInt(key: String, default: Int): Int = preferences.getInt(key, default)

    override fun putInt(key: String, value: Int) {
        preferences.edit().putInt(key, value).apply()
    }

    override fun remove(key: String) {
        preferences.edit().remove(key).apply()
    }

    override fun clear() {
        preferences.edit().clear().apply()
    }
}
