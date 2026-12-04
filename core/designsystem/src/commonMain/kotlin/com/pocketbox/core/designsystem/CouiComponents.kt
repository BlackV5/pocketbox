package com.pocketbox.core.designsystem

import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TabRow as MiuixTabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults

/**
 * 文字统一走 Miuix 的 [MiuixText]：它自带上游字阶兜底与省略号处理，
 * 这样行内文字、行标题、按钮文字不会出现两套行高。
 */
@Composable
fun CouiText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = CouiTheme.type.body,
    color: Color = CouiTheme.colors.textPrimary,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign = TextAlign.Start,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    MiuixText(
        text = text,
        modifier = modifier,
        color = color,
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign,
        letterSpacing = letterSpacing,
    )
}

/** 行在分组卡片中的位置，决定是否画上分隔线。 */
@Immutable
data class CardListPosition(val isFirst: Boolean, val isLast: Boolean) {
    val isSingle: Boolean get() = isFirst && isLast

    companion object {
        val Single = CardListPosition(true, true)
        val First = CardListPosition(true, false)
        val Middle = CardListPosition(false, false)
        val Last = CardListPosition(false, true)
    }
}

fun cardListPositionOf(index: Int, count: Int): CardListPosition =
    CardListPosition(isFirst = index == 0, isLast = index == count - 1)

/** 分组卡片直接复用 Miuix 的卡片：16dp 圆角、卡片面色、按下有轻微缩放反馈。 */
@Composable
fun GroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    MiuixCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = MiuixCardDefaults.CornerRadius,
        insideMargin = PaddingValues(0.dp),
        content = content,
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    CouiText(
        text = text,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
        style = CouiTheme.type.footnote,
        color = CouiTheme.colors.textSecondary,
    )
}

/** 分组下的说明文字：卡片 16dp + 卡片内 16dp = 32dp 中缝，全应用只有这一种缩进。 */
@Composable
fun SectionFooter(text: String, modifier: Modifier = Modifier) {
    CouiText(
        text = text,
        modifier = modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 2.dp),
        style = CouiTheme.type.footnote,
        color = CouiTheme.colors.textTertiary,
    )
}

@Composable
fun IconTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = CouiTheme.dimens.iconTile,
    container: Color = tint.copy(alpha = if (CouiTheme.colors.isDark) 0.22f else 0.13f),
) {
    Box(
        modifier = modifier
            .size(size)
            .background(container, CouiSquircleShape(size * 0.32f)),
        contentAlignment = Alignment.Center,
    ) {
        CouiIcon(icon = icon, tint = tint, size = size * 0.55f)
    }
}

/**
 * 列表行 = Miuix [BasicComponent] + 一层点击外壳。
 *
 * 外壳负责长按（上游没有 onLongPress 参数），行本身仍由 BasicComponent 排版，
 * 所以标题 / 副标题 / 左右插槽的间距与设置页其它行完全一致。
 */
@Composable
fun CouiRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    position: CardListPosition = CardListPosition.Single,
    showArrow: Boolean = false,
    enabled: Boolean = true,
    titleColor: Color = CouiTheme.colors.textPrimary,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = CouiTheme.colors
    val dimens = CouiTheme.dimens
    val interaction = remember { MutableInteractionSource() }
    val indication: Indication = LocalIndication.current

    Column(Modifier.fillMaxWidth()) {
        if (!position.isFirst) {
            val inset = if (leading != null) 16.dp + dimens.iconTile + 14.dp else 16.dp
            Box(
                Modifier
                    .padding(start = inset, end = 16.dp)
                    .fillMaxWidth()
                    .height(dimens.hairline)
                    .background(colors.separator),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = interaction,
                    indication = indication,
                    enabled = enabled && (onClick != null || onLongClick != null),
                    onClick = { onClick?.invoke() },
                    onLongClick = onLongClick,
                ),
        ) {
            BasicComponent(
                title = title,
                titleColor = BasicComponentDefaults.titleColor(color = titleColor),
                summary = subtitle?.takeIf { it.isNotBlank() },
                startAction = leading,
                endActions = {
                    if (trailing != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            content = trailing,
                        )
                    }
                    if (showArrow) {
                        CouiIcon(
                            icon = CouiIcons.ChevronRight,
                            tint = colors.textTertiary,
                            size = 16.dp,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                },
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                enabled = enabled,
            )
        }
    }
}

/** 开关直接用 Miuix 的：拖动、震动反馈、深色下的轨道色都已经处理过。 */
@Composable
fun CouiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MiuixSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
fun CouiCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    enabled: Boolean = true,
) {
    MiuixCheckbox(
        state = if (checked) ToggleableState.On else ToggleableState.Off,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        enabled = enabled,
    )
}

enum class CouiButtonStyle { Large, Small, Link }

enum class CouiButtonTone { Default, Primary, Danger }

