package com.pocketbox.core.data.sms

import com.pocketbox.core.model.ParseOptions
import com.pocketbox.core.model.PickupSource
import com.pocketbox.core.model.Station

data class ParsedPickup(
    val stationId: Long,
    val stationName: String,
    val code: String,
    /** 位置：驿站是货架/格口，快递柜是「3号柜」。 */
    val shelf: String,
    val phoneTail: String,
    val note: String,
    val rawSms: String,
    val source: PickupSource = PickupSource.SMS,
) {
    /** 位置来自「N号柜」的，列表里当柜号展示。 */
    val isLocker: Boolean get() = shelf.endsWith("号柜")
}

/**
 * 本地短信/粘贴文本解析。全程在内存里做正则匹配，不联网、不上传。
 *
 * 识别规则由 [ParseOptions] 决定：每个快递公司的短信措辞都不一样，
 * 早期写死一套关键词时总有人「识别不出来」，现在关键词与字段开关都交给用户。
 */
object PickupSmsParser {

    /** 「取件码」「开箱码」……后跟分隔符 / 为 / 是，再跟一段字母数字。 */
    private fun codeRegex(options: ParseOptions): Regex? {
        val keywords = options.codeKeywords.map { Regex.escape(it) }
        if (keywords.isEmpty()) return null
        return Regex(
            "(?:${keywords.joinToString("|")})\\s*(?:[:：]|为|是)?\\s*([A-Za-z0-9][A-Za-z0-9\\-]{2,15})",
        )
    }

    private val dashCode = Regex("\\b\\d{1,2}-\\d{1,2}-\\d{3,6}\\b")
    private val looseCode = Regex("\\b[A-Za-z0-9]{1,3}-[A-Za-z0-9]{1,4}-[A-Za-z0-9]{2,6}\\b")
    private val shelfPattern = Regex("(?:货架|货位|格口|箱门|柜门)\\s*[:：]?\\s*([A-Za-z0-9\\-]{1,10})")

    /** 「3号柜」「8号快递柜」「2号箱柜」。 */
    private val lockerPattern = Regex("(\\d{1,3})\\s*号\\s*(?:快递)?柜")
    /** 「柜机号：3」「柜号：3」这类带冒号的写法。 */
    private val lockerLabeled = Regex("柜(?:机)?\\s*(?:编号|号码|号)?\\s*[:：]\\s*(\\d{1,3})")

    private val stationInline = Regex("(\\d{1,2})\\s*号\\s*(?:快递房|房|驿站|柜|库)")
    private val phoneTail = Regex("尾号\\s*[:：]?\\s*(\\d{4})")

    fun parse(
        rawText: String,
        stations: List<Station>,
        options: ParseOptions = ParseOptions(),
    ): List<ParsedPickup> {
        val text = rawText.trim()
        if (text.isEmpty()) return emptyList()

        val station = if (options.autoStation) matchStation(text, stations) else null
        val locker = if (options.detectLocker) lockerLabel(text) else ""
        val shelf = if (options.detectShelf) {
            shelfPattern.find(text)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        } else {
            ""
        }
        val tail = if (options.detectPhoneTail) {
            phoneTail.find(text)?.groupValues?.getOrNull(1).orEmpty()
        } else {
            ""
        }
        val codes = extractCodes(text, options)
        if (codes.isEmpty()) return emptyList()
        return codes.map { code ->
            ParsedPickup(
                stationId = station?.id ?: 0L,
                stationName = station?.name ?: "未归类",
                code = code,
                // 柜号优先：快递柜场景里「货架」不存在，柜号才是位置
                shelf = locker.ifEmpty { shelf.ifEmpty { shelfFromCode(code) } },
                phoneTail = tail,
                note = buildNote(text, options.noteLength),
                rawSms = text,
            )
        }
    }

    /** 把柜号写法归一成「N号柜」。 */
    private fun lockerLabel(text: String): String {
        val number = lockerPattern.find(text)?.groupValues?.getOrNull(1)
            ?: lockerLabeled.find(text)?.groupValues?.getOrNull(1)
            ?: return ""
        return "${number.toInt()}号柜"
    }

    /** 单条粘贴文本里可能包含多个取件码（一信多码），按出现顺序去重。 */
    private fun extractCodes(text: String, options: ParseOptions): List<String> {
        val found = mutableListOf<String>()
        codeRegex(options)?.findAll(text)?.forEach { match ->
            val code = match.groupValues[1].trim().trimEnd('.', ',', '，', '。', ';', '；')
            if (code.length >= 3) found += code
        }
        // 没有命中关键词时才走「看形状」的兜底，避免把订单号、快递单号也抓进来
        if (found.isEmpty() && options.fallbackCode) {
            dashCode.findAll(text).forEach { found += it.value }
        }
        if (found.isEmpty() && options.fallbackCode) {
            looseCode.findAll(text).forEach { found += it.value }
        }
        return found.distinct()
    }

    private fun shelfFromCode(code: String): String {
        val parts = code.split("-")
        return if (parts.size >= 3) parts.take(2).joinToString("-") else ""
    }

    private fun matchStation(text: String, stations: List<Station>): Station? {
        stations.firstOrNull { station ->
            station.keywords.any { it.isNotBlank() && text.contains(it, ignoreCase = true) }
        }?.let { return it }
        val number = stationInline.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        return stations.firstOrNull { it.number == number }
    }

    /** 备注只保留有信息量的一段，避免把整条长短信塞进列表。 */
    private fun buildNote(text: String, limit: Int): String {
        val compact = text.replace(Regex("[【】\\[\\]]"), " ").replace(Regex("\\s+"), " ").trim()
        return if (compact.length <= limit) compact else compact.take((limit - 2).coerceAtLeast(1)) + "…"
    }
}
