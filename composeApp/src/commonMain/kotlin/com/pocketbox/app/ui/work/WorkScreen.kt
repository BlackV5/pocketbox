package com.pocketbox.app.ui.work

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.app.ui.SelectChip
import com.pocketbox.core.data.analytics.WorkAnalytics
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiEmptyState
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiPage
import com.pocketbox.core.designsystem.CouiRow
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTextField
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.LocalCouiOverlay
import com.pocketbox.core.designsystem.cardListPositionOf
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.Money
import com.pocketbox.core.model.WorkDay
import com.pocketbox.core.model.WorkShift
import com.pocketbox.core.model.WorkSummary
import com.pocketbox.core.model.WorkTime
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** 常见班次长度，点一下就好；特殊时长走「自定义」。 */
private val durationPresets = listOf(60, 120, 240, 480, 600, 720)

/**
 * 小时工记账。
 *
 * 不做「上班点开始、下班点结束」的打字机计时：小时工真正要的是「今天干了 8 小时、
 * 时薪 25，记 200 块」，与其等一天不如直接选。所以主界面只有一件事 ——
 * 定好时薪、点好时长、按一下，钱就进去了。要改历史记录再用编辑面板。
 */
@Composable
fun WorkScreen(state: PocketBoxAppState) {
    val scope = rememberCoroutineScope()
    val overlay = LocalCouiOverlay.current
    val listState = rememberLazyListState()
    val now = Dates.nowMillis()

    val days = remember(state.workShifts, now) { WorkAnalytics.groupByDay(state.workShifts, now) }
    val summary = remember(state.workShifts, now) { WorkAnalytics.summarize(state.workShifts, now) }
    val thisMonth = remember { Dates.startOfMonth(Dates.today()) }
    val symbol = state.settings.currencySymbol

    CouiPage(
        title = "工时",
        subtitle = buildString {
            append(Dates.monthLabel(state.workMonth))
            if (summary.days > 0) {
                append(" · ${summary.days} 天 · ")
                append(WorkTime.formatMinutes(summary.minutes))
            }
        },
        listState = listState,
        floating = {
            CouiButton(
                text = "补录",
                onClick = {
                    overlay.show {
                        WorkShiftSheet(
                            state = state,
                            editing = null,
                            onDismiss = { overlay.dismiss() },
                        )
                    }
                },
                icon = CouiIcons.Plus,
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Primary,
            )
        },
    ) {
        item(key = "quick-add") {
            QuickAddCard(state = state)
        }

        item(key = "month-switcher") {
            WorkMonthSwitcher(
                label = Dates.monthLabel(state.workMonth),
                canGoNext = state.workMonth < thisMonth,
                onPrev = { scope.launch { state.shiftWorkMonth(-1) } },
                onNext = { scope.launch { state.shiftWorkMonth(1) } },
                onReset = { scope.launch { state.setWorkMonth(Dates.today()) } },
            )
        }

        item(key = "summary") {
            WorkSummaryCard(summary = summary, symbol = symbol)
        }

        if (state.workLoading && days.isEmpty()) {
            item(key = "loading") {
                CouiText(
                    text = "正在读取本地工时…",
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    style = CouiTheme.type.footnote,
                    color = CouiTheme.colors.textTertiary,
                    textAlign = TextAlign.Center,
                )
            }
        } else if (days.isEmpty()) {
            item(key = "empty") {
                CouiEmptyState(
                    icon = CouiIcons.Clock,
                    title = "这个月还没有工时",
                    description = "在上面定好时薪、点好时长，按一下「记一笔」就行；换日期用右下角「补录」。",
                )
            }
        } else {
            days.forEach { day ->
                item(key = "day-${day.date}") {
                    WorkDayCard(
                        day = day,
                        now = now,
                        symbol = symbol,
                        onShiftClick = { shift ->
                            overlay.show {
                                WorkShiftSheet(
                                    state = state,
                                    editing = shift,
                                    onDismiss = { overlay.dismiss() },
                                )
                            }
                        },
                    )
                }
            }
        }

        item(key = "work-footer") {
            CouiText(
                text = "收入 = 时长 ÷ 60 × 时薪，四舍五入到分。每笔记录保存当时的时薪，改默认时薪不会动历史。",
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textTertiary,
            )
        }
    }
}

