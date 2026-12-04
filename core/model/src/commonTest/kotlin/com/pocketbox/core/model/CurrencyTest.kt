package com.pocketbox.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 货币清单的约束：符号唯一、日元与人民币分开、未知符号不冒充其他币种。
 * 这些曾经都出过问题（同形 ¥ 列了两遍）。
 */
class CurrencyTest {

    @Test
    fun symbolsAreUnique() {
        val symbols = Currency.options.map { it.symbol }
        assertEquals(symbols.size, symbols.toSet().size, "货币符号不能重复：$symbols")
    }

    @Test
    fun includesJapaneseYenSeparately() {
        val symbols = Currency.options.map { it.symbol }
        assertTrue("¥" in symbols)
        assertTrue("JP¥" in symbols, "日元要和人民币区分开")
        assertEquals("人民币", Currency.nameOf("¥"))
        assertEquals("日元", Currency.nameOf("JP¥"))
    }

    @Test
    fun noFullWidthYen() {
        // 全角 ￥ 与半角 ¥ 视觉上几乎一致，同时出现就像「两个人民币」
        assertTrue(Currency.options.none { it.symbol == "￥" })
    }

    @Test
    fun unknownSymbolIsCustom() {
        assertEquals("自定义", Currency.nameOf("XYZ"))
    }

    @Test
    fun defaultIsRenminbi() {
        assertEquals("¥", Currency.default)
        assertEquals("人民币", Currency.nameOf(Currency.default))
    }

    @Test
    fun everySymbolFormatsWithoutLoss() {
        for (option in Currency.options) {
            assertEquals("${option.symbol}1.00", Money.format(100, option.symbol))
        }
    }
}
