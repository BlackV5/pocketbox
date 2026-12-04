package com.pocketbox.core.model

/** 取件码状态：仅「待取 / 已取」两态，已取进入历史，可恢复。 */
enum class PickupStatus { PENDING, PICKED }

enum class PickupSource { MANUAL, SMS, IMPORT }

/** 快递房 / 驿站规则：用于短信解析归类，以及首页分组展示。 */
data class Station(
    val id: Long,
    val number: Int,
    val name: String,
    val keywords: List<String>,
    val sortOrder: Int = 0,
) {
    /** 1..20 显示为 ①..⑳，超出范围回退为数字。 */
    val badge: String
        get() = when {
            number in 1..20 -> CIRCLED_NUMBERS[number - 1]
            else -> number.toString()
        }

    companion object {
        private val CIRCLED_NUMBERS = listOf(
            "①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨", "⑩",
            "⑪", "⑫", "⑬", "⑭", "⑮", "⑯", "⑰", "⑱", "⑲", "⑳",
        )
    }
}

data class PickupItem(
    val id: Long,
    val stationId: Long,
    val code: String,
    val shelf: String = "",
    val phoneTail: String = "",
    val note: String = "",
    val source: PickupSource = PickupSource.MANUAL,
    val status: PickupStatus = PickupStatus.PENDING,
    val receivedAt: Long,
    val pickedAt: Long? = null,
    val rawSms: String = "",
) {
    /** 展示用的货架标签，空值不占位。 */
    val shelfLabel: String get() = shelf.trim()
}

/** 一个快递房下的待取包裹，按货架号自然升序。 */
data class StationGroup(
    val station: Station,
    val items: List<PickupItem>,
) {
    val pendingCount: Int get() = items.size
}
