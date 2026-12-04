package com.pocketbox.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * 液态玻璃（Haze）。
 *
 * 之前那版只是「半透明 + 高光」的材质模拟：Compose 在同一个窗口里拿不到背后的绘制结果，
 * 所以它透出来的永远是页面底色，滚动的列表透不过去。这里接上 [dev.chrisbanes.haze]：
 *
 * - 页面内容挂 [couiHazeSource]，Haze 会把它录进一个 GraphicsLayer；
 * - 浮层挂 [liquidGlass]，Haze 用 RenderEffect 对那块图层做真实高斯模糊再贴回来；
 * - 材质（底色、饱和度、噪点、镜面高光、边缘折光）由本文件叠加。
 *
 * 平台差异：真实模糊需要 Android 12（API 31）以上的 RenderEffect。更低版本
 * [HazeDefaults.blurEnabled] 返回 false，Haze 退化成半透明底色——和旧版的观感一致，
 * 不会出现「灰蒙蒙一片」的空白玻璃。
 */
val LocalHazeState = compositionLocalOf<HazeState?> { null }

/**
 * 建立本窗口的模糊源。返回 null 表示玻璃没开、或系统给不了真实模糊，
 * 调用方把它塞进 [LocalHazeState]，所有玻璃件就会自动退回纯色材质。
 */
@Composable
fun rememberCouiHazeState(enabled: Boolean): HazeState? {
    if (!enabled) return null
    // 真实模糊要 Android 12+ 的 RenderEffect。低版本返回 null 而不是「假装开玻璃」：
    // 没有模糊还留着 40% 的透明底，文字会糊在内容上，反而不如原来的不透明材质。
    if (!HazeDefaults.blurEnabled()) return null
    return rememberHazeState(blurEnabled = true)
}

/**
 * 把这一层的内容录成「可被玻璃采样的底图」。
 * 只有带滚动内容的页面需要它——玻璃件自己不用。
 */
@Composable
fun Modifier.couiHazeSource(): Modifier {
    val state = LocalHazeState.current ?: return this
    return this.hazeSource(state)
}

/**
 * 液态玻璃材质。
 *
 * 层次（由下到上）：
 * 1. [hazeEffect] —— 模糊后的背景 + 一层带 alpha 的玻璃底色 + 轻微的白色 Overlay 提亮；
 * 2. 镜面高光 —— 左上斜射，模拟光在玻璃表面的反射；
 * 3. 内底沿暗边 —— 玻璃有厚度，下沿必须压暗，否则看起来像一张贴纸；
 * 4. 0.9dp 渐变描边 —— 上沿亮、下沿几乎消失，这是「边缘折光」最省事的近似。
 *
 * [state] 为 null（玻璃未开 / 低版本降级）时，退化成旧版的三段渐变材质。
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = CircleShape,
    tint: Color = CouiTheme.colors.glass,
    halo: Boolean = true,
    elevation: Dp = 14.dp,
    radius: Dp = 24.dp,
    /**
     * 在自动算出的透明度上再加多少不透明度（0..1）。
     * 面板里要读大量文字，玻璃太透会花，按 0.2 左右加一层"奶"。
     */
    veil: Float = 0f,
): Modifier {
    val colors = CouiTheme.colors
    val highlight = colors.glassHighlight
    val state = LocalHazeState.current

    // 真模糊时底色必须足够透：沿用 glass 的 0xEF 不透明度会把模糊结果整个盖住，
    // 看起来和不模糊完全一样（旧版就吃了这个亏）。
    val auto = if (colors.isDark) 0.46f else 0.40f
    val shell = tint.copy(alpha = (auto + veil).coerceIn(0.24f, 0.94f))
    // 没有模糊源时的材质：和旧版一模一样的三段渐变（几乎不透明），保证文字可读
    val fallback = remember(tint) {
        Brush.verticalGradient(
            0f to tint,
            0.62f to tint.copy(alpha = (tint.alpha * 0.96f).coerceAtLeast(0.5f)),
            1f to tint.copy(alpha = (tint.alpha * 0.86f).coerceAtLeast(0.42f)),
        )
    }

    var modifier: Modifier = if (halo) floatingHalo(shape, elevation) else this
    // clip 必须在最外层：它裁剪的是「后面所有绘制」，而 hazeEffect / background 都是
    // 自己往外画的节点。顺序反了（先 hazeEffect 再 clip）模糊结果就是一个不带圆角的方块，
    // 从导航条的圆角里露出来。
    modifier = modifier.clip(shape)
    modifier = if (state != null) {
        modifier.hazeEffect(state = state, style = HazeStyle.Unspecified) {
            backgroundColor = shell
            blurRadius = radius
            noiseFactor = 0.028f
            // 白色 Overlay 把模糊结果往上提一点点，模拟玻璃的「通透感」而不是磨砂塑料
            tints = listOf(HazeTint(highlight.copy(alpha = 0.10f), BlendMode.Overlay))
        }
    } else {
        modifier.background(fallback)
    }

    modifier = modifier
        .drawWithContent {
            drawContent()
            // 左上 → 右下的斜射高光
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        highlight.copy(alpha = highlight.alpha * 0.5f),
                        Color.Transparent,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width * 0.82f, size.height * 0.95f),
                ),
            )
            // 内底沿暗边：压出玻璃的厚度
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        colors.shadow.copy(alpha = colors.shadow.alpha * 0.35f),
                    ),
                    startY = size.height * 0.70f,
                    endY = size.height,
                ),
            )
        }
        .border(
            width = 0.9.dp,
            brush = Brush.verticalGradient(
                listOf(highlight, highlight.copy(alpha = 0.05f)),
            ),
            shape = shape,
        )

    return modifier
}
