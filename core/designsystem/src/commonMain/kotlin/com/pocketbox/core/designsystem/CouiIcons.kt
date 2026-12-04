package com.pocketbox.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 24×24 线性图标集，全部手绘路径，不引入 material-icons-extended
 * （该依赖在 Compose Multiplatform 上并不总是可用）。
 */
object CouiIcons {

    val Plus by lazy { icon("plus") { plus() } }
    val Check by lazy {
        icon("check") {
            moveTo(5f, 12.5f); lineTo(9.6f, 17f); lineTo(19f, 7f)
        }
    }
    val Close by lazy {
        icon("close") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }
    val ChevronRight by lazy {
        icon("chevron_right") { moveTo(9.5f, 5f); lineTo(16.5f, 12f); lineTo(9.5f, 19f) }
    }
    val ChevronLeft by lazy {
        icon("chevron_left") { moveTo(14.5f, 5f); lineTo(7.5f, 12f); lineTo(14.5f, 19f) }
    }
    val ChevronDown by lazy {
        icon("chevron_down") { moveTo(5.5f, 9.5f); lineTo(12f, 16f); lineTo(18.5f, 9.5f) }
    }
    val ArrowUpRight by lazy {
        icon("arrow_up_right") {
            moveTo(7f, 17f); lineTo(17f, 7f)
            moveTo(9f, 7f); lineTo(17f, 7f); lineTo(17f, 15f)
        }
    }
    val Wallet by lazy {
        icon("wallet") {
            moveTo(6f, 5f); lineTo(18f, 5f)
            quadTo(20.5f, 5f, 20.5f, 7.5f); lineTo(20.5f, 16.5f)
            quadTo(20.5f, 19f, 18f, 19f); lineTo(6f, 19f)
            quadTo(3.5f, 19f, 3.5f, 16.5f); lineTo(3.5f, 7.5f)
            quadTo(3.5f, 5f, 6f, 5f); close()
            moveTo(3.5f, 9f); lineTo(20.5f, 9f)
            circle(16.8f, 14f, 1.25f)
        }
    }
    val Box by lazy {
        icon("box") {
            moveTo(3.5f, 8.3f); lineTo(12f, 4f); lineTo(20.5f, 8.3f); lineTo(20.5f, 15.6f)
            lineTo(12f, 20f); lineTo(3.5f, 15.6f); close()
            moveTo(3.5f, 8.3f); lineTo(12f, 12.8f); lineTo(20.5f, 8.3f)
            moveTo(12f, 12.8f); lineTo(12f, 20f)
        }
    }
    val Gear by lazy {
        icon("gear") {
            circle(12f, 12f, 4.1f)
            moveTo(12f, 2.8f); lineTo(12f, 5.2f)
            moveTo(12f, 18.8f); lineTo(12f, 21.2f)
            moveTo(2.8f, 12f); lineTo(5.2f, 12f)
            moveTo(18.8f, 12f); lineTo(21.2f, 12f)
            moveTo(5.5f, 5.5f); lineTo(7.2f, 7.2f)
            moveTo(16.8f, 16.8f); lineTo(18.5f, 18.5f)
            moveTo(18.5f, 5.5f); lineTo(16.8f, 7.2f)
            moveTo(7.2f, 16.8f); lineTo(5.5f, 18.5f)
        }
    }
    val Trash by lazy {
        icon("trash") {
            moveTo(4f, 6.8f); lineTo(20f, 6.8f)
            moveTo(9.2f, 6.8f); lineTo(9.2f, 4.8f); lineTo(14.8f, 4.8f); lineTo(14.8f, 6.8f)
            moveTo(6.4f, 6.8f); lineTo(7.3f, 18.9f)
            quadTo(7.4f, 20f, 8.5f, 20f); lineTo(15.5f, 20f)
            quadTo(16.6f, 20f, 16.7f, 18.9f); lineTo(17.6f, 6.8f)
            moveTo(10.4f, 10.4f); lineTo(10.8f, 16.4f)
            moveTo(13.6f, 10.4f); lineTo(13.2f, 16.4f)
        }
    }
    val Copy by lazy {
        icon("copy") {
            moveTo(5f, 8f); lineTo(13f, 8f)
            quadTo(15f, 8f, 15f, 10f); lineTo(15f, 18f)
            quadTo(15f, 20f, 13f, 20f); lineTo(5f, 20f)
            quadTo(3f, 20f, 3f, 18f); lineTo(3f, 10f)
            quadTo(3f, 8f, 5f, 8f); close()
            moveTo(8f, 8f); lineTo(8f, 6f)
            quadTo(8f, 4f, 10f, 4f); lineTo(17f, 4f)
            quadTo(19f, 4f, 19f, 6f); lineTo(19f, 14f)
            quadTo(19f, 16f, 17f, 16f); lineTo(15f, 16f)
        }
    }
    val Refresh by lazy {
        icon("refresh") {
            moveTo(18.6f, 12f)
            curveTo(18.6f, 8.4f, 15.6f, 5.4f, 12f, 5.4f)
            curveTo(8.4f, 5.4f, 5.4f, 8.4f, 5.4f, 12f)
            curveTo(5.4f, 15.6f, 8.4f, 18.6f, 12f, 18.6f)
            curveTo(14.6f, 18.6f, 16.8f, 17.1f, 17.8f, 15f)
            moveTo(17.9f, 14.9f); lineTo(13.4f, 15.2f)
            moveTo(17.9f, 14.9f); lineTo(18.7f, 10.5f)
        }
    }
    val Undo by lazy {
        icon("undo") {
            moveTo(9f, 5.5f); lineTo(4.5f, 10f); lineTo(9f, 14.5f)
            moveTo(4.5f, 10f); lineTo(14.5f, 10f)
            curveTo(18.4f, 10f, 20.5f, 12.4f, 20.5f, 16.5f)
        }
    }
    val Info by lazy {
        icon("info") {
            circle(12f, 12f, 8.2f)
            moveTo(12f, 11f); lineTo(12f, 16.4f)
            circle(12f, 7.8f, 0.9f)
        }
    }
    val Clock by lazy {
        icon("clock") {
            circle(12f, 12f, 8f)
            moveTo(12f, 7.4f); lineTo(12f, 12f); lineTo(15.4f, 14f)
        }
    }
    val Tag by lazy {
        icon("tag") {
            moveTo(11.6f, 4f); lineTo(19f, 4f); lineTo(19f, 11.4f)
            lineTo(11.6f, 18.8f); lineTo(4.2f, 11.4f); close()
            circle(16.2f, 6.8f, 1.2f)
        }
    }
    val Transfer by lazy {
        icon("transfer") {
            moveTo(4f, 9f); lineTo(19.6f, 9f)
            moveTo(15.8f, 5.2f); lineTo(19.6f, 9f); lineTo(15.8f, 12.8f)
            moveTo(20f, 15f); lineTo(4.4f, 15f)
            moveTo(8.2f, 11.2f); lineTo(4.4f, 15f); lineTo(8.2f, 18.8f)
        }
    }
    val Chart by lazy {
        icon("chart") {
            moveTo(3.6f, 20f); lineTo(20.4f, 20f)
            moveTo(6.6f, 20f); lineTo(6.6f, 13.2f)
            moveTo(12f, 20f); lineTo(12f, 7.2f)
            moveTo(17.4f, 20f); lineTo(17.4f, 10.4f)
        }
    }
    val List by lazy {
        icon("list") {
            moveTo(8.4f, 7f); lineTo(20f, 7f)
            moveTo(8.4f, 12f); lineTo(20f, 12f)
            moveTo(8.4f, 17f); lineTo(20f, 17f)
            circle(4.6f, 7f, 1.2f)
            circle(4.6f, 12f, 1.2f)
            circle(4.6f, 17f, 1.2f)
        }
    }
    val CircleCheck by lazy {
        icon("circle_check") {
            circle(12f, 12f, 8.2f)
            moveTo(8f, 12.2f); lineTo(11f, 15.2f); lineTo(16.2f, 9f)
        }
    }
    val Shield by lazy {
        icon("shield") {
            moveTo(12f, 3.6f); lineTo(19.2f, 6.4f)
            lineTo(19.2f, 12f)
            curveTo(19.2f, 16.4f, 16.2f, 19.4f, 12f, 20.6f)
            curveTo(7.8f, 19.4f, 4.8f, 16.4f, 4.8f, 12f)
            lineTo(4.8f, 6.4f); close()
            moveTo(9f, 12.2f); lineTo(11.2f, 14.4f); lineTo(15.2f, 10f)
        }
    }
}

private fun PathBuilder.plus() {
    moveTo(12f, 5f); lineTo(12f, 19f)
    moveTo(5f, 12f); lineTo(19f, 12f)
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    val k = r * 0.5523f
    moveTo(cx, cy - r)
    curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    close()
}

private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

@Composable
fun CouiIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = CouiTheme.colors.textPrimary,
    size: Dp = 22.dp,
    contentDescription: String? = null,
) {
    Image(
        painter = rememberVectorPainter(icon),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
        contentScale = ContentScale.Fit,
    )
}
