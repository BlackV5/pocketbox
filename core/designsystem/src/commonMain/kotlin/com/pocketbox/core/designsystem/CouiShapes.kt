package com.pocketbox.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 超椭圆（squircle）圆角：把直角处的圆弧换成两段三次贝塞尔，
 * 曲率在直边与圆角之间连续过渡，观感即 ColorOS 17 的「连续圆角」。
 * 纯 Path 绘制，不依赖 shader，桌面端与 Android 表现一致。
 */
class CouiSquircleShape(private val radius: Dp) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val maxRadius = size.minDimension / 2f
        val radiusPx = with(density) { radius.toPx() }.coerceIn(0f, maxRadius)
        if (radiusPx <= 0.01f) return Outline.Rectangle(size.toRect())
        if (radiusPx >= maxRadius - 0.01f) {
            val circle = Path().apply { addOval(Rect(Offset.Zero, size)) }
            return Outline.Generic(circle)
        }
        return Outline.Generic(squirclePath(size.width, size.height, radiusPx))
    }

    override fun equals(other: Any?): Boolean = other is CouiSquircleShape && other.radius == radius

    override fun hashCode(): Int = radius.hashCode()

    override fun toString(): String = "CouiSquircleShape(radius=$radius)"
}

private fun Size.toRect(): Rect = Rect(Offset.Zero, this)

/** 连续圆角路径：每侧直边后接 90° 的双段贝塞尔过渡。 */
private fun squirclePath(width: Float, height: Float, radius: Float): Path {
    val control = radius * 0.55f
    val path = Path()
    path.moveTo(radius, 0f)
    path.lineTo(width - radius, 0f)
    path.cubicTo(width - radius + control, 0f, width, radius - control, width, radius)
    path.lineTo(width, height - radius)
    path.cubicTo(width, height - radius + control, width - radius + control, height, width - radius, height)
    path.lineTo(radius, height)
    path.cubicTo(radius - control, height, 0f, height - radius + control, 0f, height - radius)
    path.lineTo(0f, radius)
    path.cubicTo(0f, radius - control, radius - control, 0f, radius, 0f)
    path.close()
    return path
}

/**
 * 形状单例。
 *
 * 这里必须是 `val` 而不是 `get()`：每次取值都 new 一个 Shape 会让
 * `clip` / `background` 的 modifier 每次重组都变，图层被反复重建；
 * `floatingHalo` 的 OutlineCache 也按实例比对，新实例永远不命中，
 * 于是滚动时每帧都在重算超椭圆 Path——这是掉帧最直接的一个来源。
 */
object CouiShapes {
    /** 输入框 / 内嵌面板：比卡片更圆一档。 */
    val field: Shape = CouiSquircleShape(24.dp)
}
