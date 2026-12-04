package com.pocketbox.core.data.webdav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebDavAuthTest {

    @Test
    fun base64MatchesRfc4648() {
        assertEquals("", base64(""))
        assertEquals("Zg==", base64("f"))
        assertEquals("Zm8=", base64("fo"))
        assertEquals("Zm9v", base64("foo"))
        assertEquals("Zm9vYmFy", base64("foobar"))
        // 非 ASCII 口令按 UTF-8 编码
        assertEquals("5Y+j5Luk", base64("口令"))
    }

    @Test
    fun basicAuthJoinsUserAndPassword() {
        assertEquals("Basic dXNlcjpwYXNz", basicAuth("user", "pass"))
    }

    @Test
    fun fileUrlNormalizesSlashes() {
        val config = WebDavConfig(
            baseUrl = "https://dav.example.com/dav/",
            user = "",
            password = "",
            remotePath = "/pocketbox/backup.json",
        )
        assertEquals("https://dav.example.com/dav/pocketbox/backup.json", config.fileUrl)
        assertEquals("https://dav.example.com/dav/pocketbox", config.parentUrl)
    }

    @Test
    fun blankPathFallsBackToDefault() {
        val config = WebDavConfig("https://dav.example.com/dav", "", "", "   ")
        assertTrue(config.fileUrl.endsWith("/pocketbox/backup.json"))
    }

    @Test
    fun rejectsNonHttpAddress() {
        assertFalse(WebDavConfig("dav.example.com", "", "", "a.json").valid)
        assertFalse(WebDavConfig("https://", "", "", "a.json").valid)
        assertTrue(WebDavConfig("http://192.168.1.2:5005/dav", "", "", "a.json").valid)
    }
}
