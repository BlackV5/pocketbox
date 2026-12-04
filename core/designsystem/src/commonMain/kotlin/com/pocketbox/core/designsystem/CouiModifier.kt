package com.pocketbox.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * COUI 按压反馈：整个控件在自己的可见形状内轻微缩小，并叠加一层极淡的高光。
 * 顺序必须是 graphicsLayer → clip → draw → clickable，否则会出现方形按压蒙版。
 */
@Composable
fun Modifier.couiClickable(
    shape: Shape = CircleShape,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
): Modifier {
    if (onClick == null && onLongClick == null) return this
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.972f else 1f,
        animationSpec = spring(dampingRatio = 0.44f, stiffness = 900f),
        label = "couiPressScale",
    )
    val highlight by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "couiPressHighlight",
    )
    val tint = CouiTheme.colors.textPrimary

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .drawWithContent {
            drawContent()
            if (highlight > 0.001f) {
                drawRect(color = tint.copy(alpha = 0.07f * highlight))
            }
        }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick?.let {
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    it()
                }
            },
            onClick = { onClick?.invoke() },
        )
}

/**
 * 玻璃浮层：液态玻璃材质。
 *
 * 三层叠出来：底色是「顶部亮、底部略暗」的竖向渐变（玻璃的透光厚度），
 * 上面一层从左上方斜射的白色高光（折射的那道光），底沿一层极淡暗边（压出边界），
 * 最后 0.9dp 的高光描边收边。
 *
 * 说明：Compose 在同一个窗口里拿不到「背后的内容」去采样，所以这里做的是材质模拟，
 * 不是真正的背景模糊。页面底色的渐变（CouiColors.pageSheen）就是为它准备的透光层，
 * 两者叠在一起看，才是 HyperOS 那种半透明玻璃的手感。
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = CircleShape,
    tint: Color = CouiTheme.colors.glass,
    halo: Boolean = true,
    topHighlight: Boolean = true,
): Modifier {
    val colors = CouiTheme.colors
    val highlight = colors.glassHighlight
    var modifier: Modifier = if (halo) floatingHalo(shape) else this
    modifier = modifier
        .clip(shape)
        .background(
            Brush.verticalGradient(
                0f to tint,
                0.62f to tint.copy(alpha = (tint.alpha * 0.96f).coerceAtLeast(0.5f)),
                1f to tint.copy(alpha = (tint.alpha * 0.86f).coerceAtLeast(0.42f)),
            ),
        )
        .drawWithContent {
            drawContent()
            // 左上 -> 右下的斜射高光
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        highlight.copy(alpha = highlight.alpha * 0.55f),
                        Color.Transparent,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width * 0.85f, size.height * 0.95f),
                ),
            )
            // 底沿暗边：没有它，玻璃会显得像一张贴纸
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        colors.shadow.copy(alpha = colors.shadow.alpha * 0.4f),
                    ),
                    startY = size.height * 0.68f,
                    endY = size.height,
                ),
            )
        }
    if (topHighlight) {
        modifier = modifier.border(
            width = 0.9.dp,
            brush = Brush.verticalGradient(
                listOf(highlight, highlight.copy(alpha = 0.06f)),
            ),
            shape = shape,
        )
    }
    return modifier
}

/**
 * 柔和投影：用多层轮廓叠出「下移、低对比」的柔光。
 * 刻意不用 Modifier.shadow——平台投影是独立的图层，控件在按压缩放动画中
 * 会让该图层重绘不及时，浅色主题下表现为残留一圈方形/异形白框。
 *
 * 性能：超椭圆的 outline 每帧重建代价很高（导航胶囊 + 浮动按钮 + Toast 每帧要建十几个 Path），
 * 所以按「shape 实例 + 尺寸」缓存，稳定后只剩纯绘制。
 */
@Composable
fun Modifier.floatingHalo(shape: Shape, elevation: Dp = 14.dp): Modifier {
    val shadowColor = CouiTheme.colors.shadow
    val spread = with(LocalDensity.current) { elevation.toPx() * 0.5f }
    val cache = remember { OutlineCache() }
    return this.drawBehind {
        val layers = 3
        for (layer in layers downTo 1) {
            val grow = spread * layer / layers
            val alpha = (shadowColor.alpha * 0.26f * (1f - layer.toFloat() / (layers + 2f)))
                .coerceAtLeast(0.02f)
            // 向下偏移一点，模拟光源在上方
            translate(left = -grow, top = -grow + spread * 0.28f) {
                val grown = Size(size.width + grow * 2f, size.height + grow * 2f)
                drawOutlineLayers(
                    outline = cache.outline(shape, grown, layoutDirection, this),
                    color = shadowColor,
                    alpha = alpha,
                )
            }
        }
    }
}

/** 同一处浮层的尺寸是稳定的，缓存命中后不再构造 Path。 */
private class OutlineCache {
    private var cachedShape: Shape? = null
    private var cachedWidth = Float.NaN
    private var cachedHeight = Float.NaN
    private var cached: androidx.compose.ui.graphics.Outline? = null

    fun outline(
        shape: Shape,
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): androidx.compose.ui.graphics.Outline {
        val hit = cached
        if (hit != null &&
            cachedShape == shape &&
            cachedWidth == size.width &&
            cachedHeight == size.height
        ) {
            return hit
        }
        val created = shape.createOutline(size, layoutDirection, density)
        cachedShape = shape
        cachedWidth = size.width
        cachedHeight = size.height
        cached = created
        return created
    }
}

/** 卡片：不透明表面 + 超椭圆圆角，没有投影（Miuix 卡片同样不浮起来）。 */
@Composable
fun Modifier.couiCard(shape: Shape = CouiSquircleShape(16.dp)): Modifier {
    val color = CouiTheme.colors.card
    return this.clip(shape).background(color)
}

/** 手势目标用：不产生涟漪，只消费事件。 */
fun Modifier.silentClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.pointerInput(enabled) {
        if (enabled) {
            detectTapGestures(onTap = { onClick() })
        }
    }

/** 按 Outline 的实际类型着色，避免依赖版本差异较大的 drawOutline 扩展。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOutlineLayers(
    outline: androidx.compose.ui.graphics.Outline,
    color: Color,
    alpha: Float,
) {
    when (outline) {
        is androidx.compose.ui.graphics.Outline.Rectangle ->
            drawRect(color = color, topLeft = outline.rect.topLeft, size = outline.rect.size, alpha = alpha)

        is androidx.compose.ui.graphics.Outline.Rounded ->
            drawRoundRect(
                color = color,
                topLeft = androidx.compose.ui.geometry.Offset(outline.roundRect.left, outline.roundRect.top),
                size = Size(
                    outline.roundRect.right - outline.roundRect.left,
                    outline.roundRect.bottom - outline.roundRect.top,
                ),
                cornerRadius = outline.roundRect.topLeftCornerRadius,
                alpha = alpha,
            )

        is androidx.compose.ui.graphics.Outline.Generic ->
            drawPath(path = outline.path, color = color, alpha = alpha)
    }
}
