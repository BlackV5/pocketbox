package com.pocketbox.core.data.update

import com.pocketbox.core.data.platform.Platform
import com.pocketbox.core.model.Mirrors
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class GitHubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0L,
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

/** 一条可用于展示与下载的版本信息。 */
data class ReleaseInfo(
    val version: String,
    val tagName: String,
    val notes: String,
    val pageUrl: String,
    val publishedAt: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
) {
    /** 真正用于下载的地址：由设置页选择的镜像前缀拼接得到。 */
    fun downloadUrl(prefix: String): String = Mirrors.downloadUrl(prefix, apkUrl)
}

sealed interface UpdateStatus {
    data class Available(val info: ReleaseInfo, val currentVersion: String) : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

/**
 * 更新检查只做两件事：读 GitHub Releases，算出镜像下载地址。
 * 没有自建后端，也没有遥测；不检查更新时应用完全不联网。
 */
class UpdateService(
    private val platform: Platform,
    private val repoOwner: String,
    private val repoName: String,
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun check(currentVersion: String): UpdateStatus {
        val url = "https://api.github.com/repos/$repoOwner/$repoName/releases?per_page=10"
        val body = try {
            platform.httpGet(url)
        } catch (t: Throwable) {
            // 把 HTTP 状态码翻译成人话：以前统一显示 "HTTP 404"，看不出是仓库地址写错了
            val raw = t.message.orEmpty()
            val friendly = when {
                "HTTP 404" in raw -> "仓库地址不可访问（404），检查 owner / repo 是否写对"
                "HTTP 403" in raw -> "GitHub 拒绝访问（403），多半是接口限流，过几分钟再试"
                "HTTP 401" in raw -> "仓库不可访问（401）"
                raw.isBlank() -> "网络请求失败"
                else -> raw
            }
            return UpdateStatus.Failed(friendly)
        }
        val releases = try {
            json.decodeFromString<List<GitHubRelease>>(body)
        } catch (t: Throwable) {
            return UpdateStatus.Failed("版本信息解析失败")
        }
        val release = releases.firstOrNull { !it.draft && !it.prerelease } ?: return UpdateStatus.Failed("仓库还没有正式版本")
        val info = release.toReleaseInfo() ?: return UpdateStatus.Failed("该版本没有可下载的 APK")
        return if (compareVersion(info.version, currentVersion) > 0) {
            UpdateStatus.Available(info, currentVersion)
        } else {
            UpdateStatus.UpToDate
        }
    }

    suspend fun download(info: ReleaseInfo, prefix: String): ByteArray =
        platform.httpGetBytes(info.downloadUrl(prefix), timeoutMillis = 60_000)

    private fun GitHubRelease.toReleaseInfo(): ReleaseInfo? {
        val apk = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) } ?: return null
        return ReleaseInfo(
            version = tagName.removePrefix("v").removePrefix("V"),
            tagName = tagName,
            notes = body.trim(),
            pageUrl = htmlUrl,
            publishedAt = publishedAt,
            apkName = apk.name,
            apkUrl = apk.downloadUrl,
            apkSize = apk.size,
        )
    }
}

/** 语义化版本比较，容忍 v 前缀与非数字后缀（1.2.3-beta 视为 1.2.3）。 */
fun compareVersion(a: String, b: String): Int {
    val left = parseVersion(a)
    val right = parseVersion(b)
    val size = maxOf(left.size, right.size)
    for (index in 0 until size) {
        val l = left.getOrElse(index) { 0 }
        val r = right.getOrElse(index) { 0 }
        if (l != r) return l.compareTo(r)
    }
    return 0
}

private fun parseVersion(raw: String): List<Int> {
    val cleaned = raw.trim().removePrefix("v").removePrefix("V")
    val numeric = cleaned.takeWhile { it.isDigit() || it == '.' }
    return numeric.split('.').mapNotNull { it.toIntOrNull() }
}
