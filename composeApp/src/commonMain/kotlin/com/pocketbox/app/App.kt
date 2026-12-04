package com.pocketbox.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.app.ui.ToastHost
import com.pocketbox.app.ui.ToastState
import com.pocketbox.app.ui.ledger.LedgerScreen
import com.pocketbox.app.ui.pickup.PickupScreen
import com.pocketbox.app.ui.settings.SettingsScreen
import com.pocketbox.app.ui.work.WorkScreen
import com.pocketbox.core.data.platform.Platform
import com.pocketbox.core.data.platform.createPlatform
import com.pocketbox.core.designsystem.CouiAccent
import com.pocketbox.core.designsystem.CouiBottomNavigation
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiNavItem
import com.pocketbox.core.designsystem.CouiOverlayHost
import com.pocketbox.core.designsystem.CouiPageMetrics
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.CouiTopNavigation
import com.pocketbox.core.designsystem.LocalCouiOverlay
import com.pocketbox.core.designsystem.LocalCouiPageMetrics
import com.pocketbox.core.designsystem.LocalHazeState
import com.pocketbox.core.designsystem.couiHazeSource
import com.pocketbox.core.designsystem.rememberCouiHazeState
import com.pocketbox.core.designsystem.rememberCouiOverlayState
import com.pocketbox.core.model.NavPosition
import com.pocketbox.core.model.ThemeMode
import androidx.compose.foundation.isSystemInDarkTheme
import kotlin.math.abs
import kotlinx.coroutines.launch

object AppConfig {
    /** 改这两行即可指向你自己的仓库，更新检查与镜像下载都基于它。 */
    const val GITHUB_OWNER = "BlackV5"
    const val GITHUB_REPO = "pocketbox"
    const val APP_NAME = "工具盒"

    /** 项目主页，设置里「项目主页」一行直接打开它。 */
    const val GITHUB_URL = "https://github.com/" + GITHUB_OWNER + "/" + GITHUB_REPO
}

enum class AppTab(val id: String, val label: String, val icon: ImageVector) {
    Ledger("ledger", "记账", CouiIcons.Wallet),
    Pickup("pickup", "取件码", CouiIcons.Box),
    Work("work", "工时", CouiIcons.Clock),
    Settings("settings", "设置", CouiIcons.Gear),
}

@Composable
fun App(platform: Platform = remember { createPlatform() }) {
    val state = remember(platform) {
        PocketBoxAppState(platform, AppConfig.GITHUB_OWNER, AppConfig.GITHUB_REPO)
    }
    LaunchedEffect(state) {
        state.bootstrap()
        // 启动后静默查一次版本：命中新版本只在设置页提示，不弹窗
        state.checkUpdateQuietly()
    }

    val settings = state.settings
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val glass = settings.glassEnabled(platform.isHyperOs)

    CouiTheme(darkTheme = dark, accent = CouiAccent.of(settings.accentId), glass = glass) {
        // 系统栏图标 + 窗口底色跟着应用主题走，必须放在主题内部才拿得到页面底色
        ApplySystemBars(darkTheme = dark, pageColor = CouiTheme.colors.page)

        val overlay = rememberCouiOverlayState()
        val toast = remember { ToastState() }
        // 玻璃的模糊源：整个页面（Pager）录一层，导航条 / 面板 / 对话框都从这里取样。
        // 关了玻璃或系统低于 Android 12 时是 null，玻璃件自动退回纯色。
        val hazeState = rememberCouiHazeState(glass)

        val density = LocalDensity.current
        val topInset = with(density) { WindowInsets.safeDrawing.getTop(this).toDp() }
        val bottomInset = with(density) { WindowInsets.safeDrawing.getBottom(this).toDp() }
        val navAtBottom = settings.navPosition == NavPosition.BOTTOM
        val navHeight = 62.dp

        val metrics = remember(navAtBottom, topInset, bottomInset) {
            if (navAtBottom) {
                CouiPageMetrics(
                    topBarExtra = 0.dp,
                    bottomContentInset = navHeight + bottomInset + 16.dp,
                    hasTopNavigation = false,
                )
            } else {
                CouiPageMetrics(
                    topBarExtra = navHeight + 10.dp,
                    bottomContentInset = bottomInset + 24.dp,
                    hasTopNavigation = true,
                )
            }
        }

        val navItems = remember {
            AppTab.entries.map { CouiNavItem(id = it.id, label = it.label, icon = it.icon) }
        }

        // 页面切换用 Pager 承载：既支持点击导航，也支持左右滑动。
        // 单一数据源是 pagerState，避免「点导航」与「滑动」两套状态互相打架。
        // 起始页来自设置里的「启动页面」，只在冷启动时生效，之后照常跟随导航。
        val startIndex = remember(settings.startPage) {
            AppTab.entries.indexOfFirst { it.id == settings.startPage }.coerceAtLeast(0)
        }
        val pagerState = rememberPagerState(
            initialPage = startIndex,
            pageCount = { AppTab.entries.size },
        )
        val scope = rememberCoroutineScope()
        val currentTab = AppTab.entries[pagerState.currentPage.coerceIn(0, AppTab.entries.lastIndex)]

        val onSelect: (String) -> Unit = { id ->
            val index = AppTab.entries.indexOfFirst { it.id == id }
            if (index >= 0 && index != pagerState.currentPage) {
                scope.launch {
                    if (abs(index - pagerState.currentPage) > 1) {
                        // 跨页（记账 ↔ 设置）如果也做滑动动画，会把中间整页拖过来重绘，肉眼就是卡顿；
                        // 直接落位，和系统底部导航的体感一致。
                        pagerState.scrollToPage(index)
                    } else {
                        pagerState.animateScrollToPage(
                            page = index,
                            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(
            LocalCouiPageMetrics provides metrics,
            LocalCouiOverlay provides overlay,
            LocalToast provides toast,
            LocalHazeState provides hazeState,
        ) {
            Box(Modifier.fillMaxSize().background(CouiTheme.colors.page)) {
                // 只把「页面内容」录进模糊源：导航条、浮层、对话框都是它的兄弟节点，
                // 在源外面采样才不会采到自己（采到自己会出脏帧 / 递归）。
                Box(Modifier.fillMaxSize().couiHazeSource()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                    ) { page ->
                        when (AppTab.entries[page]) {
                            AppTab.Ledger -> LedgerScreen(state = state)
                            AppTab.Pickup -> PickupScreen(state = state)
                            AppTab.Work -> WorkScreen(state = state)
                            AppTab.Settings -> SettingsScreen(state = state)
                        }
                    }
                }

                if (navAtBottom) {
                    CouiBottomNavigation(
                        items = navItems,
                        selectedId = currentTab.id,
                        onSelect = onSelect,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp),
                    )
                } else {
                    CouiTopNavigation(
                        items = navItems,
                        selectedId = currentTab.id,
                        onSelect = onSelect,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp)
                            .padding(top = topInset + 6.dp),
                    )
                }

                ToastHost(
                    state = toast,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (navAtBottom) navHeight + bottomInset + 22.dp else bottomInset + 28.dp),
                )

                CouiOverlayHost(overlay)
            }
        }
    }
}
