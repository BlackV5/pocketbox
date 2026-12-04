package com.pocketbox.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketbox.app.AppConfig
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.core.data.update.UpdateStatus
import com.pocketbox.core.designsystem.CouiAccent
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiPage
import com.pocketbox.core.designsystem.CouiRow
import com.pocketbox.core.designsystem.CouiSegmented
import com.pocketbox.core.designsystem.CouiSwitch
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.LocalCouiOverlay
import com.pocketbox.core.designsystem.OverlayStyle
import com.pocketbox.core.designsystem.SectionFooter
import com.pocketbox.core.designsystem.SectionHeader
import com.pocketbox.core.designsystem.StatusPill
import com.pocketbox.core.designsystem.StatusTone
import com.pocketbox.core.designsystem.cardListPositionOf
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.model.GlassMode
import com.pocketbox.core.model.Money
import com.pocketbox.core.model.NavPosition
import com.pocketbox.core.model.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(state: PocketBoxAppState) {
    val scope = rememberCoroutineScope()
    val overlay = LocalCouiOverlay.current
    val toast = LocalToast.current
    val listState = rememberLazyListState()
    val settings = state.settings
    val colors = CouiTheme.colors

    var checking by remember { mutableStateOf(false) }
    val pending = state.availableUpdate

    fun checkForUpdate() {
        if (checking) return
        scope.launch {
            checking = true
            when (val status = state.updateService.check(state.platform.appVersion)) {
                is UpdateStatus.Available -> {
                    state.markUpdateChecked(status.info)
                    overlay.show(OverlayStyle.Dialog) {
                        UpdateDialog(
                            state = state,
                            info = status.info,
                            onDismiss = { overlay.dismiss() },
                        )
                    }
                }
                UpdateStatus.UpToDate -> {
                    state.markUpdateChecked(null)
                    toast.show("当前已是最新版本")
                }
                is UpdateStatus.Failed -> toast.show("检查失败：${status.message}")
            }
            checking = false
        }
    }

    CouiPage(
        title = "设置",
        subtitle = "全部配置项都保存在本机",
        listState = listState,
    ) {
        // ---------- 外观 ----------
        item(key = "appearance-header") { SectionHeader("外观") }
        item(key = "appearance") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    CouiText("主题", style = CouiTheme.type.body, color = colors.textPrimary)
                    CouiSegmented(
                        options = ThemeMode.entries,
                        selected = settings.themeMode,
                        onSelect = { mode -> state.updateSettings { it.copy(themeMode = mode) } },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        label = { it.label },
                    )
                    CouiText(
                        text = "强调色",
                        modifier = Modifier.padding(top = 18.dp),
                        style = CouiTheme.type.body,
                        color = colors.textPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CouiAccent.entries.forEach { accent ->
                            val selected = accent.id == settings.accentId
                            val swatch = if (colors.isDark) accent.dark else accent.light
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(swatch, CircleShape)
                                    .couiClickable(shape = CircleShape) {
                                        state.updateSettings { it.copy(accentId = accent.id) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    CouiIcon(CouiIcons.Check, tint = colors.onAccent, size = 16.dp)
                                }
                            }
                        }
                    }

                    // ---------- 液态玻璃 ----------
                    CouiText(
                        text = "液态玻璃",
                        modifier = Modifier.padding(top = 20.dp),
                        style = CouiTheme.type.body,
                        color = colors.textPrimary,
                    )
                    CouiSegmented(
                        options = GlassMode.entries,
                        selected = settings.glassMode,
                        onSelect = { mode -> state.updateSettings { it.copy(glassMode = mode) } },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        label = { it.label },
                    )
                    CouiText(
                        text = when {
                            settings.glassMode == GlassMode.OFF -> "导航与弹层使用不透明卡片"
                            settings.glassEnabled(state.platform.isHyperOs) -> "已开启 · 导航栏与对话框为半透明玻璃"
                            else -> "自动模式下检测到 HyperOS 才开启，当前设备未检测到"
                        },
                        modifier = Modifier.padding(top = 8.dp),
                        style = CouiTheme.type.caption,
                        color = colors.textTertiary,
                    )
                }
            }
        }

        // ---------- 导航 ----------
        item(key = "nav-header") { SectionHeader("导航") }
        item(key = "nav") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    CouiText("导航切换栏位置", style = CouiTheme.type.body, color = colors.textPrimary)
                    CouiSegmented(
                        options = NavPosition.entries,
                        selected = settings.navPosition,
                        onSelect = { position ->
                            state.updateSettings { it.copy(navPosition = position) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        label = { if (it == NavPosition.TOP) "顶部" else "底部" },
                    )
                }
            }
        }
        item(key = "start-page") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                CouiRow(
                    title = "启动页面",
                    subtitle = "打开应用后直接进入「${settings.startTab.label}」",
                    position = cardListPositionOf(0, 1),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            StartPageSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
            }
        }
        item(key = "nav-footer") {
            SectionFooter("启动页面只影响冷启动停在哪个页面；顶部模式下导航胶囊固定在状态栏下方，两种模式的页面内边距各自独立计算。")
        }

        // ---------- 记账 ----------
        item(key = "ledger-header") { SectionHeader("记账") }
        item(key = "ledger") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                CouiRow(
                    title = "货币符号",
                    position = cardListPositionOf(0, 2),
                    trailing = {
                        CouiText(settings.currencySymbol, style = CouiTheme.type.footnote, color = colors.textSecondary)
                    },
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            CurrencySheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
                CouiRow(
                    title = "月度预算",
                    subtitle = if (settings.monthlyBudgetCents > 0) {
                        Money.format(settings.monthlyBudgetCents, settings.currencySymbol)
                    } else {
                        "未设置"
                    },
                    position = cardListPositionOf(1, 2),
                    showArrow = true,
                    onClick = {
                        overlay.show(OverlayStyle.Dialog) {
                            BudgetDialog(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
            }
        }

        // ---------- 工时 ----------
        item(key = "work-header") { SectionHeader("工时") }
        item(key = "work") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                CouiRow(
                    title = "默认时薪",
                    subtitle = if (settings.hourlyRateCents > 0) {
                        "${Money.format(settings.hourlyRateCents, settings.currencySymbol)} / 小时 · 只影响之后新建的记录"
                    } else {
                        "未设置，记下的收入会是 0"
                    },
                    position = cardListPositionOf(0, 1),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            HourlyRateDialog(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
            }
        }
        item(key = "work-footer") {
            SectionFooter("工时页按「时薪 × 计薪分钟」估算收入，不会自动写进账本，避免同一笔收入被记两次。")
        }

        // ---------- 取件码 ----------
        item(key = "pickup-header") { SectionHeader("取件码") }
        item(key = "pickup") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                CouiRow(
                    title = "快递房规则",
                    subtitle = "${state.stations.size} 个快递房",
                    position = cardListPositionOf(0, 3),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            StationsSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
                CouiRow(
                    title = "识别规则",
                    subtitle = "${settings.parse.codeKeywords.size} 个关键词 · " +
                        if (settings.parse.fallbackCode) "无关键词时按形状识别" else "只认关键词",
                    position = cardListPositionOf(1, 3),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            ParseOptionsSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
                CouiRow(
                    title = "已取记录保留",
                    subtitle = if (settings.pickupRetentionDays == 0) "永久保留" else "${settings.pickupRetentionDays} 天",
                    position = cardListPositionOf(2, 3),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            RetentionSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
            }
        }

        // ---------- 软件更新（原来「关于」里的检查更新、更新日志并到这里） ----------
        item(key = "update-header") { SectionHeader("软件更新") }
        item(key = "update") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                CouiRow(
                    title = "当前版本",
                    subtitle = "${state.platform.appVersion} · ${state.platform.osName}",
                    position = cardListPositionOf(0, 6),
                )
                CouiRow(
                    title = "检查更新",
                    subtitle = when {
                        checking -> "正在查询 GitHub Releases…"
                        pending != null -> "发现 v${pending.version} · 当前 ${state.platform.appVersion}"
                        else -> "${AppConfig.GITHUB_OWNER}/${AppConfig.GITHUB_REPO} · 只读版本号"
                    },
                    position = cardListPositionOf(1, 6),
                    trailing = {
                        if (checking) {
                            StatusPill(text = "检查中", tone = StatusTone.Accent)
                        } else if (pending != null) {
                            StatusPill(text = "v${pending.version}", tone = StatusTone.Accent)
                        } else {
                            CouiIcon(
                                icon = CouiIcons.Refresh,
                                tint = colors.textTertiary,
                                size = 14.dp,
                            )
                        }
                    },
                    onClick = { checkForUpdate() },
                )
                CouiRow(
                    title = "更新日志",
                    subtitle = "最新 v${Changelog.entries.first().version} · ${Changelog.entries.first().date}",
                    position = cardListPositionOf(2, 6),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            ChangelogSheet(
                                currentVersion = state.platform.appVersion,
                                onClose = { overlay.dismiss() },
                            )
                        }
                    },
                )
                CouiRow(
                    title = "GitHub 下载镜像",
                    subtitle = settings.mirrorDisplayName,
                    position = cardListPositionOf(3, 6),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            MirrorSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
                // 项目主页归到「软件更新」：找新版、看源码、提 issue 是同一件事
                CouiRow(
                    title = "项目主页",
                    subtitle = AppConfig.GITHUB_URL.removePrefix("https://"),
                    position = cardListPositionOf(4, 6),
                    showArrow = true,
                    trailing = {
                        CouiIcon(icon = CouiIcons.ArrowUpRight, tint = colors.textTertiary, size = 15.dp)
                    },
                    onClick = { state.platform.openUrl(AppConfig.GITHUB_URL) },
                )
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(CouiTheme.dimens.hairline)
                            .background(colors.separator),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            CouiText("启动时自动检查", style = CouiTheme.type.body, color = colors.textPrimary)
                            CouiText(
                                text = "只读取版本号，不下载、不上传任何数据",
                                style = CouiTheme.type.footnote,
                                color = colors.textSecondary,
                            )
                        }
                        CouiSwitch(
                            checked = settings.autoCheckUpdate,
                            onCheckedChange = { enabled ->
                                state.updateSettings { it.copy(autoCheckUpdate = enabled) }
                            },
                        )
                    }
                }
            }
        }
        item(key = "update-footer") {
            SectionFooter(
                "下载地址由「镜像前缀 + GitHub 原始链接」拼成。镜像不可用时可在上面改成自定义前缀，无需重新发版。",
            )
        }

        // ---------- 数据 ----------
        item(key = "data-header") { SectionHeader("数据") }
        item(key = "data") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                CouiRow(
                    title = "导出备份",
                    subtitle = "全部 / 仅记账 / 仅取件码 / 仅工时，生成后可选打开或分享",
                    position = cardListPositionOf(0, 4),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            ExportSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
                CouiRow(
                    title = "WebDAV 备份",
                    subtitle = if (settings.webdavConfigured) {
                        "${settings.webdavDisplay} · 含设置与全部数据"
                    } else {
                        "未配置 · 可上传到坚果云等支持 WebDAV 的网盘"
                    },
                    position = cardListPositionOf(1, 4),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            WebDavSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
                CouiRow(
                    title = "清空记账数据",
                    position = cardListPositionOf(2, 4),
                    titleColor = colors.danger,
                    onClick = {
                        overlay.show(OverlayStyle.Dialog) {
                            ConfirmActionDialog(
                                title = "清空记账数据？",
                                message = "所有账目与账户余额会被清零，快递房与取件码不受影响。此操作不可撤销。",
                                confirmText = "清空",
                                destructive = true,
                                onConfirm = {
                                    overlay.dismiss()
                                    scope.launch {
                                        state.clearLedger()
                                        toast.show("记账数据已清空")
                                    }
                                },
                                onDismiss = { overlay.dismiss() },
                            )
                        }
                    },
                )
                CouiRow(
                    title = "清空取件码",
                    position = cardListPositionOf(3, 4),
                    titleColor = colors.danger,
                    onClick = {
                        overlay.show(OverlayStyle.Dialog) {
                            ConfirmActionDialog(
                                title = "清空取件码？",
                                message = "待取与历史包裹都会删除，快递房规则保留。",
                                confirmText = "清空",
                                destructive = true,
                                onConfirm = {
                                    overlay.dismiss()
                                    scope.launch {
                                        state.clearPickups()
                                        toast.show("取件码已清空")
                                    }
                                },
                                onDismiss = { overlay.dismiss() },
                            )
                        }
                    },
                )
            }
        }

        // ---------- 关于 ----------
        item(key = "about-header") { SectionHeader("关于") }
        item(key = "about") {
            GroupCard(Modifier.padding(horizontal = 16.dp)) {
                CouiRow(
                    title = "应用",
                    subtitle = "${AppConfig.APP_NAME} · 记账 + 取件码 + 工时",
                    position = cardListPositionOf(0, 3),
                )
                CouiRow(
                    title = "数据存放",
                    subtitle = "本机 SQLite + 系统偏好，没有账号、后端与遥测",
                    position = cardListPositionOf(1, 3),
                )
                // 依赖与致谢合成一个入口：两份清单都不短，常驻会把设置页拉得很长
                CouiRow(
                    title = "开源依赖与致谢",
                    subtitle = "${Credits.dependencies.size} 个依赖 · ${Credits.references.size} 个参考项目 · 许可说明",
                    position = cardListPositionOf(2, 3),
                    showArrow = true,
                    onClick = {
                        overlay.show {
                            CreditsSheet(state = state, onClose = { overlay.dismiss() })
                        }
                    },
                )
            }
        }

        item(key = "about-footer") {
            SectionFooter(
                "没有账号、没有后端、没有广告与遥测。账本存在设备内的 SQLite，设置存在系统偏好里；" +
                    "唯一的联网行为是你主动触发的更新检查与下载。",
            )
        }
    }
}
