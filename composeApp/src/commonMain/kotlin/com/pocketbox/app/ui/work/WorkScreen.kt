package com.pocketbox.app.ui.work

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.FitChip
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.app.ui.MiniCalendar
import com.pocketbox.core.data.analytics.WorkAnalytics
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiPage
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTextField
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.LocalCouiOverlay
import com.pocketbox.core.designsystem.silentClickable
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.Money
import com.pocketbox.core.model.WorkDay
import com.pocketbox.core.model.WorkShift
import com.pocketbox.core.model.WorkSummary
import com.pocketbox.core.model.WorkTime
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** 常见班次长度，点一下就好；特殊时长走「自定义」。与补录面板共用。 */
private val durationPresets = listOf(60, 120, 240, 480, 600, 720)

/**
 * 小时工记账。
 *
 * 一屏两件事：上面「时薪 + 时长 + 哪天」记一笔，下面整月日历按天摊开，
 * 每天显示金额还是工时可以切。没有打卡计时 —— 小时工记的是总量，等一天不如直接选。
 */
@Composable
fun WorkScreen(state: PocketBoxAppState) {
    val scope = rememberCoroutineScope()
    val overlay = LocalCouiOverlay.current
    val listState = rememberLazyListState()
    val now = Dates.nowMillis()

    val byDay = remember(state.workShifts, now) {
        WorkAnalytics.groupByDay(state.workShifts, now).associateBy { it.date }
    }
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
    ) {
        item(key = "quick-add") {
            QuickAddCard(state = state)
        }

        item(key = "calendar") {
            WorkCalendarCard(
                month = state.workMonth,
                byDay = byDay,
                summary = summary,
                symbol = symbol,
                canGoNext = state.workMonth < thisMonth,
                onPrev = { scope.launch { state.shiftWorkMonth(-1) } },
                onNext = { scope.launch { state.shiftWorkMonth(1) } },
                onThisMonth = { scope.launch { state.setWorkMonth(Dates.today()) } },
                onDayClick = { date ->
                    overlay.show {
                        WorkDaySheet(
                            state = state,
                            date = date,
                            onDismiss = { overlay.dismiss() },
                        )
                    }
                },
            )
        }

        item(key = "work-footer") {
            CouiText(
                text = "收入 = 时长 ÷ 60 × 时薪，四舍五入到分。每笔记录保存当时的时薪，改默认时薪不影响历史。",
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp),
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textTertiary,
            )
        }
    }
}

/**
 * 主卡片：时薪一行、时长一行、哪天一行、金额与按钮一行。
 * 全部压进四行，是为了让下面的整月日历能在首屏露出来。
 */
