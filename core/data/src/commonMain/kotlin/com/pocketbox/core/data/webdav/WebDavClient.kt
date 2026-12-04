package com.pocketbox.core.data.webdav

import com.pocketbox.core.data.platform.Platform
import com.pocketbox.core.model.AppSettings

/** 一次 WebDAV 备份需要的全部信息。密码只存在本机偏好，不写进备份文件。 */
data class WebDavConfig(
    val baseUrl: String,
    val user: String,
    val password: String,
    val remotePath: String,
) {
    /** 完整文件地址：base + path，斜杠数量做归一，用户怎么填都不容易错。 */
    val fileUrl: String
        get() {
            val base = baseUrl.trim().trimEnd('/')
            val path = remotePath.trim().trimStart('/').ifEmpty { AppSettings.DEFAULT_WEBDAV_PATH }
            return "$base/$path"
        }

    val parentUrl: String get() = fileUrl.substringBeforeLast('/', missingDelimiterValue = fileUrl)

    val valid: Boolean
        get() {
            val url = baseUrl.trim()
            val isHttp = url.startsWith("http://") || url.startsWith("https://")
            return isHttp && url.length > "https://".length
        }
}

/**
 * 极简 WebDAV 客户端：只做「放一个文件上去 / 拿一个文件下来」。
 * 不引第三方库，是因为真正常用的只有 PUT / GET / PROPFIND / MKCOL 四个方法，
 * 自己拼 HttpURLConnection 比拉一个几十万行的 dav 库轻得多。
 */
class WebDavClient(private val platform: Platform) {

    suspend fun test(config: WebDavConfig): Result<Unit> = runCatching {
        require(config.valid) { "请先填写 http(s) 开头的服务器地址" }
        val parent = config.parentUrl
        val response = platform.httpExchange(
            method = "PROPFIND",
            url = parent,
            headers = headers(config) + mapOf("Depth" to "0"),
            timeoutMillis = 15_000,
        )
        when (response.code) {
            in 200..299 -> Unit
            // 目录还不存在，不代表连不上：真正上传时会先 MKCOL 建出来
            404 -> Unit
            401, 403 -> error("账号或密码被拒绝（HTTP ${response.code}）")
            405 -> error("服务器不接受 PROPFIND，请确认地址指向 WebDAV 目录")
            else -> error("服务器返回 HTTP ${response.code}")
        }
    }

    suspend fun upload(config: WebDavConfig, json: String): Result<Unit> = runCatching {
        require(config.valid) { "请先填写 http(s) 开头的服务器地址" }
        val first = put(config, json)
        if (first.ok) return@runCatching
        when (first.code) {
            401, 403 -> error("账号或密码被拒绝（HTTP ${first.code}）")
            409 -> {
                // 目录不存在：建一次父目录再重试
                mkcol(config.parentUrl, config)
                val second = put(config, json)
                if (second.ok) return@runCatching
                if (second.code == 409) error("云端目录不存在，请先在网盘里建好「${config.remotePath.substringBeforeLast('/', "")}」目录")
                error("上传失败（HTTP ${second.code}）")
            }
            else -> error("上传失败（HTTP ${first.code}）")
        }
    }

    suspend fun download(config: WebDavConfig): Result<String> = runCatching {
        require(config.valid) { "请先填写 http(s) 开头的服务器地址" }
        val response = platform.httpExchange(
            method = "GET",
            url = config.fileUrl,
            headers = headers(config),
            timeoutMillis = 30_000,
        )
        when {
            response.ok -> response.body
            response.code == 404 -> error("云端还没有备份文件")
            response.code == 401 || response.code == 403 -> error("账号或密码被拒绝（HTTP ${response.code}）")
            else -> error("下载失败（HTTP ${response.code}）")
        }
    }

    private suspend fun put(config: WebDavConfig, json: String) = platform.httpExchange(
        method = "PUT",
        url = config.fileUrl,
        headers = headers(config),
        body = json,
        contentType = "application/json; charset=utf-8",
        timeoutMillis = 45_000,
    )

    private suspend fun mkcol(url: String, config: WebDavConfig) {
        // 405 = 已存在，409 = 上一级还不存在；两种情况都不该让上传直接失败
        platform.httpExchange(
            method = "MKCOL",
            url = url,
            headers = headers(config),
            timeoutMillis = 15_000,
        )
    }

    private fun headers(config: WebDavConfig): Map<String, String> = buildMap {
        put("Accept", "*/*")
        if (config.user.isNotBlank()) {
            put("Authorization", basicAuth(config.user, config.password))
        }
    }
}

/** HTTP Basic 认证头。KMP 的公共代码里没有现成 Base64，这里手写一份（只处理 ASCII 口令）。 */
internal fun basicAuth(user: String, password: String): String =
    "Basic " + base64("$user:$password")

internal fun base64(raw: String): String {
    val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    val bytes = raw.encodeToByteArray()
    val out = StringBuilder((bytes.size + 2) / 3 * 4)
    var index = 0
    while (index < bytes.size) {
        val b0 = bytes[index].toInt() and 0xFF
        val b1 = if (index + 1 < bytes.size) bytes[index + 1].toInt() and 0xFF else -1
        val b2 = if (index + 2 < bytes.size) bytes[index + 2].toInt() and 0xFF else -1
        out.append(table[b0 shr 2])
        out.append(table[((b0 and 0x03) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
        out.append(if (b1 >= 0) table[((b1 and 0x0F) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)] else '=')
        out.append(if (b2 >= 0) table[b2 and 0x3F] else '=')
        index += 3
    }
    return out.toString()
}