@Composable
fun CouiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: CouiButtonStyle = CouiButtonStyle.Large,
    tone: CouiButtonTone = CouiButtonTone.Primary,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val colors = CouiTheme.colors
    val container = when {
        !enabled -> colors.textTertiary.copy(alpha = 0.18f)
        tone == CouiButtonTone.Primary -> colors.accent
        tone == CouiButtonTone.Danger -> colors.danger.copy(alpha = if (colors.isDark) 0.2f else 0.1f)
        else -> colors.field
    }
    val content = when {
        !enabled -> colors.textTertiary
        tone == CouiButtonTone.Primary -> colors.onAccent
        tone == CouiButtonTone.Danger -> colors.danger
        else -> colors.accent
    }
    val height = when (style) {
        CouiButtonStyle.Large -> 46.dp
        CouiButtonStyle.Small -> 34.dp
        CouiButtonStyle.Link -> 34.dp
    }
    val textStyle = when (style) {
        CouiButtonStyle.Large -> CouiTheme.type.bodyStrong.copy(fontSize = 16.sp)
        CouiButtonStyle.Small -> CouiTheme.type.footnote.copy(
            fontSize = 14.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        )
        CouiButtonStyle.Link -> CouiTheme.type.footnote.copy(
            fontSize = 14.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        )
    }
    val corner = when (style) {
        CouiButtonStyle.Large -> 16.dp
        CouiButtonStyle.Small -> 12.dp
        CouiButtonStyle.Link -> 10.dp
    }
    val horizontal = when (style) {
        CouiButtonStyle.Large -> 22.dp
        CouiButtonStyle.Small -> 12.dp
        CouiButtonStyle.Link -> 10.dp
    }

    MiuixButton(
        onClick = onClick,
        modifier = modifier.height(height),
        enabled = enabled,
        cornerRadius = corner,
        minWidth = 0.dp,
        minHeight = height,
        colors = ButtonDefaults.buttonColors(
            color = if (style == CouiButtonStyle.Link) Color.Transparent else container,
            disabledColor = Color.Transparent,
            contentColor = content,
            disabledContentColor = content,
        ),
        insideMargin = PaddingValues(horizontal = horizontal, vertical = 0.dp),
    ) {
        if (icon != null) {
            CouiIcon(
                icon = icon,
                tint = content,
                size = if (style == CouiButtonStyle.Large) 18.dp else 15.dp,
                modifier = Modifier.padding(end = 6.dp),
            )
        }
        CouiText(text = text, style = textStyle, color = content, maxLines = 1)
    }
}

/**
 * 分段控件 = Miuix [MiuixTabRow]。
 *
 * 上游的滑块、间距、按下反馈都是 HyperOS 原生那一套，不需要自己维护动画状态；
 * maxWidth 传无限大是为了让少数几段均分整行宽度（上游默认限制在 98dp 内，会缩成靠左的一小截）。
 *
 * 配色显式给出，不再吃上游默认值：默认的「选中 = 卡片色」在浅色卡片里几乎看不出选中，
 * 现在选中段是强调色实底 + onAccent 文字，未选中是灰底 + 次要文字，一眼能分辨。
 * 轨道与滑块都是 10dp 圆角的矩形（36dp 高），读起来是「圆角矩形」而不是胶囊。
 */
@Composable
fun <T> CouiSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: (T) -> String,
) {
    val colors = CouiTheme.colors
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val radius = 10.dp
    MiuixTabRow(
        tabs = options.map { label(it) },
        selectedTabIndex = selectedIndex,
        onTabSelected = { index -> options.getOrNull(index)?.let(onSelect) },
        // 轨道铺满整行且是直角，裁一层圆角才能和内部滑块对齐
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(radius)),
        colors = TabRowDefaults.tabRowColors(
            backgroundColor = colors.field,
            contentColor = colors.textSecondary,
            selectedBackgroundColor = colors.accent,
            selectedContentColor = colors.onAccent,
        ),
        maxWidth = Dp.Infinity,
        height = 36.dp,
        cornerRadius = radius,
    )
}

@Composable
fun CouiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    textStyle: TextStyle = CouiTheme.type.body,
) {
    MiuixTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        insideMargin = DpSize(16.dp, 12.dp),
        cornerRadius = 12.dp,
        label = placeholder,
        useLabelAsPlaceholder = true,
        textStyle = textStyle,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        maxLines = if (singleLine) 1 else maxLines,
    )
}

enum class StatusTone { Neutral, Accent, Success, Warning, Danger }

@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: StatusTone = StatusTone.Neutral,
) {
    val colors = CouiTheme.colors
    val tint = when (tone) {
        StatusTone.Neutral -> colors.textSecondary
        StatusTone.Accent -> colors.accent
        StatusTone.Success -> colors.success
        StatusTone.Warning -> colors.warning
        StatusTone.Danger -> colors.danger
    }
    Box(
        modifier = modifier
            .background(tint.copy(alpha = if (colors.isDark) 0.22f else 0.12f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        CouiText(
            text = text,
            style = CouiTheme.type.caption.copy(fontSize = 11.sp),
            color = tint,
            maxLines = 1,
        )
    }
}
