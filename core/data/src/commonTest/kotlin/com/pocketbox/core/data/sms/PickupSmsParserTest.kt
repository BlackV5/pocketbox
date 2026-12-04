package com.pocketbox.core.data.sms

import com.pocketbox.core.model.ParseOptions
import com.pocketbox.core.model.Station
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 本地短信解析：只做正则匹配，不联网。 */
class PickupSmsParserTest {

    private val stations = listOf(
        Station(
            id = 1L,
            number = 1,
            name = "1号快递房",
            keywords = listOf("1号快递房", "1号房", "1号驿站", "1号柜"),
        ),
        Station(
            id = 2L,
            number = 2,
            name = "2号快递房",
            keywords = listOf("2号快递房", "2号房", "2号驿站", "2号柜"),
        ),
    )

    @Test
    fun parsesCodeShelfAndPhoneTail() {
        val sms = "【菜鸟】您的包裹已放至1号快递房，取件码 8-3-1024，货架 A-12，请凭尾号 1234 领取。"
        val result = PickupSmsParser.parse(sms, stations)
        assertEquals(1, result.size)
        val item = result.first()
        assertEquals(1L, item.stationId)
        assertEquals("1号快递房", item.stationName)
        assertEquals("8-3-1024", item.code)
        assertEquals("A-12", item.shelf)
        assertEquals("1234", item.phoneTail)
        assertTrue(item.note.isNotBlank())
        assertEquals(sms.trim(), item.rawSms)
    }

    @Test
    fun fallsBackToDashCodeWithoutKeyword() {
        val sms = "包裹已到2号快递房 5-1-201"
        val result = PickupSmsParser.parse(sms, stations)
        assertEquals(1, result.size)
        assertEquals("5-1-201", result.first().code)
        assertEquals(2L, result.first().stationId)
        // 没有「货架」关键词时，用取件码前两段作为货架提示
        assertEquals("5-1", result.first().shelf)
    }

    @Test
    fun handlesMultipleCodesInOneSms() {
        val sms = "您有2个包裹：取件码 8-3-1024，取件码 8-3-1025，均在某驿站。"
        val result = PickupSmsParser.parse(sms, stations)
        assertEquals(listOf("8-3-1024", "8-3-1025"), result.map { it.code })
    }

    @Test
    fun deduplicatesRepeatedCode() {
        val sms = "取件码 8-3-1024，再次提醒取件码 8-3-1024"
        val result = PickupSmsParser.parse(sms, stations)
        assertEquals(1, result.size)
    }

    @Test
    fun unmatchedStationBecomesUnclassified() {
        val sms = "您的包裹已到 9号快递房，取件码 8-3-1024"
        val result = PickupSmsParser.parse(sms, stations)
        assertEquals(1, result.size)
        assertEquals(0L, result.first().stationId)
        assertEquals("未归类", result.first().stationName)
    }

    @Test
    fun emptyOrCodelessTextReturnsEmpty() {
        assertTrue(PickupSmsParser.parse("", stations).isEmpty())
        assertTrue(PickupSmsParser.parse("   ", stations).isEmpty())
        assertTrue(PickupSmsParser.parse("今天天气不错，没有包裹", stations).isEmpty())
    }

    @Test
    fun noteIsTruncatedToKeepListCompact() {
        val sms = "取件码 8-3-1024 " + "请尽快前往驿站领取您的包裹并携带有效证件".repeat(4)
        val item = PickupSmsParser.parse(sms, stations).first()
        assertTrue(item.note.length <= 39, "备注应截断，实际长度 ${item.note.length}")
    }

    @Test
    fun parsesLockerNumberAndNumericCode() {
        val sms = "【丰巢】您的快件已存放至1号柜，取件码 12345678，请于 24 小时内取走。"
        val result = PickupSmsParser.parse(sms, stations)
        assertEquals(1, result.size)
        val item = result.first()
        assertEquals("12345678", item.code)
        assertEquals("1号柜", item.shelf)
        assertTrue(item.isLocker)
        assertEquals(1L, item.stationId)
    }

    @Test
    fun parsesLockerNumberFromLabeledText() {
        val sms = "您的包裹已到2号快递房智能柜，柜机号：3，取件码 87654321"
        val item = PickupSmsParser.parse(sms, stations).first()
        assertEquals("3号柜", item.shelf)
        assertEquals("87654321", item.code)
        assertEquals(2L, item.stationId)
    }

    @Test
    fun plainOrderNumberIsNotTreatedAsCode() {
        // 8 位纯数字只有在「取件码」这类关键词后面才算取件码，避免把订单号收进来
        assertTrue(PickupSmsParser.parse("订单号 12345678 已签收", stations).isEmpty())
    }

    // ---------- 可配置规则 ----------

    @Test
    fun usesUserKeywordsOnly() {
        val sms = "尊贵的客户，您的包裹密令为 K7-22，货架 C3。"
        val options = ParseOptions(codeKeywords = listOf("密令"))
        val result = PickupSmsParser.parse(sms, stations, options)
        assertEquals(1, result.size)
        assertEquals("K7-22", result.first().code)
        assertEquals("C3", result.first().shelf)
    }

    @Test
    fun defaultKeywordMissesWhenUserRemovedIt() {
        val sms = "您的包裹已到，取件码 8-3-1024。"
        // 关键词换成别的之后，就只剩「按形状」兜底；关掉兜底应该什么都识别不到
        val options = ParseOptions(codeKeywords = listOf("密令"), fallbackCode = false)
        assertTrue(PickupSmsParser.parse(sms, stations, options).isEmpty())
    }

    @Test
    fun lockerCanBeTurnedOff() {
        val sms = "取件码 12345678，请到 3号柜 领取。"
        val parsed = PickupSmsParser.parse(sms, stations)
        assertEquals("3号柜", parsed.first().shelf)

        val withoutLocker = PickupSmsParser.parse(
            sms,
            stations,
            ParseOptions(detectLocker = false),
        )
        assertEquals("", withoutLocker.first().shelf)
    }

    @Test
    fun phoneTailCanBeTurnedOff() {
        val sms = "取件码 8-3-1024，尾号 1234。"
        val options = ParseOptions(detectPhoneTail = false)
        assertEquals("", PickupSmsParser.parse(sms, stations, options).first().phoneTail)
    }

    @Test
    fun autoStationCanBeTurnedOff() {
        val sms = "包裹在 1号快递房，取件码 8-3-1024。"
        val options = ParseOptions(autoStation = false)
        val item = PickupSmsParser.parse(sms, stations, options).first()
        assertEquals(0L, item.stationId)
        assertEquals("未归类", item.stationName)
    }

    @Test
    fun customKeywordAcceptsFullWidthColonAndShi() {
        val sms1 = "取件码：8-3-1024"
        val sms2 = "取件码是 8-3-1024"
        assertEquals("8-3-1024", PickupSmsParser.parse(sms1, stations).first().code)
        assertEquals("8-3-1024", PickupSmsParser.parse(sms2, stations).first().code)
    }

    @Test
    fun noteLengthIsConfigurable() {
        val sms = "取件码 8-3-1024，" + "记得带上手机并尽快领取".repeat(6)
        val short = PickupSmsParser.parse(sms, stations, ParseOptions(noteLength = 20)).first().note
        val long = PickupSmsParser.parse(sms, stations, ParseOptions(noteLength = 60)).first().note
        assertTrue(short.length <= 20, "短备注应截断到 20，实际 ${short.length}")
        assertTrue(long.length > short.length)
    }
}
