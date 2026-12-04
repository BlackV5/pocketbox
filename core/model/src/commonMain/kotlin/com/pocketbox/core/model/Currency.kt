package com.pocketbox.core.model

/**
 * 可选货币符号。
 *
 * 只列半角 ¥（U+00A5）：全角 ￥（U+FFE5）在界面上与它几乎一样，
 * 同时列出会被误认为「两个人民币」。日元在 Unicode 里同样写 ¥，
 * 所以用带前缀的 JP¥ 区分，显示时也不会和别人混淆。
 *
 * 放在 model 层是为了让清单可被单元测试覆盖（唯一性、名称映射），
 * 也方便备份/迁移时做符号校验。
 */
object Currency {

    data class Option(val symbol: String, val name: String)

    val options: List<Option> = listOf(
        Option("¥", "人民币"),
        Option("JP¥", "日元"),
        Option("$", "美元"),
        Option("€", "欧元"),
        Option("£", "英镑"),
        Option("₩", "韩元"),
    )

    /** 未知符号不回退成别的货币名，直接标「自定义」，避免显示成错误的币种。 */
    fun nameOf(symbol: String): String =
        options.firstOrNull { it.symbol == symbol }?.name ?: "自定义"

    val default: String = "¥"
}
