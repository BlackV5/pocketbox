package com.pocketbox.core.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 语义化版本比较：更新检查靠它判断「有没有新版本」。 */
class VersionCompareTest {

    @Test
    fun comparesPatchLevel() {
        assertTrue(compareVersion("1.0.0", "1.0.1") < 0)
        assertTrue(compareVersion("1.0.1", "1.0.0") > 0)
        assertEquals(0, compareVersion("1.0.1", "1.0.1"))
    }

    @Test
    fun comparesNumericNotLexicographic() {
        assertTrue(compareVersion("1.9.9", "1.10.0") < 0)
        assertTrue(compareVersion("2.0.0", "1.99.99") > 0)
    }

    @Test
    fun toleratesPrefixAndMissingSegments() {
        assertEquals(0, compareVersion("v1.2", "1.2.0"))
        assertEquals(0, compareVersion("V2", "2.0.0"))
        assertTrue(compareVersion("1.2", "1.2.1") < 0)
    }

    @Test
    fun ignoresPrereleaseSuffix() {
        // 1.3.0-beta 与 1.3.0 在纯数字比较下等价，预发布由发布通道另行控制
        assertEquals(0, compareVersion("1.3.0-beta", "1.3.0"))
    }

    @Test
    fun handlesEmptyInput() {
        assertEquals(0, compareVersion("", ""))
        assertTrue(compareVersion("", "0.0.1") < 0)
    }
}
