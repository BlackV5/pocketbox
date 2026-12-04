package com.pocketbox.core.data

import com.pocketbox.core.data.db.PocketBoxDatabase
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.EntryKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 首次启动写入默认账本、账户、分类与快递房。
 * 每条 seed 都以「表为空」为前置条件，重复调用不会产生重复数据。
 */
object DatabaseSeeder {

    private data class SeedCategory(
        val name: String,
        val kind: EntryKind,
        val iconKey: String,
        val color: Long,
    )

    private val expenseCategories = listOf(
        SeedCategory("餐饮", EntryKind.EXPENSE, "food", 0xFFEE7B2D),
        SeedCategory("交通", EntryKind.EXPENSE, "transport", 0xFF0A59F7),
        SeedCategory("购物", EntryKind.EXPENSE, "shopping", 0xFFE0453A),
        SeedCategory("居住", EntryKind.EXPENSE, "home", 0xFF7C5CF6),
        SeedCategory("娱乐", EntryKind.EXPENSE, "game", 0xFF00A3B5),
        SeedCategory("医疗", EntryKind.EXPENSE, "health", 0xFF12A150),
        SeedCategory("学习", EntryKind.EXPENSE, "study", 0xFF3F6FE0),
        SeedCategory("通讯", EntryKind.EXPENSE, "phone", 0xFF9B7B4A),
        SeedCategory("人情", EntryKind.EXPENSE, "gift", 0xFFD65DA8),
        SeedCategory("其他", EntryKind.EXPENSE, "more", 0xFF7A8089),
    )

    private val incomeCategories = listOf(
        SeedCategory("工资", EntryKind.INCOME, "salary", 0xFF12A150),
        SeedCategory("奖金", EntryKind.INCOME, "bonus", 0xFFEE7B2D),
        SeedCategory("理财", EntryKind.INCOME, "invest", 0xFF0A59F7),
        SeedCategory("红包", EntryKind.INCOME, "gift", 0xFFE0453A),
        SeedCategory("其他收入", EntryKind.INCOME, "more", 0xFF7A8089),
    )

    private val accounts = listOf(
        "现金" to "CASH",
        "支付宝" to "ALIPAY",
        "微信" to "WECHAT",
        "银行卡" to "BANK",
    )

    suspend fun seedIfNeeded(database: PocketBoxDatabase) = withContext(Dispatchers.Default) {
        val queries = database.ledgerQueries

        if (queries.countLedgers().executeAsOne() == 0L) {
            queries.insertLedger("日常账本", "¥")
        }

        if (queries.countAccounts().executeAsOne() == 0L) {
            accounts.forEachIndexed { index, (name, type) ->
                queries.insertAccount(
                    name = name,
                    type = type,
                    balanceCents = 0L,
                    iconKey = when (type) {
                        "CASH" -> "cash"
                        "ALIPAY" -> "alipay"
                        "WECHAT" -> "wechat"
                        else -> "bank"
                    },
                    sortOrder = index.toLong(),
                )
            }
        }

        if (queries.countCategories().executeAsOne() == 0L) {
            var order = 0L
            (expenseCategories + incomeCategories).forEach { seed ->
                queries.insertCategory(
                    parentId = null,
                    name = seed.name,
                    kind = seed.kind.name,
                    iconKey = seed.iconKey,
                    colorArgb = seed.color,
                    sortOrder = order++,
                )
            }
        }

        val pickupQueries = database.pickupQueries
        if (pickupQueries.countStations().executeAsOne() == 0L) {
            (1..8).forEach { number ->
                pickupQueries.insertStation(
                    number = number.toLong(),
                    name = "${number}号快递房",
                    keywords = "${number}号快递房|${number}号房|${number}号驿站|${number}号柜",
                    sortOrder = number.toLong(),
                )
            }
        }
    }
}
