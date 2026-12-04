package com.pocketbox.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** 页面骨架需要的度量，由 App 外壳根据导航栏位置算好后下发。 */
@Immutable
data class CouiPageMetrics(
    /** 顶部导航占用的额外高度（含间距）；导航在底部时为 0。 */
    val topBarExtra: Dp = 0.dp,
    /** 列表底部需要让出的空间（导航胶囊 / 手势条）。 */
    val bottomContentInset: Dp = 32.dp,
    val hasTopNavigation: Boolean = false,
)

val LocalCouiPageMetrics = compositionLocalOf { CouiPageMetrics() }

/**
 * COUI 页面骨架：页面底色 + 大标题 + 列表 + 右下角浮动按钮。
 *
 * 只有一处标题：列表第一项的大标题（带 subtitle 与 actions）。滚动后不再浮出第二条标题栏，
 * 内容自己滚到状态栏下方就够了；多一条常驻横条只会压住列表顶部，深色下还是一块黑边。
 */
@Composable
fun CouiPage(
    title: String,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floating: (@Composable BoxScope.() -> Unit)? = null,
    /** 批量选择模式下把浮动按钮收起，免得它从操作条后面露出半个胶囊。 */
    showFloating: Boolean = true,
    /**
     * 页面自己的底部浮层（撤销条、批量操作条等）已经占用的高度。
     * 浮动按钮会抬到它上沿之外，传 0 表示没有这类浮层。
     */
    floatingLift: Dp = 0.dp,
    content: LazyListScope.() -> Unit,
) {
    val colors = CouiTheme.colors
    val metrics = LocalCouiPageMetrics.current
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
    val headerTop = statusTop + metrics.topBarExtra
    // 浮动按钮（大号 44dp）会压住列表最后一项，内容底部要额外让出它的高度与间距
    val floatingSlot = if (floating != null) 56.dp else 0.dp

    // 玻璃模式给页面铺一层极淡的强调色渐变：导航条、面板透下来才有东西可看，
    // 否则半透明的白玻璃压在纯白底上还是白的。关闭时仍是原来的纯色底。
    val pageBrush: Brush = if (CouiTheme.isGlass) {
        Brush.verticalGradient(listOf(colors.pageSheen, colors.page, colors.page))
    } else {
        SolidColor(colors.page)
    }

    Box(modifier.fillMaxSize().background(pageBrush)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = headerTop + 6.dp,
                bottom = metrics.bottomContentInset + 8.dp + floatingSlot,
            ),
        ) {
            item(key = "coui-page-title") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        CouiText(
                            text = title,
                            style = CouiTheme.type.largeTitle,
                            color = colors.textPrimary,
                            maxLines = 2,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            CouiText(
                                text = subtitle,
                                modifier = Modifier.padding(top = 2.dp),
                                style = CouiTheme.type.footnote,
                                color = colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                    actions()
                }
            }
            content()
        }

        if (floating != null) {
            AnimatedVisibility(
                visible = showFloating,
                modifier = Modifier.align(Alignment.BottomEnd),
                enter = fadeIn(tween(150)) + slideInVertically(tween(200)) { it / 3 },
                exit = fadeOut(tween(130)) + slideOutVertically(tween(160)) { it / 3 },
            ) {
                FloatingSlot(
                    bottomInset = metrics.bottomContentInset + 10.dp,
                    extraLift = floatingLift,
                    content = floating,
                )
            }
        }
    }
}

/**
 * 页面右下角的浮动主按钮。
 *
 * 底部升起的东西有两类，都会把按钮整个盖住：
 * 半屏菜单（长按条目弹出的操作面板等），以及页面自己的撤销条 / 操作条。
 * 面板高度从浮层状态读，页面内条带高度由 [extraLift] 送进来；
 * 两者取较大的那个，抬升量在 layout 阶段用 offset 完成，不会引起整页重组。
 */
@Composable
private fun FloatingSlot(
    bottomInset: Dp,
    extraLift: Dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val overlay = LocalCouiOverlay.current
    val density = LocalDensity.current
    val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val sheetHeight = with(density) { overlay.sheetHeightPx.toDp() }

    // 让按钮底边停在面板上沿外 14dp 处：面板高度 - 现在的底边距 + 14dp
    val sheetLift = if (overlay.isVisible && overlay.sheetHeightPx > 0f) {
        (sheetHeight + 14.dp - bottomInset).coerceAtLeast(0.dp)
    } else {
        0.dp
    }
    // 面板很高时别把按钮顶出屏幕，最多抬到屏幕 62% 处
    val liftTarget = maxOf(sheetLift, extraLift.coerceAtLeast(0.dp))
        .coerceAtMost((windowHeight * 0.62f - bottomInset).coerceAtLeast(0.dp))
    val lift by animateDpAsState(
        targetValue = liftTarget,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "floatingLiftAboveSheet",
    )

    Box(
        modifier = Modifier
            .offset { IntOffset(0, -lift.roundToPx()) }
            .padding(end = 18.dp, bottom = bottomInset),
    ) {
        content()
    }
}
