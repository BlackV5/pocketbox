package com.pocketbox.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiShapes
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.designsystem.floatingHalo
import com.pocketbox.core.designsystem.silentClickable
import com.pocketbox.core.model.Dates
import kotlinx.coroutines.delay
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** 轻量提示条：不抢焦点、不遮导航，2.4 秒自动消失。 */
class ToastState {
    var message by mutableStateOf("")
        private set
    var visible by mutableStateOf(false)
        private set

    fun show(text: String) {
        message = text
        visible = true
    }

    fun dismiss() {
        visible = false
    }
}

val LocalToast = compositionLocalOf { ToastState() }

@Composable
fun ToastHost(state: ToastState, modifier: Modifier = Modifier) {
    LaunchedEffect(state.message, state.visible) {
        if (state.visible) {
            delay(2400)
            state.dismiss()
        }
    }
    AnimatedVisibility(
        visible = state.visible,
        modifier = modifier,
        enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 2 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 },
    ) {
        Box(
            modifier = Modifier
                // 提示条用深色实心圆角块（Miuix Snackbar 的取值）：浅色主题下白色玻璃会和页面糊成一片，
                // 点完按钮只看到一个「白框」，既不像提示也看不清文字。
                .floatingHalo(RoundedCornerShape(14.dp), elevation = 16.dp)
                .background(
                    color = if (CouiTheme.colors.isDark) Color(0xF23C3F46) else Color(0xF2222429),
                    shape = RoundedCornerShape(14.dp),
                )
                .padding(horizontal = 18.dp, vertical = 11.dp),
        ) {
            CouiText(
                text = state.message,
                style = CouiTheme.type.footnote,
                color = Color(0xFFF5F6F8),
                maxLines = 2,
            )
        }
    }
}

/** 数字键盘：记账不用系统输入法，避免键盘挤压布局与小数点输入歧义。 */
@Composable
fun NumericKeypad(
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 48.dp,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(".", "0", "⌫"),
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { key ->
                    val isBackspace = key == "⌫"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight)
                            .background(
                                if (isBackspace) CouiTheme.colors.field.copy(alpha = 0.5f) else CouiTheme.colors.field,
                                CircleShape,
                            )
                            .couiClickable(shape = CircleShape) {
                                if (isBackspace) onBackspace() else onKey(key)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isBackspace) {
                            CouiIcon(
                                icon = CouiIcons.ChevronLeft,
                                tint = CouiTheme.colors.textSecondary,
                                size = 18.dp,
                            )
                        } else {
                            CouiText(
                                text = key,
                                style = CouiTheme.type.title2.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = CouiTheme.colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 选择芯片：用于分类、账户、日期这类「少量互斥选项」。 */
@Composable
fun SelectChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: Boolean = false,
) {
    val colors = CouiTheme.colors
    Row(
        modifier = modifier
            .height(36.dp)
            .background(
                if (selected) colors.accentContainer else colors.field,
                CircleShape,
            )
            .couiClickable(shape = CircleShape, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (leadingIcon) {
            Box(
                Modifier
                    .width(6.dp)
                    .height(6.dp)
                    .background(if (selected) colors.accent else colors.textTertiary, CircleShape),
            )
            Box(Modifier.width(6.dp))
        }
        CouiText(
            text = text,
            style = CouiTheme.type.footnote.copy(
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
            color = if (selected) colors.accent else colors.textSecondary,
            maxLines = 1,
        )
    }
}

/**
 * 一排到底的紧凑芯片：字号和左右留白都压小一档，
 * 让 7 个选项在 360dp 宽的手机上也能挤进一行，不必折成两行。
 * 文字仍可能放不下，用 [Modifier.weight] 均分后超出会被省略号截断，不会撑开行高。
 */
@Composable
fun FitChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiTheme.colors
    Box(
        modifier = modifier
            .height(32.dp)
            .background(if (selected) colors.accentContainer else colors.field, CircleShape)
            .couiClickable(shape = CircleShape, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        CouiText(
            text = text,
            style = CouiTheme.type.caption.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
            color = if (selected) colors.accent else colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * 极简月历：周一为一周之首，未来日期不可选。
 * 记账的「日期」和工时的「选日期」共用它，做成内联面板而不是浮层，
 * 避免和编辑 Sheet 抢手势与层级。
 */
@Composable
fun MiniCalendar(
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
        val leading = weekdayIndex(firstOfMonth)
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
private fun weekdayIndex(date: LocalDate): Int = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> 0
    DayOfWeek.TUESDAY -> 1
    DayOfWeek.WEDNESDAY -> 2
    DayOfWeek.THURSDAY -> 3
    DayOfWeek.FRIDAY -> 4
    DayOfWeek.SATURDAY -> 5
    else -> 6
}
