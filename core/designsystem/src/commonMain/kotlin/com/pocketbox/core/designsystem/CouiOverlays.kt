package com.pocketbox.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

enum class OverlayStyle { Sheet, Dialog }

class CouiOverlayRequest internal constructor(
    val id: Long,
    val style: OverlayStyle,
    val content: @Composable () -> Unit,
)

/**
 * 全局浮层宿主状态：面板与确认框共用一个宿主，
 * 这样它们永远浮在导航胶囊之上，并且共享同一套进出场动画。
 */
class CouiOverlayState internal constructor() {

    internal var current by mutableStateOf<CouiOverlayRequest?>(null)
        private set

    internal var last by mutableStateOf<CouiOverlayRequest?>(null)
        private set

    /**
     * 当前半屏面板的高度（px）。页面里的浮动按钮靠它把「添加」抬到面板上沿之上，
     * 否则长按条目弹出的操作菜单会把添加按钮整个盖住。
     * 面板滑入过程中高度不变，所以这里只在尺寸真的变化时才写状态。
     */
    internal var sheetHeightPx by mutableStateOf(0f)
        private set

    internal fun reportSheetHeight(px: Float) {
        if (sheetHeightPx != px) sheetHeightPx = px
    }

    private var counter = 0L

    fun show(style: OverlayStyle = OverlayStyle.Sheet, content: @Composable () -> Unit) {
        counter += 1
        current = CouiOverlayRequest(counter, style, content)
    }

    fun dismiss() {
        last = current
        current = null
    }

    val isVisible: Boolean get() = current != null
}

@Composable
fun rememberCouiOverlayState(): CouiOverlayState = remember { CouiOverlayState() }

val LocalCouiOverlay = compositionLocalOf { CouiOverlayState() }

@Composable
fun CouiOverlayHost(state: CouiOverlayState, modifier: Modifier = Modifier) {
    val request = state.current
    val displayed = request ?: state.last
    val visible = request != null
    val colors = CouiTheme.colors
    val scrimAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(200),
        label = "overlayScrim",
    )
    val style = displayed?.style ?: OverlayStyle.Sheet

    PlatformBackHandler(enabled = visible) { state.dismiss() }

    Box(modifier.fillMaxSize()) {
        if (scrimAlpha > 0.004f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrimAlpha }
                    .background(colors.scrim)
                    .silentClickable { state.dismiss() },
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = if (style == OverlayStyle.Sheet) {
                Modifier.align(Alignment.BottomCenter)
            } else {
                Modifier.align(Alignment.Center)
            },
            enter = if (style == OverlayStyle.Sheet) {
                slideInVertically(tween(300)) { it } + fadeIn(tween(220))
            } else {
                fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.92f)
            },
            exit = if (style == OverlayStyle.Sheet) {
                slideOutVertically(tween(240)) { it } + fadeOut(tween(170))
            } else {
                fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.94f)
            },
        ) {
            displayed?.content?.invoke()
        }
    }
}

/** 半屏面板：画在页面底色上，沿用 16dp 边距，因此面板里的 GroupCard 仍是卡片。 */
@Composable
fun CouiSheet(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    confirm: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CouiTheme.colors
    val density = LocalDensity.current
    val overlay = LocalCouiOverlay.current
    val maxHeight = with(density) {
        (LocalWindowInfo.current.containerSize.height * 0.88f).toDp()
    }.coerceAtLeast(260.dp)

    DisposableEffect(overlay) {
        onDispose { overlay.reportSheetHeight(0f) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .onGloballyPositioned { overlay.reportSheetHeight(it.size.height.toFloat()) }
            .then(
                // 面板浮在模糊源之上（浮层宿主在页面之外），可以放心吃真实模糊；
                // veil 把不透明度提上来，面板里的长文本才不会花。
                if (CouiTheme.isGlass) {
                    Modifier.liquidGlass(
                        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
                        tint = colors.page,
                        halo = false,
                        radius = 30.dp,
                        veil = 0.26f,
                    )
                } else {
                    Modifier
                        .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                        .background(colors.page)
                },
            )
            .imePadding()
            .navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(colors.textTertiary.copy(alpha = 0.45f)),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(colors.field, CircleShape)
                    .couiClickable(shape = CircleShape, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                CouiIcon(icon = CouiIcons.Close, tint = colors.textSecondary, size = 15.dp)
            }
            CouiText(
                text = title.orEmpty(),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                style = CouiTheme.type.headline,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.CenterEnd) {
                confirm?.invoke()
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            content()
        }
        footer?.let {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) { it() }
        }
    }
}

@Composable
fun CouiConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmText: String = "确定",
    dismissText: String = "取消",
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = CouiTheme.colors
    val shape = CouSquircleDialog()
    Column(
        modifier = modifier
            .padding(horizontal = 36.dp)
            .fillMaxWidth()
            .then(
                if (CouiTheme.isGlass) {
                    Modifier.liquidGlass(shape, elevation = 24.dp, radius = 26.dp, veil = 0.30f)
                } else {
                    Modifier
                        .floatingHalo(shape, elevation = 24.dp)
                        .background(colors.card, shape)
                },
            )
            .padding(22.dp),
    ) {
        CouiText(text = title, style = CouiTheme.type.headline, color = colors.textPrimary)
        CouiText(
            text = message,
            modifier = Modifier.padding(top = 8.dp),
            style = CouiTheme.type.subhead,
            color = colors.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiButton(
                text = dismissText,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Default,
            )
            CouiButton(
                text = confirmText,
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                style = CouiButtonStyle.Large,
                tone = if (destructive) CouiButtonTone.Danger else CouiButtonTone.Primary,
            )
        }
    }
}

private fun CouSquircleDialog() = CouiSquircleShape(28.dp)
