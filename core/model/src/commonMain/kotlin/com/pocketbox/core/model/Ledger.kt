package com.pocketbox.core.model

import kotlinx.datetime.LocalDate

/** 账目类型。转账不参与收支统计，只影响账户余额。 */
enum class EntryKind { EXPENSE, INCOME, TRANSFER }

enum class AccountType(val label: String) {
    CASH("现金"),
    ALIPAY("支付宝"),
    WECHAT("微信"),
    BANK("银行卡"),
    CREDIT("信用卡"),
    OTHER("其他"),
}

data class Ledger(
    val id: Long,
    val name: String,
    val currencySymbol: String = "¥",
)

data class Account(
    val id: Long,
    val name: String,
    val type: AccountType,
    val balanceCents: Long,
    val iconKey: String = "wallet",
    val sortOrder: Int = 0,
    val archived: Boolean = false,
)

data class Category(
    val id: Long,
    val parentId: Long?,
    val name: String,
    val kind: EntryKind,
    val iconKey: String,
    val colorArgb: Long,
    val sortOrder: Int = 0,
) {
    val isTopLevel: Boolean get() = parentId == null
}

data class Entry(
    val id: Long,
    val kind: EntryKind,
    val amountCents: Long,
    val accountId: Long,
    val targetAccountId: Long? = null,
    val categoryId: Long? = null,
    val note: String = "",
    val occurredAt: Long,
    val createdAt: Long,
)

/** 列表渲染用的组合行：账目 + 冗余出来的分类/账户快照。 */
data class EntryRow(
    val entry: Entry,
    val category: Category?,
    val account: Account?,
    val targetAccount: Account?,
) {
    val title: String
        get() = when (entry.kind) {
            EntryKind.TRANSFER -> "${account?.name ?: "账户"} → ${targetAccount?.name ?: "账户"}"
            else -> category?.name ?: "未分类"
        }

    val subtitle: String
        get() = listOfNotNull(
            entry.note.takeIf { it.isNotBlank() },
            account?.name?.takeIf { entry.kind != EntryKind.TRANSFER },
        ).joinToString(" · ")
}

data class DayGroup(
    val date: LocalDate,
    val rows: List<EntryRow>,
    val expenseCents: Long,
    val incomeCents: Long,
)

data class MonthSummary(
    val expenseCents: Long = 0,
    val incomeCents: Long = 0,
    val budgetCents: Long = 0,
    val entryCount: Int = 0,
) {
    val balanceCents: Long get() = incomeCents - expenseCents
    val budgetProgress: Float
        get() = if (budgetCents <= 0) 0f else (expenseCents.toFloat() / budgetCents.toFloat()).coerceIn(0f, 1f)
    val budgetRemainingCents: Long get() = budgetCents - expenseCents
}

data class CategoryStat(
    val category: Category?,
    val totalCents: Long,
    val ratio: Float,
)

data class MonthPoint(
    val date: LocalDate,
    val expenseCents: Long,
    val incomeCents: Long,
)
