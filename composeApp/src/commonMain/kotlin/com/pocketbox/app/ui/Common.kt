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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.designsystem.floatingHalo
import kotlinx.coroutines.delay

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
