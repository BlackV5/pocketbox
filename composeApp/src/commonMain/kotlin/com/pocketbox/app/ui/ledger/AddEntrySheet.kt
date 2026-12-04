package com.pocketbox.app.ui.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.NumericKeypad
import com.pocketbox.app.ui.SelectChip
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiSegmented
import com.pocketbox.core.designsystem.CouiShapes
import com.pocketbox.core.designsystem.CouiSheet
import com.pocketbox.core.designsystem.CouiTextField
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.silentClickable
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.Entry
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.Money
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * 记一笔 / 编辑账目。
 * 交互参考 Veri Fin：先选收/支/转账，再输金额，然后挑分类与账户，
 * 日期与备注放在下面，键盘常驻，保存是唯一的主按钮。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEntrySheet(
    state: PocketBoxAppState,
    editing: Entry? = null,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = CouiTheme.colors

    var kind by remember { mutableStateOf(editing?.kind ?: EntryKind.EXPENSE) }
    var amountText by remember { mutableStateOf(editing?.let { Money.plain(it.amountCents) } ?: "") }
    var categoryId by remember { mutableStateOf(editing?.categoryId) }
    var accountId by remember { mutableStateOf(editing?.accountId ?: state.accounts.firstOrNull()?.id ?: 0L) }
    var targetAccountId by remember {
        mutableStateOf(editing?.targetAccountId ?: state.accounts.getOrNull(1)?.id ?: 0L)
    }
    var note by remember { mutableStateOf(editing?.note ?: "") }
    val today = remember { Dates.today() }
    var selectedDate by remember {
        mutableStateOf(editing?.let { Dates.toLocalDate(it.occurredAt) } ?: today)
    }
    var showCalendar by remember { mutableStateOf(false) }
    // 系统输入法（写备注时）与自绘数字键盘会抢同一块底部空间：
    // 输入法一出现就把数字键盘收起，收起后才让它回来——按返回键关掉输入法也照样恢复
    val imeVisible = WindowInsets.isImeVisible

    val categories = remember(kind, state.categories) {
        val targetKind = if (kind == EntryKind.INCOME) EntryKind.INCOME else EntryKind.EXPENSE
        state.categories.filter { it.kind == targetKind }
    }

    LaunchedEffect(kind) {
        if (categories.none { it.id == categoryId }) {
            categoryId = categories.firstOrNull()?.id
        }
    }

    val cents = Money.parseToCents(amountText) ?: 0L
    val canSave = cents > 0L && accountId != 0L && when (kind) {
        EntryKind.TRANSFER -> targetAccountId != 0L && targetAccountId != accountId
        else -> categoryId != null
    }

    fun appendKey(key: String) {
        when {
            key == "." && amountText.contains(".") -> Unit
            amountText.contains(".") && amountText.substringAfter(".").length >= 2 -> Unit
            amountText.replace(".", "").length >= 9 -> Unit
            amountText == "0" && key != "." -> amountText = key
            amountText.isEmpty() && key == "." -> amountText = "0."
            else -> amountText += key
        }
    }

    CouiSheet(
        title = if (editing == null) "记一笔" else "编辑账目",
        onClose = onDismiss,
        footer = {
            Column(Modifier.fillMaxWidth()) {
                // 金额读数与数字键盘钉在面板底部、彼此相邻：
                // 之前键盘在滚动区最末、金额在最前，中间隔着分类/账户/日期，
                // 按键时金额早就被滚出屏幕，等于「闭着眼睛输入」。
                AmountReadout(
                    currencySymbol = state.settings.currencySymbol,
                    amountText = amountText,
                )
                AnimatedVisibility(
                    // 写备注时下半屏被系统输入法占着，自绘键盘这时候是重复的，
                    // 收起来把高度让给内容，否则备注框会被挤到看不见
                    visible = !imeVisible,
                    enter = fadeIn(tween(160)) + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Bottom),
                ) {
                    NumericKeypad(
                        onKey = { appendKey(it) },
                        onBackspace = { if (amountText.isNotEmpty()) amountText = amountText.dropLast(1) },
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                CouiButton(
                    text = if (editing == null) "保存" else "保存修改",
                    onClick = {
                        val dayStart = Dates.startOfDay(selectedDate)
                        val occurredAt = when {
                            // 日期没动过就保留原始时刻，避免编辑时把时间改成 00:00
                            editing != null && Dates.isSameDay(editing.occurredAt, dayStart) -> editing.occurredAt
                            // 记在今天用当前时刻
                            Dates.isSameDay(Dates.nowMillis(), dayStart) -> Dates.nowMillis()
                            // 补记历史日期时落在当天中午，避开时区/夏令时把日期推前一天
                            else -> dayStart + 12 * 60 * 60 * 1000L
                        }
                        scope.launch {
                            if (editing == null) {
                                state.addEntry(
                                    kind = kind,
                                    amountCents = cents,
                                    accountId = accountId,
                                    targetAccountId = if (kind == EntryKind.TRANSFER) targetAccountId else null,
                                    categoryId = if (kind == EntryKind.TRANSFER) null else categoryId,
                                    note = note,
                                    occurredAt = occurredAt,
                                )
                            } else {
                                state.updateEntry(
                                    editing.copy(
                                        kind = kind,
                                        amountCents = cents,
                                        accountId = accountId,
                                        targetAccountId = if (kind == EntryKind.TRANSFER) targetAccountId else null,
                                        categoryId = if (kind == EntryKind.TRANSFER) null else categoryId,
                                        note = note,
                                        occurredAt = occurredAt,
                                    ),
                                )
                            }
                            onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    style = CouiButtonStyle.Large,
                    tone = if (canSave) CouiButtonTone.Primary else CouiButtonTone.Default,
                    enabled = canSave,
                )
            }
        },
    ) {
        CouiSegmented(
            options = listOf(EntryKind.EXPENSE, EntryKind.INCOME, EntryKind.TRANSFER),
            selected = kind,
            onSelect = { kind = it },
            modifier = Modifier.fillMaxWidth(),
            label = {
                when (it) {
                    EntryKind.EXPENSE -> "支出"
                    EntryKind.INCOME -> "收入"
                    EntryKind.TRANSFER -> "转账"
                }
            },
        )

        if (kind != EntryKind.TRANSFER) {
            CouiText(
                text = "分类",
                modifier = Modifier.padding(top = 18.dp, bottom = 2.dp),
                style = CouiTheme.type.caption,
                color = colors.textSecondary,
            )
            categories.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { category ->
                        SelectChip(
                            text = category.name,
                            selected = categoryId == category.id,
                            onClick = { categoryId = category.id },
                            modifier = Modifier.weight(1f),
                            leadingIcon = true,
                        )
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        CouiText(
            text = if (kind == EntryKind.TRANSFER) "转出账户" else "账户",
            modifier = Modifier.padding(top = 18.dp, bottom = 2.dp),
            style = CouiTheme.type.caption,
            color = colors.textSecondary,
        )
        AccountChips(
            accounts = state.accounts.map { it.id to it.name },
            selectedId = accountId,
            onSelect = { accountId = it },
        )

        if (kind == EntryKind.TRANSFER) {
            CouiText(
                text = "转入账户",
                modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
                style = CouiTheme.type.caption,
                color = colors.textSecondary,
            )
            AccountChips(
                accounts = state.accounts.map { it.id to it.name },
                selectedId = targetAccountId,
                onSelect = { targetAccountId = it },
            )
        }

        CouiText(
            text = "日期",
            modifier = Modifier.padding(top = 18.dp, bottom = 2.dp),
            style = CouiTheme.type.caption,
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            val quickPicks = listOf(0 to "今天", 1 to "昨天", 2 to "前天")
            quickPicks.forEach { (offset, label) ->
                val date = Dates.shiftDays(today, -offset)
                SelectChip(
                    text = label,
                    selected = selectedDate == date && !showCalendar,
                    onClick = {
                        selectedDate = date
                        showCalendar = false
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            val isQuickPick = quickPicks.any { selectedDate == Dates.shiftDays(today, -it.first) }
            SelectChip(
                text = if (isQuickPick && !showCalendar) {
                    "其他日期"
                } else {
                    "${selectedDate.monthNumber}月${selectedDate.dayOfMonth}日"
                },
                selected = showCalendar || !isQuickPick,
                onClick = { showCalendar = !showCalendar },
                modifier = Modifier.weight(1.4f),
            )
        }

        AnimatedVisibility(
            visible = showCalendar,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            DateCalendar(
                selected = selectedDate,
                today = today,
                onSelect = {
                    selectedDate = it
                    showCalendar = false
                },
                modifier = Modifier.padding(top = 10.dp),
            )
        }

        CouiText(
            text = "备注",
            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
            style = CouiTheme.type.caption,
            color = colors.textSecondary,
        )
        CouiTextField(
            value = note,
            onValueChange = { if (it.length <= 40) note = it },
            placeholder = "写点什么，方便以后回想",
            singleLine = true,
            keyboardType = KeyboardType.Text,
        )
    }
}

/**
 * 金额读数：紧贴数字键盘上沿，右对齐贴着键盘右侧那一列。
 * 没输入时显示灰色的 0.00，按键后立刻换成主文字色，视线不用离开键盘就能确认。
 */
@Composable
private fun AmountReadout(currencySymbol: String, amountText: String) {
    val colors = CouiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            CouiText(
                text = "金额",
                modifier = Modifier.padding(bottom = 8.dp),
                style = CouiTheme.type.caption,
                color = colors.textSecondary,
            )
            Spacer(Modifier.weight(1f))
            CouiText(
                text = currencySymbol,
                style = CouiTheme.type.title2,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp, end = 6.dp),
            )
            CouiText(
                text = amountText.ifEmpty { "0.00" },
                style = CouiTheme.type.largeTitle.copy(fontSize = 36.sp, letterSpacing = (-0.6).sp),
                color = if (amountText.isEmpty()) colors.textTertiary else colors.textPrimary,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(CouiTheme.dimens.hairline)
                .background(colors.separator),
        )
    }
}

@Composable
private fun AccountChips(
    accounts: List<Pair<Long, String>>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        accounts.forEach { (id, name) ->
            SelectChip(
                text = name,
                selected = selectedId == id,
                onClick = { onSelect(id) },
                leadingIcon = true,
            )
        }
    }
}

/**
 * 极简月历：周一为一周之首，未来日期不可选。
 * 只在「记一笔」里用，做成内联面板而不是浮层，避免和编辑 Sheet 抢手势与层级。
 */
@Composable
private fun DateCalendar(
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiTheme.colors
    var month by remember { mutableStateOf(Dates.startOfMonth(selected)) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CouiShapes.field)
            .background(colors.field)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .silentClickable { month = Dates.shiftMonths(month, -1) },
                contentAlignment = Alignment.Center,
            ) {
                CouiIcon(CouiIcons.ChevronLeft, tint = colors.textSecondary, size = 20.dp)
            }
            CouiText(
                text = Dates.monthLabel(month),
                modifier = Modifier.weight(1f),
                style = CouiTheme.type.footnote.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            val canGoNext = month < Dates.startOfMonth(today)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .silentClickable(enabled = canGoNext) { month = Dates.shiftMonths(month, 1) },
                contentAlignment = Alignment.Center,
            ) {
                CouiIcon(
                    CouiIcons.ChevronRight,
                    tint = if (canGoNext) colors.textSecondary else colors.textTertiary,
                    size = 20.dp,
                )
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { weekday ->
                CouiText(
                    text = weekday,
                    modifier = Modifier.weight(1f),
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }

        val firstOfMonth = Dates.startOfMonth(month)
        val leading = weekIndex(firstOfMonth)
        val total = Dates.daysInMonth(month)
        val rows = (leading + total + 6) / 7
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth().padding(top = if (row == 0) 2.dp else 0.dp)) {
                repeat(7) { col ->
                    val day = row * 7 + col - leading + 1
                    Box(
                        modifier = Modifier.weight(1f).height(34.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (day in 1..total) {
                            val date = LocalDate(month.year, month.monthNumber, day)
                            val isFuture = date.toEpochDays() > today.toEpochDays()
                            val isSelected = date == selected
                            val isToday = date == today
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.accent else Color.Transparent)
                                    .silentClickable(enabled = !isFuture) { onSelect(date) },
                                contentAlignment = Alignment.Center,
                            ) {
                                CouiText(
                                    text = day.toString(),
                                    style = CouiTheme.type.footnote.copy(fontSize = 14.sp),
                                    color = when {
                                        isSelected -> colors.onAccent
                                        isFuture -> colors.textTertiary
                                        isToday -> colors.accent
                                        else -> colors.textPrimary
                                    },
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 周一 = 0 … 周日 = 6。 */
private fun weekIndex(date: LocalDate): Int = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> 0
    DayOfWeek.TUESDAY -> 1
    DayOfWeek.WEDNESDAY -> 2
    DayOfWeek.THURSDAY -> 3
    DayOfWeek.FRIDAY -> 4
    DayOfWeek.SATURDAY -> 5
    else -> 6
}
