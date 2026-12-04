package com.pocketbox.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.app.ui.SelectChip
import com.pocketbox.core.designsystem.CouiBarChart
import com.pocketbox.core.designsystem.CouiBarPoint
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiDonut
import com.pocketbox.core.designsystem.CouiEmptyState
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiPage
import com.pocketbox.core.designsystem.CouiProgressBar
import com.pocketbox.core.designsystem.CouiRow
import com.pocketbox.core.designsystem.CouiSegmented
import com.pocketbox.core.designsystem.CouiSheet
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiSquircleShape
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.DonutSlice
import com.pocketbox.core.designsystem.CardListPosition
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.IconTile
import com.pocketbox.core.designsystem.LocalCouiOverlay
import com.pocketbox.core.designsystem.StatusPill
import com.pocketbox.core.designsystem.StatusTone
import com.pocketbox.core.designsystem.cardListPositionOf
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.model.Category
import com.pocketbox.core.model.CategoryStat
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.DayGroup
import com.pocketbox.core.model.Entry
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.EntryRow
import com.pocketbox.core.model.Money
import com.pocketbox.core.model.MonthPoint
import kotlinx.coroutines.launch

private enum class LedgerTab(val label: String) {
    Detail("明细"),
    Stats("统计"),
}

@Composable
fun LedgerScreen(state: PocketBoxAppState) {
    val scope = rememberCoroutineScope()
    val overlay = LocalCouiOverlay.current
    val listState = rememberLazyListState()
    var tab by remember { mutableStateOf(LedgerTab.Detail) }

    val month = state.month
    val thisMonth = remember { Dates.startOfMonth(Dates.today()) }
    val summary = state.monthSummary

    CouiPage(
        title = "记账",
        subtitle = "${Dates.monthLabel(month)} · ${summary.entryCount} 笔",
        listState = listState,
        floating = {
            CouiButton(
                text = "记一笔",
                onClick = {
                    overlay.show {
                        AddEntrySheet(state = state, onDismiss = { overlay.dismiss() })
                    }
                },
                icon = CouiIcons.Plus,
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Primary,
            )
        },
    ) {
        item(key = "month-switcher") {
            MonthSwitcher(
                monthLabel = Dates.monthLabel(month),
                canGoNext = month < thisMonth,
                onPrev = { scope.launch { state.shiftMonth(-1) } },
                onNext = { scope.launch { state.shiftMonth(1) } },
                onReset = { scope.launch { state.setMonth(Dates.today()) } },
            )
        }

        item(key = "summary") {
            SummaryCard(
                expenseText = state.money(summary.expenseCents),
                incomeText = state.money(summary.incomeCents),
                balanceText = state.money(summary.balanceCents),
                budgetCents = summary.budgetCents,
                expenseCents = summary.expenseCents,
                budgetProgress = summary.budgetProgress,
                symbol = state.settings.currencySymbol,
            )
        }

        if (state.accounts.isNotEmpty()) {
            item(key = "accounts") {
                AccountsCard(
                    accounts = state.accounts.map { it.name to state.money(it.balanceCents) },
                    symbol = state.settings.currencySymbol,
                )
            }
        }

        item(key = "tabs") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                CouiSegmented(
                    options = LedgerTab.entries,
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { it.label },
                )
            }
        }

        if (state.ledgerLoading && state.dayGroups.isEmpty()) {
            item(key = "loading") {
                CouiText(
                    text = "正在读取本地账本…",
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    style = CouiTheme.type.footnote,
                    color = CouiTheme.colors.textTertiary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (tab == LedgerTab.Detail) {
            if (state.dayGroups.isEmpty() && !state.ledgerLoading) {
                item(key = "empty") {
                    CouiEmptyState(
                        icon = CouiIcons.Wallet,
                        title = "这个月还没有账目",
                        description = "点右下角「记一笔」，或先记下今天的第一笔支出。",
                    )
                }
            } else {
                state.dayGroups.forEach { group ->
                    item(key = "day-${group.date}") {
                        DayCard(
                            group = group,
                            symbol = state.settings.currencySymbol,
                            onEntryClick = { entry ->
                                overlay.show {
                                    EntryDetailSheet(
                                        state = state,
                                        entry = entry,
                                        onEdit = {
                                            overlay.show {
                                                AddEntrySheet(
                                                    state = state,
                                                    editing = entry,
                                                    onDismiss = { overlay.dismiss() },
                                                )
                                            }
                                        },
                                        onDismiss = { overlay.dismiss() },
                                    )
                                }
                            },
                        )
                    }
                }
            }
        } else {
            item(key = "stats") {
                StatsSection(
                    stats = state.categoryStats,
                    trend = state.trend,
                    symbol = state.settings.currencySymbol,
                    totalExpense = summary.expenseCents,
                    budgetCents = summary.budgetCents,
                    budgetProgress = summary.budgetProgress,
                )
            }
        }
    }
}

@Composable
private fun MonthSwitcher(
    monthLabel: String,
    canGoNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReset: () -> Unit,
) {
    val colors = CouiTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(colors.card, CircleShape)
                .couiClickable(shape = CircleShape, onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) {
            CouiIcon(CouiIcons.ChevronLeft, tint = colors.textSecondary, size = 16.dp)
        }
        Box(
            modifier = Modifier.weight(1f).couiClickable(shape = CircleShape, onClick = onReset),
            contentAlignment = Alignment.Center,
        ) {
            CouiText(text = monthLabel, style = CouiTheme.type.headline, color = colors.textPrimary)
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(colors.card, CircleShape)
                .couiClickable(shape = CircleShape, enabled = canGoNext, onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            CouiIcon(
                CouiIcons.ChevronRight,
                tint = if (canGoNext) colors.textSecondary else colors.textTertiary.copy(alpha = 0.4f),
                size = 16.dp,
            )
        }
    }
}

@Composable
private fun SummaryCard(
    expenseText: String,
    incomeText: String,
    balanceText: String,
    budgetCents: Long,
    expenseCents: Long,
    budgetProgress: Float,
    symbol: String,
) {
    val colors = CouiTheme.colors
    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText("本月支出", style = CouiTheme.type.footnote, color = colors.textSecondary)
                Spacer(Modifier.weight(1f))
                if (budgetCents > 0) {
                    StatusPill(
                        text = if (expenseCents > budgetCents) "已超预算" else "预算内",
                        tone = if (expenseCents > budgetCents) StatusTone.Danger else StatusTone.Success,
                    )
                }
            }
            CouiText(
                text = expenseText,
                modifier = Modifier.padding(top = 4.dp),
                style = CouiTheme.type.largeTitle,
                color = colors.textPrimary,
                maxLines = 1,
            )
            if (budgetCents > 0) {
                CouiProgressBar(
                    progress = budgetProgress,
                    modifier = Modifier.padding(top = 14.dp),
                    height = 7.dp,
                    color = if (expenseCents > budgetCents) colors.danger else colors.accent,
                )
                CouiText(
                    text = "预算 ${Money.format(budgetCents, symbol)} · 剩余 ${Money.format((budgetCents - expenseCents).coerceAtLeast(0), symbol)}",
                    modifier = Modifier.padding(top = 8.dp),
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                SummaryCell("收入", incomeText, colors.success, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(30.dp).background(colors.separator))
                SummaryCell("结余", balanceText, colors.textPrimary, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryCell(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier.padding(start = 4.dp, top = 4.dp)) {
        CouiText(label, style = CouiTheme.type.caption, color = CouiTheme.colors.textSecondary)
        CouiText(
            text = value,
            modifier = Modifier.padding(top = 2.dp),
            style = CouiTheme.type.headline,
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun AccountsCard(accounts: List<Pair<String, String>>, symbol: String) {
    val colors = CouiTheme.colors
    // 账户条放在 Pager 里，横向滚动会吃掉左右滑动手势；
    // 内容没超出宽度时直接禁用，让手势交给 Pager。
    val scrollState = rememberScrollState()
    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(vertical = 14.dp)) {
            CouiText(
                text = "账户余额",
                modifier = Modifier.padding(horizontal = 18.dp),
                style = CouiTheme.type.footnote,
                color = colors.textSecondary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState, enabled = scrollState.maxValue > 0)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                accounts.forEach { (name, balance) ->
                    Column(Modifier.width(104.dp).background(colors.field, CouiSquircleShape(18.dp)).padding(12.dp)) {
                        CouiText(name, style = CouiTheme.type.caption, color = colors.textSecondary, maxLines = 1)
                        CouiText(
                            text = balance,
                            modifier = Modifier.padding(top = 3.dp),
                            style = CouiTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCard(
    group: DayGroup,
    symbol: String,
    onEntryClick: (Entry) -> Unit,
) {
    val colors = CouiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = Dates.relativeDayLabel(group.date),
                style = CouiTheme.type.footnote,
                color = colors.textSecondary,
            )
            Spacer(Modifier.weight(1f))
            if (group.expenseCents > 0) {
                CouiText(
                    text = "支出 ${Money.format(group.expenseCents, symbol)}",
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                )
            }
        }
        GroupCard(Modifier.padding(horizontal = 16.dp)) {
            group.rows.forEachIndexed { index, row ->
                EntryRowView(
                    row = row,
                    symbol = symbol,
                    position = cardListPositionOf(index, group.rows.size),
                    onClick = { onEntryClick(row.entry) },
                )
            }
        }
    }
}

@Composable
private fun EntryRowView(
    row: EntryRow,
    symbol: String,
    position: CardListPosition,
    onClick: () -> Unit,
) {
    val colors = CouiTheme.colors
    val category = row.category
    val tint = if (category != null) Color(category.colorArgb) else colors.textTertiary
    CouiRow(
        title = row.title,
        subtitle = row.subtitle.takeIf { it.isNotBlank() },
        leading = {
            IconTile(
                icon = iconForCategory(category?.iconKey),
                tint = tint,
            )
        },
        trailing = {
            CouiText(
                text = amountText(row, symbol),
                style = CouiTheme.type.bodyStrong,
                color = when (row.entry.kind) {
                    EntryKind.INCOME -> colors.success
                    EntryKind.TRANSFER -> colors.textSecondary
                    else -> colors.textPrimary
                },
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
        },
        position = position,
        onClick = onClick,
    )
}

private fun amountText(row: EntryRow, symbol: String): String {
    val value = Money.format(row.entry.amountCents, symbol)
    return when (row.entry.kind) {
        EntryKind.INCOME -> "+$value"
        EntryKind.EXPENSE -> "-$value"
        EntryKind.TRANSFER -> value
    }
}

@Composable
private fun StatsSection(
    stats: List<CategoryStat>,
    trend: List<MonthPoint>,
    symbol: String,
    totalExpense: Long,
    budgetCents: Long,
    budgetProgress: Float,
) {
    val colors = CouiTheme.colors
    val slices = stats.map { stat ->
        DonutSlice(
            value = stat.totalCents.toFloat(),
            color = stat.category?.let { Color(it.colorArgb) } ?: colors.textTertiary,
        )
    }

    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(18.dp)) {
            CouiText("支出构成", style = CouiTheme.type.footnote, color = colors.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiDonut(
                    slices = slices,
                    size = 132.dp,
                    strokeWidth = 16.dp,
                    modifier = Modifier.padding(end = 16.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CouiText("合计", style = CouiTheme.type.caption, color = colors.textTertiary)
                        CouiText(
                            text = Money.format(totalExpense, symbol),
                            style = CouiTheme.type.headline,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    if (stats.isEmpty()) {
                        CouiText("本月还没有支出", style = CouiTheme.type.footnote, color = colors.textTertiary)
                    } else {
                        stats.take(5).forEach { stat ->
                            StatLegendRow(stat, symbol)
                        }
                    }
                }
            }
        }
    }

    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText("近 6 个月支出", style = CouiTheme.type.footnote, color = colors.textSecondary)
                Spacer(Modifier.weight(1f))
                CouiText(
                    text = "本月 ${Money.compact(trend.lastOrNull()?.expenseCents ?: 0)}",
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                )
            }
            CouiBarChart(
                points = trend.mapIndexed { index, point ->
                    CouiBarPoint(
                        label = Dates.monthShortLabel(point.date),
                        value = point.expenseCents.toFloat(),
                        highlight = index == trend.lastIndex,
                    )
                },
                modifier = Modifier.padding(top = 14.dp),
                height = 96.dp,
            )
        }
    }

    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText("本月预算", style = CouiTheme.type.footnote, color = colors.textSecondary)
                Spacer(Modifier.weight(1f))
                CouiText(
                    text = if (budgetCents > 0) Money.format(budgetCents, symbol) else "未设置",
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                )
            }
            if (budgetCents > 0) {
                CouiProgressBar(progress = budgetProgress, modifier = Modifier.padding(top = 12.dp))
                CouiText(
                    text = "已用 ${(budgetProgress * 100).toInt()}%",
                    modifier = Modifier.padding(top = 8.dp),
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                )
            } else {
                CouiText(
                    text = "到「设置 ‣ 记账」里填一个月度预算，这里就会显示进度。",
                    modifier = Modifier.padding(top = 8.dp),
                    style = CouiTheme.type.footnote,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun StatLegendRow(stat: CategoryStat, symbol: String) {
    val colors = CouiTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(stat.category?.let { Color(it.colorArgb) } ?: colors.textTertiary, CircleShape),
        )
        CouiText(
            text = stat.category?.name ?: "其他",
            modifier = Modifier.weight(1f).padding(start = 8.dp),
            style = CouiTheme.type.footnote,
            color = colors.textPrimary,
            maxLines = 1,
        )
        CouiText(
            text = "${(stat.ratio * 100).toInt()}%",
            style = CouiTheme.type.caption,
            color = colors.textTertiary,
        )
        CouiText(
            text = Money.format(stat.totalCents, symbol),
            modifier = Modifier.padding(start = 8.dp),
            style = CouiTheme.type.caption,
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun EntryDetailSheet(
    state: PocketBoxAppState,
    entry: Entry,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = CouiTheme.colors
    val category = state.categories.firstOrNull { it.id == entry.categoryId }
    val account = state.accounts.firstOrNull { it.id == entry.accountId }
    var confirmDelete by remember { mutableStateOf(false) }

    CouiSheet(
        title = "账目详情",
        onClose = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CouiButton(
                    text = "删除",
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                    style = CouiButtonStyle.Large,
                    tone = CouiButtonTone.Danger,
                )
                CouiButton(
                    text = "编辑",
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    style = CouiButtonStyle.Large,
                    tone = CouiButtonTone.Primary,
                )
            }
        },
    ) {
        GroupCard {
            Column(Modifier.padding(20.dp)) {
                CouiText(
                    text = when (entry.kind) {
                        EntryKind.EXPENSE -> "支出"
                        EntryKind.INCOME -> "收入"
                        EntryKind.TRANSFER -> "转账"
                    },
                    style = CouiTheme.type.caption,
                    color = colors.textSecondary,
                )
                CouiText(
                    text = Money.format(entry.amountCents, state.settings.currencySymbol),
                    modifier = Modifier.padding(top = 4.dp),
                    style = CouiTheme.type.largeTitle,
                    color = colors.textPrimary,
                )
                CouiText(
                    text = listOfNotNull(
                        category?.name,
                        account?.name,
                        Dates.dayLabel(Dates.toLocalDate(entry.occurredAt)),
                    ).joinToString(" · "),
                    modifier = Modifier.padding(top = 8.dp),
                    style = CouiTheme.type.footnote,
                    color = colors.textSecondary,
                )
                if (entry.note.isNotBlank()) {
                    CouiText(
                        text = entry.note,
                        modifier = Modifier.padding(top = 12.dp),
                        style = CouiTheme.type.body,
                        color = colors.textPrimary,
                    )
                }
            }
        }
        if (confirmDelete) {
            CouiText(
                text = "删除后不可恢复，账户余额会同步回滚。",
                modifier = Modifier.padding(top = 14.dp),
                style = CouiTheme.type.footnote,
                color = colors.danger,
            )
            CouiButton(
                text = "确认删除这笔账目",
                onClick = {
                    scope.launch {
                        state.deleteEntry(entry)
                        onDismiss()
                    }
                },
                modifier = Modifier.padding(top = 10.dp).fillMaxWidth(),
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Danger,
            )
        }
    }
}

private fun iconForCategory(key: String?): ImageVector = when (key) {
    "food", "shopping", "gift" -> CouiIcons.Tag
    "transport" -> CouiIcons.Transfer
    "home" -> CouiIcons.Box
    "game", "bonus", "invest" -> CouiIcons.Chart
    "health" -> CouiIcons.Shield
    "study" -> CouiIcons.List
    "phone" -> CouiIcons.Info
    "salary" -> CouiIcons.Wallet
    "refund" -> CouiIcons.Undo
    else -> CouiIcons.Tag
}
