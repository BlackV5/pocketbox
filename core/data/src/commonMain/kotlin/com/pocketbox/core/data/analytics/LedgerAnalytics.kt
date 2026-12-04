package com.pocketbox.core.data.analytics

import com.pocketbox.core.model.Account
import com.pocketbox.core.model.Category
import com.pocketbox.core.model.CategoryStat
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.DayGroup
import com.pocketbox.core.model.Entry
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.EntryRow
import com.pocketbox.core.model.MonthPoint
import com.pocketbox.core.model.MonthSummary
import kotlinx.datetime.LocalDate

/**
 * 统计口径（与 Veri Fin 一致）：
 * - 支出 / 收入只统计 EXPENSE / INCOME，转账不计入收支，只影响账户余额；
 * - 按月汇总以「自然月」为边界，取本地时区；
 * - 分类占比按支出金额降序，未分类归到「未分类」。
 */
object LedgerAnalytics {

    fun summarize(entries: List<Entry>, budgetCents: Long): MonthSummary {
        var expense = 0L
        var income = 0L
        var count = 0
        entries.forEach { entry ->
            when (entry.kind) {
                EntryKind.EXPENSE -> {
                    expense += entry.amountCents
                    count++
                }
                EntryKind.INCOME -> {
                    income += entry.amountCents
                    count++
                }
                EntryKind.TRANSFER -> Unit
            }
        }
        return MonthSummary(
            expenseCents = expense,
            incomeCents = income,
            budgetCents = budgetCents,
            entryCount = count,
        )
    }

    fun toRows(
        entries: List<Entry>,
        categories: Map<Long, Category>,
        accounts: Map<Long, Account>,
    ): List<EntryRow> = entries.map { entry ->
        EntryRow(
            entry = entry,
            category = entry.categoryId?.let { categories[it] },
            account = accounts[entry.accountId],
            targetAccount = entry.targetAccountId?.let { accounts[it] },
        )
    }

    /** 按天倒序分组，组内按时间倒序；组头展示当日支出合计。 */
    fun groupByDay(rows: List<EntryRow>): List<DayGroup> {
        val grouped = rows.groupBy { Dates.toLocalDate(it.entry.occurredAt) }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (date, dayRows) ->
                DayGroup(
                    date = date,
                    rows = dayRows.sortedByDescending { it.entry.occurredAt },
                    expenseCents = dayRows.filter { it.entry.kind == EntryKind.EXPENSE }.sumOf { it.entry.amountCents },
                    incomeCents = dayRows.filter { it.entry.kind == EntryKind.INCOME }.sumOf { it.entry.amountCents },
                )
            }
    }

    fun categoryStats(rows: List<EntryRow>, limit: Int = 6): List<CategoryStat> {
        val expenses = rows.filter { it.entry.kind == EntryKind.EXPENSE }
        val total = expenses.sumOf { it.entry.amountCents }
        if (total <= 0L) return emptyList()
        val stats = expenses
            .groupBy { it.category?.id ?: -1L }
            .map { (_, group) ->
                val sum = group.sumOf { it.entry.amountCents }
                CategoryStat(
                    category = group.first().category,
                    totalCents = sum,
                    ratio = sum.toFloat() / total.toFloat(),
                )
            }
            .sortedByDescending { it.totalCents }
        if (stats.size <= limit) return stats
        val head = stats.take(limit - 1)
        val rest = stats.drop(limit - 1)
        return head + CategoryStat(
            category = null,
            totalCents = rest.sumOf { it.totalCents },
            ratio = rest.sumOf { it.ratio.toDouble() }.toFloat(),
        )
    }

    /** 近 N 个月（含当前月）支出趋势。 */
    fun monthPoints(entries: List<Entry>, months: List<LocalDate>): List<MonthPoint> {
        val buckets = months.associateWith { 0L to 0L }.toMutableMap()
        entries.forEach { entry ->
            val month = Dates.startOfMonth(Dates.toLocalDate(entry.occurredAt))
            val bucket = buckets[month] ?: return@forEach
            buckets[month] = when (entry.kind) {
                EntryKind.EXPENSE -> bucket.first + entry.amountCents to bucket.second
                EntryKind.INCOME -> bucket.first to bucket.second + entry.amountCents
                EntryKind.TRANSFER -> bucket
            }
        }
        return months.map { month ->
            val (expense, income) = buckets[month] ?: (0L to 0L)
            MonthPoint(date = month, expenseCents = expense, incomeCents = income)
        }
    }

    fun lastMonths(today: LocalDate, count: Int): List<LocalDate> =
        (count - 1 downTo 0).map { Dates.shiftMonths(today, -it) }
}
