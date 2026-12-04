package com.pocketbox.core.model

/**
 * 金额统一以「分」为单位用 Long 存储，避免浮点误差。
 * 展示层负责加货币符号与分组；解析层只接受纯数字（可带小数点）。
 */
object Money {

    /** 1234567 -> "12,345.67"。分组符号固定为半角逗号，符合中文阅读习惯。 */
    fun format(
        cents: Long,
        symbol: String = "¥",
        withSymbol: Boolean = true,
        showDecimals: Boolean = true,
    ): String {
        val negative = cents < 0
        val abs = if (negative) -cents else cents
        val yuan = abs / 100
        val fen = (abs % 100).toInt()
        val builder = StringBuilder()
        if (negative) builder.append('-')
        if (withSymbol) builder.append(symbol)
        builder.append(groupDigits(yuan.toString()))
        if (showDecimals) {
            builder.append('.')
            builder.append(fen.toString().padStart(2, '0'))
        }
        return builder.toString()
    }

    /** 记账输入框用：不带符号，带两位小数。 */
    fun plain(cents: Long): String {
        val abs = if (cents < 0) -cents else cents
        val prefix = if (cents < 0) "-" else ""
        return "$prefix${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
    }

    /** 大额摘要：123456789 -> "1.23万"。 */
    fun compact(cents: Long): String {
        val abs = if (cents < 0) -cents else cents
        val sign = if (cents < 0) "-" else ""
        val yuan = abs / 100
        if (yuan < 10_000) return "$sign${groupDigits(yuan.toString())}"
        val hundredthsOfWan = abs * 100 / 1_000_000
        val intPart = hundredthsOfWan / 100
        val decPart = hundredthsOfWan % 100
        return if (decPart == 0L) {
            "$sign$intPart" + "万"
        } else {
            "$sign$intPart.${decPart.toString().padStart(2, '0')}万"
        }
    }

    /** 解析用户输入，返回 null 表示非法。最多两位小数，最大值 1 亿元。 */
    fun parseToCents(input: String): Long? {
        val text = input.trim().replace(",", "").replace("，", "")
        if (text.isEmpty()) return null
        if (!text.matches(Regex("^\\d{0,9}(\\.\\d{0,2})?$"))) return null
        val parts = text.split('.')
        val yuanPart = parts[0].ifEmpty { "0" }
        val yuan = yuanPart.toLongOrNull() ?: return null
        val fenPart = if (parts.size > 1) parts[1].padEnd(2, '0') else "00"
        val fen = fenPart.toLongOrNull() ?: return null
        val total = yuan * 100 + fen
        if (total > 100_000_000_00L) return null
        return total
    }

    private fun groupDigits(raw: String): String {
        if (raw.length <= 3) return raw
        val builder = StringBuilder()
        var count = 0
        for (index in raw.indices.reversed()) {
            builder.append(raw[index])
            count++
            if (count % 3 == 0 && index != 0) builder.append(',')
        }
        return builder.reverse().toString()
    }
}
