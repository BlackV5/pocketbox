package com.pocketbox.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class DonutSlice(val value: Float, val color: Color)

/** 分类占比环图。中间留白放「总支出」之类的汇总，符合记账应用的阅读顺序。 */
@Composable
fun CouiDonut(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    strokeWidth: Dp = 17.dp,
    center: @Composable () -> Unit = {},
) {
    val trackColor = CouiTheme.colors.separator
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            val total = slices.sumOf { it.value.toDouble() }.toFloat()
            if (total <= 0f) return@Canvas
            var start = -90f
            slices.forEach { slice ->
                val sweep = 360f * (slice.value / total)
                if (sweep > 2.4f) {
                    drawArc(
                        color = slice.color,
                        startAngle = start + 1.2f,
                        sweepAngle = sweep - 2.4f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                }
                start += sweep
            }
        }
        center()
    }
}

@Immutable
data class CouiBarPoint(
    val label: String,
    val value: Float,
    val highlight: Boolean = false,
)

/** 近 N 个月趋势：柱体用圆角胶囊，标签用 Compose 文本排版，避免在 Canvas 里画文字。 */
@Composable
fun CouiBarChart(
    points: List<CouiBarPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 104.dp,
    color: Color = CouiTheme.colors.accent,
    highlightColor: Color = CouiTheme.colors.accent,
) {
    val secondary = CouiTheme.colors.textTertiary
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            if (points.isEmpty()) return@Canvas
            val maxValue = points.maxOf { it.value }.coerceAtLeast(1f)
            val slot = size.width / points.size
            val barWidth = (slot * 0.42f).coerceAtMost(22.dp.toPx())
            points.forEachIndexed { index, point ->
                val fraction = (point.value / maxValue).coerceIn(0.06f, 1f)
                val barHeight = size.height * fraction
                val corner = barWidth / 2f
                drawRoundRect(
                    color = if (point.highlight) highlightColor else color.copy(alpha = 0.28f),
                    topLeft = Offset(
                        x = index * slot + (slot - barWidth) / 2f,
                        y = size.height - barHeight,
                    ),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(corner, corner),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            points.forEach { point ->
                CouiText(
                    text = point.label,
                    modifier = Modifier.weight(1f),
                    style = CouiTheme.type.caption.copy(fontSize = 11.sp),
                    color = if (point.highlight) CouiTheme.colors.textPrimary else secondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun CouiProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    color: Color = CouiTheme.colors.accent,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(CouiTheme.colors.separator),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(height)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
fun CouiEmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = CouiTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(colors.field, CouiSquircleShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            CouiIcon(icon = icon, tint = colors.textTertiary, size = 28.dp)
        }
        CouiText(
            text = title,
            modifier = Modifier.padding(top = 14.dp),
            style = CouiTheme.type.headline,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (!description.isNullOrBlank()) {
            CouiText(
                text = description,
                modifier = Modifier.padding(top = 6.dp),
                style = CouiTheme.type.footnote,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Box(Modifier.padding(top = 16.dp)) { action() }
        }
    }
}
