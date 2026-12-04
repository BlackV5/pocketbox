package com.pocketbox.app.ui.work

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.FitChip
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiRow
import com.pocketbox.core.designsystem.CouiSheet
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTextField
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.LocalCouiOverlay
import com.pocketbox.core.designsystem.cardListPositionOf
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.Money
import com.pocketbox.core.model.WorkShift
import com.pocketbox.core.model.WorkTime
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** 常见班次长度，与主卡片保持一致。 */
private val sheetDurationPresets = listOf(60, 120, 240, 480, 600, 720)

/**
 * 补录 / 编辑一段工时。
 *
 * 输入分为「哪天」「几点开工」「干多久」三块，时长是主角 —— 小时工记的是总量，
 * 不是精确到秒的起止。开工时刻只影响列表显示和跨夜判断，默认 09:00。
 * [initialDate] 用于「从日历某天点进来补一笔」，为空时用今天。
 */
@Composable
fun WorkShiftSheet(
    state: PocketBoxAppState,
    editing: WorkShift?,
    onDismiss: () -> Unit,
    initialDate: LocalDate? = null,
) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val symbol = state.settings.currencySymbol
    val now = Dates.nowMillis()

    var date by remember {
        mutableStateOf(
            editing?.let { Dates.toLocalDate(it.startedAt) } ?: initialDate ?: Dates.today(),
        )
    }
    var startText by remember {
        mutableStateOf(editing?.let { Dates.timeLabel(it.startedAt) } ?: "09:00")
    }
    var duration by remember {
        mutableStateOf(editing?.let { it.paidMinutes(now) } ?: 480)
    }
    var custom by remember { mutableStateOf(editing?.let { it.paidMinutes(now) !in sheetDurationPresets } ?: false) }
    var hourText by remember { mutableStateOf(((editing?.paidMinutes(now) ?: 480) / 60).toString()) }
    var minuteText by remember {
        mutableStateOf(((editing?.paidMinutes(now) ?: 480) % 60).toString().padStart(2, '0'))
    }
    var rateText by remember {
        val initial = editing?.hourlyRateCents ?: state.settings.hourlyRateCents
        mutableStateOf(if (initial > 0) Money.plain(initial) else "")
    }
    var note by remember { mutableStateOf(editing?.note.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }

    val start = parseClock(startText)
    val rateCents = Money.parseToCents(rateText)
    val pay = WorkShift.payOf(duration, rateCents ?: 0L)
    val valid = start != null && duration > 0 && rateCents != null && rateCents > 0

    CouiSheet(
        title = if (editing == null) "补录工时" else "编辑工时",
        onClose = onDismiss,
        footer = {
            if (confirmDelete && editing != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CouiButton(
                        text = "取消",
                        onClick = { confirmDelete = false },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Large,
                        tone = CouiButtonTone.Default,
                    )
                    CouiButton(
                        text = "确认删除",
                        onClick = {
                            scope.launch {
                                state.deleteShift(editing.id)
                                toast.show("已删除这段工时")
                            }
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Large,
                        tone = CouiButtonTone.Danger,
                    )
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (editing != null) {
                        CouiButton(
                            text = "删除",
                            onClick = { confirmDelete = true },
                            modifier = Modifier.width(96.dp),
                            style = CouiButtonStyle.Large,
                            tone = CouiButtonTone.Danger,
                        )
                    }
                    CouiButton(
                        text = if (editing == null) "保存" else "保存修改",
                        onClick = {
                            val clock = start
                            if (clock != null) {
                                scope.launch {
                                    if (rateCents != null && rateCents != state.settings.hourlyRateCents) {
                                        state.setHourlyRate(rateCents)
                                    }
                                    state.saveShift(
                                        WorkShift.of(
                                            date = date,
                                            startHour = clock.first,
                                            startMinute = clock.second,
                                            durationMinutes = duration,
                                            hourlyRateCents = rateCents ?: 0L,
                                            note = note.trim(),
                                            id = editing?.id ?: 0L,
                                        ),
                                    )
                                    if (Dates.startOfMonth(date) != state.workMonth) state.setWorkMonth(date)
                                    toast.show("已保存 ${WorkTime.formatMinutes(duration)}")
                                }
                                onDismiss()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Large,
                        tone = if (valid) CouiButtonTone.Primary else CouiButtonTone.Default,
                        enabled = valid,
                    )
                }
            }
        },
    ) {
        CouiText("日期", style = CouiTheme.type.caption, color = CouiTheme.colors.textSecondary)
        DateStepper(
            date = date,
            onPrev = { date = Dates.shiftDays(date, -1) },
            onNext = { date = Dates.shiftDays(date, 1) },
            onToday = { date = Dates.today() },
        )

        CouiText(
            text = "几点开工",
            modifier = Modifier.padding(top = 18.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiTextField(
                value = startText,
                // 数字键盘上没有冒号，直接按 0900 自动补成 09:00
                onValueChange = { startText = formatClockInput(it) },
                placeholder = "09:00",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.width(120.dp),
            )
            CouiText(
                text = if (start == null) {
                    "写成 09:00 这样"
                } else {
                    "结束 ${endLabel(start, duration)}"
                },
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textTertiary,
            )
        }

        CouiText(
            text = "工作时长",
            modifier = Modifier.padding(top = 18.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            sheetDurationPresets.forEach { preset ->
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
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiTextField(
                    value = hourText,
                    onValueChange = { text ->
                        hourText = text.filter { it.isDigit() }.take(2)
                        duration = (hourText.toIntOrNull() ?: 0) * 60 + (minuteText.toIntOrNull() ?: 0)
                    },
                    placeholder = "8",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
                CouiText("时", style = CouiTheme.type.body, color = CouiTheme.colors.textSecondary)
                CouiTextField(
                    value = minuteText,
                    onValueChange = { text ->
                        minuteText = text.filter { it.isDigit() }.take(2)
                        duration = (hourText.toIntOrNull() ?: 0) * 60 + (minuteText.toIntOrNull() ?: 0)
                    },
                    placeholder = "00",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f),
                )
                CouiText("分", style = CouiTheme.type.body, color = CouiTheme.colors.textSecondary)
            }
        }

        CouiText(
            text = "时薪",
            modifier = Modifier.padding(top = 20.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        CouiTextField(
            value = rateText,
            onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' }.take(8) },
            placeholder = "每小时 $symbol 25",
            keyboardType = KeyboardType.Decimal,
            modifier = Modifier.padding(top = 6.dp),
        )

        GroupCard(Modifier.padding(top = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    CouiText("这段收入", style = CouiTheme.type.caption, color = CouiTheme.colors.textSecondary)
                    CouiText(
                        text = Money.format(pay, symbol),
                        modifier = Modifier.padding(top = 2.dp),
                        style = CouiTheme.type.headline,
                        color = CouiTheme.colors.accent,
                    )
                }
                CouiText(
                    text = "${WorkTime.formatMinutes(duration)} × ${if (rateCents != null) "$symbol${Money.plain(rateCents)}" else "—"}/时",
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.textTertiary,
                )
            }
        }

        CouiText(
            text = "备注",
            modifier = Modifier.padding(top = 18.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        CouiTextField(
            value = note,
            onValueChange = { if (it.length <= 30) note = it },
            placeholder = "哪个店 / 哪条线，方便以后对账",
            modifier = Modifier.padding(top = 6.dp),
        )
        Box(Modifier.height(10.dp))
    }
}

@Composable
private fun DateStepper(
    date: LocalDate,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val colors = CouiTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(colors.field, CircleShape)
                .couiClickable(shape = CircleShape, onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) {
            CouiIcon(CouiIcons.ChevronLeft, tint = colors.textSecondary, size = 16.dp)
        }
        Box(
            modifier = Modifier.weight(1f).couiClickable(shape = CircleShape, onClick = onToday),
            contentAlignment = Alignment.Center,
        ) {
            CouiText(
                text = Dates.dayLabel(date),
                style = CouiTheme.type.body,
                color = colors.textPrimary,
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(colors.field, CircleShape)
                .couiClickable(shape = CircleShape, onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            CouiIcon(CouiIcons.ChevronRight, tint = colors.textSecondary, size = 16.dp)
        }
    }
}

/** 开工时刻 + 时长 -> "17:00"（跨夜则 "次日 01:00"）。 */
private fun endLabel(start: Pair<Int, Int>, durationMinutes: Int): String {
    val total = (start.first * 60 + start.second + durationMinutes).coerceAtLeast(0)
    val dayLater = total / (24 * 60)
    val minutesInDay = total % (24 * 60)
    val clock = "${(minutesInDay / 60).toString().padStart(2, '0')}:" +
        "${(minutesInDay % 60).toString().padStart(2, '0')}"
    return if (dayLater > 0) "次日 $clock" else clock
}

/**
 * 数字键盘输入 930 / 0930 / 09:30 都归一成 09:30。
 * 不做「自动跳到下一格」那种花活：光标位置一乱，改时间反而更费劲。
 */
private fun formatClockInput(raw: String): String {
    val digits = raw.filter { it.isDigit() }.take(4)
    return if (digits.length <= 2) digits else digits.take(2) + ":" + digits.drop(2)
}

private fun parseClock(text: String): Pair<Int, Int>? {
    val match = Regex("^(\\d{1,2})[:：](\\d{2})$").find(text.trim()) ?: return null
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour to minute
}

/**
 * 某一天的班次明细。日历里点一天就弹它：可以改某一段、删某一段，
 * 也能直接「在这天补一笔」—— 补录时日期已经填好，不用再拨。
 */
@Composable
fun WorkDaySheet(
    state: PocketBoxAppState,
    date: LocalDate,
    onDismiss: () -> Unit,
) {
    val overlay = LocalCouiOverlay.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val colors = CouiTheme.colors
    val symbol = state.settings.currencySymbol
    val now = Dates.nowMillis()
    val shifts = remember(state.workShifts, date) {
        state.workShifts
            .filter { Dates.toLocalDate(it.startedAt) == date }
            .sortedBy { it.startedAt }
    }
    val minutes = shifts.sumOf { it.paidMinutes(now) }
    val pay = shifts.sumOf { it.payCents(now) }

    CouiSheet(
        title = Dates.dayLabel(date),
        onClose = onDismiss,
        footer = {
            CouiButton(
                text = "在这天补一笔",
                onClick = {
                    overlay.show {
                        WorkShiftSheet(
                            state = state,
                            editing = null,
                            onDismiss = { overlay.dismiss() },
                            initialDate = date,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                style = CouiButtonStyle.Large,
                icon = CouiIcons.Plus,
            )
        },
    ) {
        if (shifts.isEmpty()) {
            CouiText(
                text = "这天还没有记录",
                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                style = CouiTheme.type.footnote,
                color = CouiTheme.colors.textTertiary,
                textAlign = TextAlign.Center,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiText(
                    text = "${shifts.size} 段 · ${WorkTime.formatMinutes(minutes)}",
                    modifier = Modifier.weight(1f),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.textSecondary,
                )
                CouiText(
                    text = Money.format(pay, symbol, showDecimals = false),
                    style = CouiTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
                    color = CouiTheme.colors.textPrimary,
                )
            }
            GroupCard {
                shifts.forEachIndexed { index, shift ->
                    CouiRow(
                        title = WorkTime.rangeLabel(shift.startedAt, shift.endedAt),
                        subtitle = buildString {
                            append(WorkTime.formatMinutes(shift.paidMinutes(now)))
                            append(" · ")
                            append(Money.format(shift.hourlyRateCents, symbol, showDecimals = false))
                            append("/时")
                            if (shift.note.isNotBlank()) append(" · ${shift.note}")
                        },
                        position = cardListPositionOf(index, shifts.size),
                        trailing = {
                            CouiText(
                                text = Money.format(shift.payCents(now), symbol, showDecimals = false),
                                style = CouiTheme.type.body,
                                color = colors.textPrimary,
                            )
                            // 直接删：这条路径以前要点「格子 → 记录 → 编辑 → 删除 → 确认」五下，
                            // 现在从当天明细一步就能删掉，误删了重新补一笔也就两下。
                            Box(
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .size(32.dp)
                                    .background(colors.danger.copy(alpha = 0.1f), CircleShape)
                                    .couiClickable(shape = CircleShape) {
                                        scope.launch {
                                            state.deleteShift(shift.id)
                                            toast.show("已删除 ${WorkTime.formatMinutes(shift.paidMinutes(now))}")
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                CouiIcon(CouiIcons.Trash, tint = colors.danger, size = 15.dp)
                            }
                        },
                        onClick = {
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
        Box(Modifier.height(12.dp))
    }
}
