package com.pocketbox.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 金额解析与格式化的边界测试。
 * 记账应用最怕 0.1 + 0.2 这类浮点误差，所以金额一律走 Long 分，
 * 这里把「用户可能输错的所有形态」都钉死。
 */
class MoneyTest {

    @Test
    fun format_groupsThousands() {
        assertEquals("¥12,345.67", Money.format(1_234_567))
    }

    @Test
    fun format_negativeKeepsSignBeforeSymbol() {
        assertEquals("-¥1.00", Money.format(-100))
    }

    @Test
    fun format_withoutSymbolOrDecimals() {
        assertEquals("1,000.00", Money.format(100_000, withSymbol = false))
        assertEquals("¥1,000", Money.format(100_000, showDecimals = false))
    }

    @Test
    fun format_zeroPadFen() {
        assertEquals("¥1.05", Money.format(105))
        assertEquals("¥0.00", Money.format(0))
    }

    @Test
    fun plain_alwaysTwoDecimals() {
        assertEquals("12.30", Money.plain(1_230))
        assertEquals("-0.05", Money.plain(-5))
    }

    @Test
    fun compact_usesWanAboveTenThousand() {
        // 123456789 分 = 1,234,567.89 元 -> 123.45 万
        assertEquals("123.45万", Money.compact(123_456_789))
        // 正好一万元
        assertEquals("1万", Money.compact(1_000_000))
        // 不足一万仍显示带分组的元
        assertEquals("9,999", Money.compact(999_900))
    }

    @Test
    fun parse_integerAndDecimal() {
        assertEquals(0L, Money.parseToCents("0"))
        assertEquals(1_000L, Money.parseToCents("10"))
        assertEquals(1_050L, Money.parseToCents("10.5"))
        assertEquals(1_005L, Money.parseToCents("10.05"))
        assertEquals(5L, Money.parseToCents(".05"))
        assertEquals(1_234_500L, Money.parseToCents("12,345"))
    }

    @Test
    fun parse_trimsWhitespaceAndFullWidthComma() {
        assertEquals(1_234_500L, Money.parseToCents("  12，345  "))
    }

    @Test
    fun parse_rejectsIllegalInput() {
        assertNull(Money.parseToCents(""))
        assertNull(Money.parseToCents("   "))
        assertNull(Money.parseToCents("abc"))
        assertNull(Money.parseToCents("1.234"))
        assertNull(Money.parseToCents("-5"))
        assertNull(Money.parseToCents("1.2.3"))
    }

    @Test
    fun parse_rejectsAboveOneHundredMillionYuan() {
        // 一亿元 = 10_000_000_000 分
        assertEquals(10_000_000_000L, Money.parseToCents("100000000"))
        assertNull(Money.parseToCents("100000001"))
    }

    @Test
    fun parse_roundTripThroughPlain() {
        val samples = listOf(0L, 1L, 99L, 100L, 12_345L, 999_999_999L)
        for (cents in samples) {
            assertEquals(cents, Money.parseToCents(Money.plain(cents)), "round trip failed for $cents")
        }
    }

    @Test
    fun format_multiCharCurrencySymbol() {
        // 日元与人民币都用 ¥，设置里用 JP¥ 区分；多字符符号不能被截断或重复
        assertEquals("JP¥1,234.50", Money.format(123_450, "JP¥"))
        assertEquals("₩0.99", Money.format(99, "₩"))
        assertEquals("€8.00", Money.format(800, "€"))
    }
}
