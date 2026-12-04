package com.pocketbox.core.model

/**
 * 取件短信的识别规则。
 *
 * 不同快递公司/柜机的短信措辞差别很大，硬编码一套关键词总有人识别不到：
 * 有的写「取件码」，有的写「开箱码」，有的干脆只有一串数字。
 * 所以把「认哪些词、抓哪些字段」交给用户在设置里调，解析器只按规则执行。
 */
data class ParseOptions(
    /** 取件码前面的提示词。命中任意一个后，紧跟着的那段字母数字就算取件码。 */
    val codeKeywords: List<String> = DEFAULT_KEYWORDS,
    /** 识别「3号柜 / 柜机号：3」这类快递柜编号。 */
    val detectLocker: Boolean = true,
    /** 识别「货架 A-12 / 格口 8」。 */
    val detectShelf: Boolean = true,
    /** 识别「手机尾号 1234」。 */
    val detectPhoneTail: Boolean = true,
    /** 没有关键词时，是否还去抓 8-3-1024 这类典型形状的取件码。 */
    val fallbackCode: Boolean = true,
    /** 按关键词 / 「N号房」自动归到快递房；关掉后全部落到「未归类」，由用户自己选。 */
    val autoStation: Boolean = true,
    /** 备注保留多少字，超出截断。 */
    val noteLength: Int = DEFAULT_NOTE_LENGTH,
) {
    /** 存进偏好设置的形式：用竖线分隔，避免关键词里本身带逗号。 */
    val keywordSpec: String get() = codeKeywords.joinToString("|")

    /** 把用户输入的任意分隔符统一成清单，并夹住会撑破界面的极端值。 */
    fun normalized(): ParseOptions = copy(
        codeKeywords = cleanKeywords(keywordSpec),
        noteLength = noteLength.coerceIn(16, 80),
    )

    companion object {
        val DEFAULT_KEYWORDS: List<String> = listOf(
            "取件码", "取货码", "提货码", "取件号", "取货号",
            "领取码", "开箱码", "开柜码", "取件密码", "提货密码", "取件口令",
        )

        const val DEFAULT_NOTE_LENGTH = 40

        fun cleanKeywords(raw: String): List<String> =
            raw.split('|', ',', '，', '、', ';', '；', ' ', '\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(24)
    }
}
