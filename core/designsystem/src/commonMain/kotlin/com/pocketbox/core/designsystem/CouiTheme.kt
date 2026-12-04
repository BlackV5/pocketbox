package com.pocketbox.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 主题入口：外层是 Miuix 的 [MiuixTheme]，内层再把上游语义色翻译成本项目的槽位。
 *
 * 这样页面里既可以直接用 Miuix 组件（它们读自己的 LocalColors），
 * 也能用 [CouiTheme.colors] 画图表、胶囊这类上游没有的元素，两边永远是同一套色。
 *
 * 配色实例必须 remember：CouiColors 挂在 staticCompositionLocal 上，
 * 每次新建都会让三个页面 + 导航栏整体重组，表现为切页闪烁。
 * 注意 remember 的 lambda 里不能调用 @Composable getter，所以先从
 * [MiuixTheme] 取出静态引用再传进去。
 */
@Composable
fun CouiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: CouiAccent = CouiAccent.Blue,
    content: @Composable () -> Unit,
) {
    val scheme = remember(darkTheme, accent) { miuixColors(accent, darkTheme) }
    MiuixTheme(colors = scheme) {
        val upstream = MiuixTheme.colorScheme
        val upstreamType = MiuixTheme.textStyles
        val colors = remember(darkTheme, accent, upstream) {
            couiColorsFrom(upstream, if (darkTheme) accent.dark else accent.light, darkTheme)
        }
        val type = remember(upstreamType) { couiTypographyFrom(upstreamType) }
        // 尺寸表是常量，remember 一下：每次新建实例都会让所有读 dimens 的组件失效
        val dimens = remember { CouiDimens() }
        provideCouiTheme(
            colors = colors,
            typography = type,
            dimens = dimens,
            content = content,
        )
    }
}
