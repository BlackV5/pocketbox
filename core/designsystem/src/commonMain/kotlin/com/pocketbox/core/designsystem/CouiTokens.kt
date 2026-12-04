package com.pocketbox.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.Colors as MiuixColors
import top.yukonga.miuix.kmp.theme.TextStyles as MiuixTextStyles
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 设计层现在整体建立在 Miuix（HyperOS 风格）之上。
 *
 * 保留 [CouiColors] / [CouiTypography] / [CouiDimens] 这层薄封装有两个原因：
 * 1) 图表、状态胶囊这类 Miuix 没有的组件仍需要一套语义色与字号；
 * 2) 页面代码不必关心上游库的字段命名，换库只改这一层。
 *
 * 这里的取色全部来自 [MiuixColors]，不再自己定义页面底色与卡片色，
 * 所以浅色/深色/强调色切换与 Miuix 组件（卡片、标题栏、导航栏）永远同一套色。
 */
@Immutable
data class CouiColors(
    val isDark: Boolean,
    val page: Color,
    /** 页面底色上方那一层极淡的强调色，用来给玻璃材质一点「可透的东西」。 */
    val pageSheen: Color,
    val card: Color,
    val field: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val separator: Color,
    val glass: Color,
    val glassHighlight: Color,
    val shadow: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccent: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val scrim: Color,
)

/** 把 Miuix 的语义色翻译成本项目的槽位，一字不改地复用上游的明暗两套取值。 */
fun couiColorsFrom(
    colors: MiuixColors,
    accent: Color,
    dark: Boolean,
): CouiColors = CouiColors(
    isDark = dark,
    page = colors.surface,
    pageSheen = mix(colors.surface, accent, if (dark) 0.10f else 0.055f),
    card = colors.surfaceContainer,
    field = colors.secondaryContainer,
    textPrimary = colors.onSurface,
    textSecondary = colors.onSurfaceVariantSummary,
    textTertiary = colors.onSurfaceVariantActions,
    separator = colors.dividerLine,
    glass = if (dark) Color(0xEF1C1D21) else Color(0xEFFFFFFF),
    glassHighlight = if (dark) Color(0x33FFFFFF) else Color(0x99FFFFFF),
    shadow = if (dark) Color(0x66000000) else Color(0x1F000000),
    accent = colors.primary,
    accentContainer = colors.tertiaryContainer,
    onAccent = colors.onPrimary,
    danger = colors.error,
    success = if (dark) Color(0xFF3FD37E) else Color(0xFF129A4C),
    warning = if (dark) Color(0xFFFFC24B) else Color(0xFFE08A00),
    scrim = colors.windowDimming,
)

/** 强调色槽位：Miuix 只认一个 primary，这里按明暗给出同色相的可用值。 */
enum class CouiAccent(
    val id: String,
    val label: String,
    val light: Color,
    val dark: Color,
) {
    Blue("blue", "蓝", Color(0xFF3482FF), Color(0xFF6EA8FF)),
    Green("green", "绿", Color(0xFF12A150), Color(0xFF3FD37E)),
    Orange("orange", "橙", Color(0xFFEE7B2D), Color(0xFFFF9F5A)),
    Red("red", "红", Color(0xFFE0453A), Color(0xFFFF7A6E)),
    Purple("purple", "紫", Color(0xFF7C5CF6), Color(0xFFA98BFF)),
    Cyan("cyan", "青", Color(0xFF00A3B5), Color(0xFF35D0DE));

    companion object {
        fun of(id: String): CouiAccent = entries.firstOrNull { it.id == id } ?: Blue
    }
}

/**
 * 生成 Miuix 配色：只覆盖 primary 一族，其余走上游默认值。
 * primaryContainer / tertiaryContainer 用来做「强调色浅底」（选中行、图标底色），
 * 所以按 12%（浅色）/ 22%（深色）与容器色混合，而不是直接用纯色。
 */
