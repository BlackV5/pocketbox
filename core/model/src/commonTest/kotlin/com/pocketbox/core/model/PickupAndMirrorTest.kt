package com.pocketbox.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 快递房序号与镜像源前缀的纯函数校验。 */
class PickupAndMirrorTest {

    @Test
    fun stationBadge_circledWithinTwenty() {
        assertEquals("①", station(1).badge)
        assertEquals("⑳", station(20).badge)
    }

    @Test
    fun stationBadge_fallsBackToDigits() {
        assertEquals("21", station(21).badge)
        assertEquals("0", station(0).badge)
    }

    private fun station(number: Int) = Station(
        id = number.toLong(),
        number = number,
        name = "${number}号快递房",
        keywords = listOf("${number}号快递房"),
    )

    @Test
    fun mirror_presetsContainRequiredThree() {
        val ids = Mirrors.presets.map { it.id }
        assertTrue("ghfast" in ids, "缺少 GHFast 预设")
        assertTrue("ghproxy" in ids, "缺少 GH-Proxy 预设")
        assertTrue("hiwiki" in ids, "缺少 HiWiki 预设")
        assertTrue(Mirrors.DIRECT_ID in ids, "缺少直连选项")
    }

    @Test
    fun mirror_normalizeAddsTrailingSlash() {
        assertEquals("https://ghfast.top/", Mirrors.normalize(" https://ghfast.top "))
        assertEquals("", Mirrors.normalize("   "))
        assertEquals("", Mirrors.normalize(""))
    }

    @Test
    fun mirror_downloadUrlPrefixesOriginal() {
        val original = "https://github.com/o/r/releases/download/v1.0.0/app.apk"
        assertEquals(
            "https://ghfast.top/$original",
            Mirrors.downloadUrl("https://ghfast.top/", original),
        )
    }

    @Test
    fun mirror_directKeepsOriginal() {
        val original = "https://github.com/o/r/releases/download/v1.0.0/app.apk"
        assertEquals(original, Mirrors.downloadUrl("", original))
    }

    @Test
    fun mirror_doesNotDoublePrefix() {
        val already = "https://ghfast.top/https://github.com/o/r/app.apk"
        assertEquals(already, Mirrors.downloadUrl("https://ghfast.top/", already))
    }

    @Test
    fun mirror_validatesScheme() {
        assertTrue(Mirrors.isValid("https://ghfast.top/"))
        assertTrue(Mirrors.isValid(""))
        assertFalse(Mirrors.isValid("ghfast.top"))
        assertFalse(Mirrors.isValid("ftp://ghfast.top/"))
    }

    @Test
    fun settings_effectivePrefixFollowsPreset() {
        val base = AppSettings()
        val preset = base.copy(mirrorId = "ghfast")
        assertEquals("https://ghfast.top/", preset.effectiveMirrorPrefix)
        assertEquals("GHFast", preset.mirrorDisplayName)

        val custom = base.copy(mirrorId = Mirrors.CUSTOM_ID, customMirrorPrefix = "https://my.mirror/")
        assertEquals("https://my.mirror/", custom.effectiveMirrorPrefix)

        val overridden = preset.copy(mirrorPrefixOverride = "https://override.example/")
        assertEquals("https://override.example/", overridden.effectiveMirrorPrefix)
    }
}