@Composable
private fun QuickAddCard(state: PocketBoxAppState) {
    val scope = rememberCoroutineScope()
    val overlay = LocalCouiOverlay.current
    val toast = LocalToast.current
    val colors = CouiTheme.colors
    val symbol = state.settings.currencySymbol
    val today = remember { Dates.today() }

    var rateText by remember {
        mutableStateOf(
            state.settings.hourlyRateCents.takeIf { it > 0 }?.let { Money.plain(it) } ?: "",
        )
    }
    var date by remember { mutableStateOf(today) }
    var duration by remember { mutableStateOf(480) }
    var custom by remember { mutableStateOf(false) }
    var hourText by remember { mutableStateOf("8") }
    var minuteText by remember { mutableStateOf("00") }

    val rateCents = Money.parseToCents(rateText) ?: 0L
    val pay = WorkShift.payOf(duration, rateCents)
    val valid = rateCents > 0 && duration > 0

    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // ── 时薪
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText(
                    text = "时薪",
                    modifier = Modifier.width(40.dp),
                    style = CouiTheme.type.footnote,
                    color = colors.textSecondary,
                )
                CouiTextField(
                    value = rateText,
                    onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
                    placeholder = "25",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.weight(1f),
                )
                CouiText(
                    text = "元/时",
                    modifier = Modifier.padding(start = 8.dp),
                    style = CouiTheme.type.footnote,
                    color = colors.textSecondary,
                )
            }

            // ── 时长：一排到底，七个选项均分整行
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                durationPresets.forEach { preset ->
                    FitChip(
                        text = WorkTime.shortDuration(preset),
                        selected = !custom && duration == preset,
                        onClick = {
                            custom = false
                            duration = preset
                            hourText = (preset / 60).toString()
                            minuteText = (preset % 60).toString().padStart(2, '0')
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                FitChip(
                    text = "自定义",
                    selected = custom,
                    onClick = { custom = true },
                    modifier = Modifier.weight(1.5f),
                )
            }
            if (custom) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    CouiText("时", style = CouiTheme.type.footnote, color = colors.textSecondary)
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
                    CouiText("分", style = CouiTheme.type.footnote, color = colors.textSecondary)
                }
            }

            // ── 哪天：三天快选 + 任意日期
            val quickOffsets = listOf(0, 1, 2)
            val isQuickPick = quickOffsets.any { Dates.shiftDays(today, -it) == date }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                quickOffsets.forEach { offset ->
                    val day = Dates.shiftDays(today, -offset)
                    FitChip(
                        text = Dates.relativeDayLabel(day, today),
                        selected = date == day,
                        onClick = { date = day },
                        modifier = Modifier.weight(1f),
                    )
                }
                FitChip(
                    text = if (isQuickPick) "选日期" else shortDateLabel(date, today),
                    selected = !isQuickPick,
                    onClick = {
                        overlay.show {
                            DatePickSheet(
                                selected = date,
                                today = today,
                                onSelect = {
                                    date = it
                                    overlay.dismiss()
                                },
                                onDismiss = { overlay.dismiss() },
                            )
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }

            // ── 金额 + 记一笔：并排一行，省掉整块预览区
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    CouiText(
                        text = "${shortDateLabel(date, today)} · ${WorkTime.formatMinutes(duration)}",
                        style = CouiTheme.type.caption,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                    CouiText(
                        text = if (rateCents > 0) moneyNoDecimals(pay, symbol) else "先填时薪",
                        modifier = Modifier.padding(top = 1.dp),
                        style = CouiTheme.type.title2.copy(fontSize = 24.sp),
                        color = if (rateCents > 0) colors.textPrimary else colors.warning,
                        maxLines = 1,
                    )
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
                    // 不写死宽度：按钮宽度由「图标 + 4 个字 + 内边距」自己撑开，
                    // 固定宽会把「记一笔」压成「记一…」。
                    style = CouiButtonStyle.Large,
                    tone = if (valid) CouiButtonTone.Primary else CouiButtonTone.Default,
                    enabled = valid,
                    icon = CouiIcons.Plus,
                )
            }
        }
    }
}

/** 日历里显示什么：金额还是工时。 */
private enum class CalendarValue { MONEY, HOURS }

/**
 * 整月日历：一天一格，格子里是该天的金额或工时。
 * 点某一天弹出当天的班次明细，可以继续编辑或补一笔。
 */