fun miuixColors(accent: CouiAccent, dark: Boolean): MiuixColors {
    val a = if (dark) accent.dark else accent.light
    val container = if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val tint = mix(container, a, if (dark) 0.22f else 0.12f)
    return if (dark) {
        darkColorScheme(
            primary = a,
            onPrimary = Color(0xFF0A0A0C),
            primaryVariant = a,
            onPrimaryVariant = Color(0xFF0A0A0C),
            primaryContainer = a,
            onPrimaryContainer = Color(0xFF0A0A0C),
            tertiaryContainer = tint,
            tertiaryContainerVariant = tint,
            onTertiaryContainer = a,
            sliderKeyPointForeground = a,
        )
    } else {
        lightColorScheme(
            primary = a,
            onPrimary = Color.White,
            primaryVariant = a,
            onPrimaryVariant = Color(0xFFEAF2FF),
            primaryContainer = a,
            onPrimaryContainer = Color.White,
            tertiaryContainer = tint,
            tertiaryContainerVariant = tint,
            onTertiaryContainer = a,
            sliderKeyPointForeground = a,
        )
    }
}

private fun mix(start: Color, stop: Color, fraction: Float): Color = Color(
    red = start.red + (stop.red - start.red) * fraction,
    green = start.green + (stop.green - start.green) * fraction,
    blue = start.blue + (stop.blue - start.blue) * fraction,
    alpha = 1f,
)

@Immutable
data class CouiTypography(
    val largeTitle: TextStyle,
    val title: TextStyle,
    val title2: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val subhead: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle,
    val mono: TextStyle,
)

/**
 * 字号映射到 Miuix 的字阶，避免两套排版混用造成「同一处文字两种大小」。
 *
 * 上游字阶只有字号、没有字重（HyperOS 的大标题是粗体），所以标题与强调位在这里补字重，
 * 正文用 `main`（17sp）而不是 `body1`（16sp）——后者是上游给卡片内小字用的。
 */
fun couiTypographyFrom(styles: MiuixTextStyles): CouiTypography = CouiTypography(
    largeTitle = styles.title1.copy(fontWeight = FontWeight.Bold, lineHeight = 38.sp),
    title = styles.title2.copy(fontWeight = FontWeight.Bold),
    title2 = styles.title3.copy(fontWeight = FontWeight.SemiBold),
    headline = styles.title4.copy(fontWeight = FontWeight.SemiBold),
    body = styles.main,
    bodyStrong = styles.main.copy(fontWeight = FontWeight.Medium),
    subhead = styles.body2,
    footnote = styles.footnote1,
    caption = styles.footnote2,
    // 金额与取件码必须等宽，否则数字跳动；Miuix 字阶里没有等宽字体
    mono = styles.title4.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.2.sp),
)

/** 只保留仍在使用的尺寸；圆角与行高已由 Miuix 组件自己决定。 */
@Immutable
data class CouiDimens(
    val iconTile: Dp = 34.dp,
    val navHeight: Dp = 62.dp,
    val hairline: Dp = 0.6.dp,
)

private val LocalCouiColors = staticCompositionLocalOf<CouiColors> {
    couiColorsFrom(miuixColors(CouiAccent.Blue, false), CouiAccent.Blue.light, false)
}

/**
 * 兜底字阶不能调用 [MiuixTheme]（它是 @Composable getter），
 * 这里用上游的 `defaultTextStyles()` 直接构造一份静态默认值。
 */
private val LocalCouiTypography = staticCompositionLocalOf {
    couiTypographyFrom(defaultTextStyles())
}

private val LocalCouiDimens = staticCompositionLocalOf { CouiDimens() }

/** 是否启用液态玻璃材质。组件层读它决定用玻璃表面还是不透明卡片。 */
val LocalCouiGlass = staticCompositionLocalOf { false }

object CouiTheme {
    val colors: CouiColors
        @Composable get() = LocalCouiColors.current

    val type: CouiTypography
        @Composable get() = LocalCouiTypography.current

    val dimens: CouiDimens
        @Composable get() = LocalCouiDimens.current

    /** 玻璃材质是否开启；装饰性分支用它，真正画材质还是调 glassSurface。 */
    val isGlass: Boolean
        @Composable get() = LocalCouiGlass.current
}

@Composable
internal fun provideCouiTheme(
    colors: CouiColors,
    typography: CouiTypography,
    dimens: CouiDimens,
    glass: Boolean,
    content: @Composable () -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalCouiColors provides colors,
        LocalCouiTypography provides typography,
        LocalCouiDimens provides dimens,
        LocalCouiGlass provides glass,
    ) {
        content()
    }
}
