package com.pocketbox.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class CouiNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * 底部导航：Miuix 风格的悬浮导航条。
 *
 * 上游的 [top.yukonga.miuix.kmp.basic.FloatingNavigationBar] 内建了 26dp + 手势条的底部留白，
 * 那是给它自己铺满屏幕底部用的；本项目的导航条由外层盒子定位、内边距也已算好，
 * 直接用它会被顶高一截，所以这里只沿用它「圆角面色底 + 选中胶囊」的视觉语言，
 * 高度与边距交给调用方控制。
 */
@Composable
fun CouiBottomNavigation(
    items: List<CouiNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(CouiTheme.dimens.navHeight)
            // 导航条是压在内容上的浮层，是玻璃材质最该出现的地方：
            // 开启后透出底下滚过去的列表（真实模糊，Haze），关闭时仍是原来的不透明卡片。
            .then(
                if (CouiTheme.isGlass) {
                    Modifier.liquidGlass(shape, elevation = 20.dp)
                } else {
                    Modifier
                        .floatingHalo(shape, elevation = 18.dp)
                        .background(colors.card, shape)
                },
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { item ->
            NavItemCell(
                item = item,
                selected = item.id == selectedId,
                onClick = { onSelect(item.id) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 顶部导航：与底部同款材质，只是贴在状态栏下方。 */
@Composable
fun CouiTopNavigation(
    items: List<CouiNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .then(
                if (CouiTheme.isGlass) {
                    Modifier.liquidGlass(shape, halo = false, elevation = 0.dp)
                } else {
                    Modifier.background(colors.card, shape)
                },
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { item ->
            NavItemCell(
                item = item,
                selected = item.id == selectedId,
                onClick = { onSelect(item.id) },
                modifier = Modifier.weight(1f),
                compact = true,
            )
        }
    }
}

@Composable
private fun NavItemCell(
    item: CouiNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = CouiTheme.colors
    val container by animateColorAsState(
        targetValue = if (selected) colors.accentContainer else colors.card.copy(alpha = 0f),
        animationSpec = tween(200),
        label = "navItemBg",
    )
    val tint = if (selected) colors.accent else colors.textSecondary
    Box(
        modifier = modifier
            .height(if (compact) 40.dp else 50.dp)
            .background(container, CircleShape)
            .couiClickable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CouiIcon(icon = item.icon, tint = tint, size = if (compact) 18.dp else 20.dp)
            CouiText(
                text = item.label,
                modifier = Modifier.padding(start = 5.dp),
                style = CouiTheme.type.caption.copy(fontSize = if (compact) 13.sp else 12.sp),
                color = tint,
                maxLines = 1,
            )
        }
    }
}