/**
 * 主卡片：时薪 + 时长 两件事，选完直接落库。
 * 时薪改了会顺手写成默认值，省得每笔都重新填。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAddCard(state: PocketBoxAppState) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val colors = CouiTheme.colors
    val symbol = state.settings.currencySymbol

    var rateText by remember {
        mutableStateOf(
            state.settings.hourlyRateCents.takeIf { it > 0 }?.let { Money.plain(it) } ?: "",
        )
    }
    var dayOffset by remember { mutableStateOf(0) }
    var duration by remember { mutableStateOf(480) }
    var custom by remember { mutableStateOf(false) }
    var hourText by remember { mutableStateOf("8") }
    var minuteText by remember { mutableStateOf("00") }

    val rateCents = Money.parseToCents(rateText) ?: 0L
    val date = Dates.shiftDays(Dates.today(), -dayOffset)
    val pay = WorkShift.payOf(duration, rateCents)
    val valid = rateCents > 0 && duration > 0

    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(18.dp)) {
            CouiText("时薪", style = CouiTheme.type.caption, color = colors.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiTextField(
                    value = rateText,
                    onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                    placeholder = "25",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.weight(1f),
                )
                CouiText(
                    text = "$symbol/时",
                    modifier = Modifier.padding(start = 10.dp),
                    style = CouiTheme.type.body,
                    color = colors.textSecondary,
                )
            }
            if (state.settings.hourlyRateCents > 0 && rateCents != state.settings.hourlyRateCents) {
                CouiText(
                    text = "记入后这个数会存成默认时薪",
                    modifier = Modifier.padding(top = 6.dp),
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                )
            }

            CouiText(
                text = "工作时长",
                modifier = Modifier.padding(top = 18.dp),
                style = CouiTheme.type.caption,
                color = colors.textSecondary,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 4,
            ) {
                durationPresets.forEach { preset ->
                    SelectChip(
                        text = WorkTime.shortDuration(preset),
                        selected = !custom && duration == preset,
                        onClick = {
                            custom = false
                            duration = preset
                            hourText = (preset / 60).toString()
                            minuteText = (preset % 60).toString().padStart(2, '0')
                        },
                    )
                }
                SelectChip(
                    text = "自定义",
                    selected = custom,
                    onClick = { custom = true },
                )
            }
            if (custom) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CouiTextField(
                        value = hourText,
                        onValueChange = { text ->
                            hourText = text.filter { it.isDigit() }.take(2)
                            duration = (hourText.toIntOrNull() ?: 0) * 60 +
                                (minuteText.toIntOrNull() ?: 0)
                        },
                        placeholder = "8",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f),
                    )
                    CouiText("时", style = CouiTheme.type.body, color = colors.textSecondary)
                    CouiTextField(
                        value = minuteText,
                        onValueChange = { text ->
                            minuteText = text.filter { it.isDigit() }.take(2)
                            duration = (hourText.toIntOrNull() ?: 0) * 60 +
                                (minuteText.toIntOrNull() ?: 0)
                        },
                        placeholder = "00",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f),
                    )
                    CouiText("分", style = CouiTheme.type.body, color = colors.textSecondary)
                }
            }

            CouiText(
                text = "记在哪天",
                modifier = Modifier.padding(top = 18.dp),
                style = CouiTheme.type.caption,
                color = colors.textSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 1, 2).forEach { offset ->
                    val day = Dates.shiftDays(Dates.today(), -offset)
                    SelectChip(
                        text = Dates.relativeDayLabel(day),
                        selected = dayOffset == offset,
                        onClick = { dayOffset = offset },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .background(colors.field, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        CouiText(
                            text = "${Dates.relativeDayLabel(date)} · ${WorkTime.formatMinutes(duration)}",
                            style = CouiTheme.type.footnote,
                            color = colors.textSecondary,
                        )
                        CouiText(
                            text = moneyNoDecimals(pay, symbol),
                            modifier = Modifier.padding(top = 2.dp),
                            style = CouiTheme.type.largeTitle.copy(fontSize = 30.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                    CouiText(
                        text = if (rateCents > 0) stateRateLabel(rateCents, symbol) else "先填时薪",
                        style = CouiTheme.type.caption,
                        color = if (rateCents > 0) colors.textTertiary else colors.warning,
                    )
                }
            }

            CouiButton(
                text = "记一笔",
                onClick = {
                    scope.launch {
                        if (rateCents != state.settings.hourlyRateCents) state.setHourlyRate(rateCents)
                        state.saveShift(
                            WorkShift.of(
                                date = date,
                                startHour = 9,
                                startMinute = 0,
                                durationMinutes = duration,
                                hourlyRateCents = rateCents,
                            ),
                        )
                        if (Dates.startOfMonth(date) != state.workMonth) state.setWorkMonth(date)
                        toast.show(
                            "已记 ${WorkTime.formatMinutes(duration)} · ${moneyNoDecimals(pay, symbol)}",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                style = CouiButtonStyle.Large,
                tone = if (valid) CouiButtonTone.Primary else CouiButtonTone.Default,
                enabled = valid,
                icon = CouiIcons.Plus,
            )
        }
    }
}

@Composable
private fun WorkMonthSwitcher(
    label: String,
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
            CouiText(text = label, style = CouiTheme.type.headline, color = colors.textPrimary)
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
private fun WorkSummaryCard(summary: WorkSummary, symbol: String) {
    val colors = CouiTheme.colors
    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
            WorkSummaryCell("出勤", "${summary.days} 天", Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(32.dp).background(colors.separator))
            WorkSummaryCell("总工时", WorkTime.formatMinutes(summary.minutes), Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(32.dp).background(colors.separator))
            WorkSummaryCell("预计收入", moneyNoDecimals(summary.payCents, symbol), Modifier.weight(1f))
        }
    }
}

@Composable
private fun WorkSummaryCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(start = 6.dp)) {
        CouiText(label, style = CouiTheme.type.caption, color = CouiTheme.colors.textSecondary)
        CouiText(
            text = value,
            modifier = Modifier.padding(top = 2.dp),
            style = CouiTheme.type.headline,
            color = CouiTheme.colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun WorkDayCard(
    day: WorkDay,
    now: Long,
    symbol: String,
    onShiftClick: (WorkShift) -> Unit,
) {
    val colors = CouiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = Dates.relativeDayLabel(day.date),
                style = CouiTheme.type.footnote,
                color = colors.textSecondary,
            )
            Spacer(Modifier.weight(1f))
            CouiText(
                text = "${WorkTime.clock(day.minutes)} · ${moneyNoDecimals(day.payCents, symbol)}",
                style = CouiTheme.type.caption,
                color = colors.textTertiary,
            )
        }
        GroupCard(Modifier.padding(horizontal = 16.dp)) {
            day.shifts.forEachIndexed { index, shift ->
                CouiRow(
                    title = WorkTime.rangeLabel(shift.startedAt, shift.endedAt),
                    subtitle = buildString {
                        append(WorkTime.formatMinutes(shift.paidMinutes(now)))
                        append(" · ${stateRateLabel(shift.hourlyRateCents, symbol)}")
                        if (shift.note.isNotBlank()) append(" · ${shift.note}")
                    },
                    position = cardListPositionOf(index, day.shifts.size),
                    trailing = {
                        CouiText(
                            text = moneyNoDecimals(shift.payCents(now), symbol),
                            style = CouiTheme.type.body,
                            color = colors.textPrimary,
                        )
                    },
                    onClick = { onShiftClick(shift) },
                )
            }
        }
    }
}

/** 收入不显示两位小数：工时按分钟计，分位基本是噪声。 */
private fun moneyNoDecimals(cents: Long, symbol: String): String =
    Money.format(cents, symbol, showDecimals = false)

private fun stateRateLabel(cents: Long, symbol: String): String =
    "${moneyNoDecimals(cents, symbol)}/时"