@Composable
private fun WorkCalendarCard(
    month: LocalDate,
    byDay: Map<LocalDate, WorkDay>,
    summary: WorkSummary,
    symbol: String,
    canGoNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onThisMonth: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val colors = CouiTheme.colors
    val today = remember { Dates.today() }
    var value by remember { mutableStateOf(CalendarValue.MONEY) }

    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .silentClickable(onClick = onPrev),
                    contentAlignment = Alignment.Center,
                ) {
                    CouiIcon(CouiIcons.ChevronLeft, tint = colors.textSecondary, size = 16.dp)
                }
                CouiText(
                    text = Dates.monthLabel(month),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .clip(CircleShape)
                        .silentClickable(onClick = onThisMonth),
                    style = CouiTheme.type.headline.copy(fontSize = 16.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .silentClickable(enabled = canGoNext, onClick = onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    CouiIcon(
                        CouiIcons.ChevronRight,
                        tint = if (canGoNext) colors.textSecondary else colors.textTertiary.copy(alpha = 0.4f),
                        size = 16.dp,
                    )
                }
                ValueToggle(
                    money = value == CalendarValue.MONEY,
                    onSelect = { money -> value = if (money) CalendarValue.MONEY else CalendarValue.HOURS },
                )
            }

            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { weekday ->
                    CouiText(
                        text = weekday,
                        modifier = Modifier.weight(1f),
                        style = CouiTheme.type.caption.copy(fontSize = 10.sp),
                        color = colors.textTertiary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }

            val first = Dates.startOfMonth(month)
            val leading = workWeekdayIndex(first)
            val total = Dates.daysInMonth(month)
            val rows = (leading + total + 6) / 7
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val day = row * 7 + col - leading + 1
                        if (day in 1..total) {
                            val date = LocalDate(month.year, month.monthNumber, day)
                            CalendarCell(
                                day = day,
                                date = date,
                                today = today,
                                dayData = byDay[date],
                                value = value,
                                modifier = Modifier.weight(1f),
                                onClick = { onDayClick(date) },
                            )
                        } else {
                            Box(Modifier.weight(1f).height(36.dp))
                        }
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(1.dp)
                    .background(colors.separator),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiText(
                    text = if (summary.days == 0) {
                        "这个月还没有记录"
                    } else {
                        "出勤 ${summary.days} 天 · ${WorkTime.formatMinutes(summary.minutes)}"
                    },
                    modifier = Modifier.weight(1f),
                    style = CouiTheme.type.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                CouiText(
                    text = if (summary.days == 0) "" else moneyNoDecimals(summary.payCents, symbol),
                    style = CouiTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 一个日历格：上面日号，下面当天的金额或工时。有空隙但不抢眼。 */
@Composable
private fun CalendarCell(
    day: Int,
    date: LocalDate,
    today: LocalDate,
    dayData: WorkDay?,
    value: CalendarValue,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = CouiTheme.colors
    val isToday = date == today
    val isFuture = date.toEpochDays() > today.toEpochDays()
    val recorded = dayData?.takeIf { it.payCents > 0 || it.minutes > 0 }

    Box(
        modifier = modifier
            .height(36.dp)
            .padding(1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (recorded != null) colors.accentContainer.copy(alpha = 0.45f) else Color.Transparent)
            .silentClickable(enabled = !isFuture, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CouiText(
                text = day.toString(),
                style = CouiTheme.type.caption.copy(
                    fontSize = 11.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                ),
                color = when {
                    isFuture -> colors.textTertiary.copy(alpha = 0.5f)
                    isToday -> colors.accent
                    else -> colors.textPrimary
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            if (recorded != null) {
                CouiText(
                    text = if (value == CalendarValue.MONEY) {
                        Money.compact(recorded.payCents)
                    } else {
                        WorkTime.clock(recorded.minutes)
                    },
                    style = CouiTheme.type.caption.copy(fontSize = 9.5.sp),
                    color = colors.accent,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            } else {
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** 「金额 / 工时」两段小开关，压到 26dp 高，塞进日历表头右侧。 */
@Composable
private fun ValueToggle(money: Boolean, onSelect: (Boolean) -> Unit) {
    val colors = CouiTheme.colors
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(colors.field),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(true to "金额", false to "工时").forEach { (key, label) ->
            val selected = key == money
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.accentContainer else Color.Transparent)
                    .silentClickable { onSelect(key) }
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                CouiText(
                    text = label,
                    style = CouiTheme.type.caption.copy(
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = if (selected) colors.accent else colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 选任意一天：一个月历，选中即回填并关闭。 */
@Composable
private fun DatePickSheet(
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    com.pocketbox.core.designsystem.CouiSheet(
        title = "记在哪天",
        onClose = onDismiss,
    ) {
        MiniCalendar(
            selected = selected,
            today = today,
            onSelect = onSelect,
        )
        Box(Modifier.height(12.dp))
    }
}

/** 收入不显示两位小数：工时按分钟计，分位基本是噪声。 */
private fun moneyNoDecimals(cents: Long, symbol: String): String =
    Money.format(cents, symbol, showDecimals = false)

/** 今天 / 昨天 / 前天用相对说法，其余用「12月1日」。 */
private fun shortDateLabel(date: LocalDate, today: LocalDate): String {
    val diff = today.toEpochDays() - date.toEpochDays()
    return when (diff) {
        0 -> "今天"
        1 -> "昨天"
        2 -> "前天"
        else -> "${date.monthNumber}月${date.dayOfMonth}日"
    }
}

/** 周一 = 0 … 周日 = 6。 */
private fun workWeekdayIndex(date: LocalDate): Int = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> 0
    DayOfWeek.TUESDAY -> 1
    DayOfWeek.WEDNESDAY -> 2
    DayOfWeek.THURSDAY -> 3
    DayOfWeek.FRIDAY -> 4
    DayOfWeek.SATURDAY -> 5
    else -> 6
}
