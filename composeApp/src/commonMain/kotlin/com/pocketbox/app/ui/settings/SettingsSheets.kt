package com.pocketbox.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.app.AppConfig
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.app.ui.SelectChip
import com.pocketbox.core.data.backup.ExportScope
import com.pocketbox.core.data.sms.PickupSmsParser
import com.pocketbox.core.data.update.ReleaseInfo
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiCheckbox
import com.pocketbox.core.designsystem.CouiConfirmDialog
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiRow
import com.pocketbox.core.designsystem.CouiSheet
import com.pocketbox.core.designsystem.CouiSwitch
import com.pocketbox.core.designsystem.CouiSquircleShape
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTextField
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.StatusPill
import com.pocketbox.core.designsystem.StatusTone
import com.pocketbox.core.designsystem.cardListPositionOf
import com.pocketbox.core.designsystem.couiCard
import com.pocketbox.core.designsystem.glassSurface
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.model.AppSettings
import com.pocketbox.core.model.Currency
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.Mirrors
import com.pocketbox.core.model.Money
import com.pocketbox.core.model.ParseOptions
import com.pocketbox.core.model.Station
import com.pocketbox.core.model.StartPage
import kotlinx.coroutines.launch

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmText: String = "确定",
    dismissText: String = "取消",
    destructive: Boolean = false,
) {
    CouiConfirmDialog(
        title = title,
        message = message,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmText = confirmText,
        dismissText = dismissText,
        destructive = destructive,
    )
}

@Composable
fun CurrencySheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    // 清单在 model 层（含唯一性单测）：只保留半角 ¥，日元用 JP¥ 区分
    val symbols = Currency.options

    CouiSheet(title = "货币符号", onClose = onClose) {
        GroupCard {
            symbols.forEachIndexed { index, option ->
                CouiRow(
                    title = option.symbol,
                    subtitle = option.name,
                    position = cardListPositionOf(index, symbols.size),
                    trailing = {
                        if (state.settings.currencySymbol == option.symbol) {
                            CouiIcon(CouiIcons.Check, tint = CouiTheme.colors.accent, size = 18.dp)
                        }
                    },
                    onClick = {
                        scope.launch {
                            state.setCurrencySymbol(option.symbol)
                            toast.show("货币符号已切换为 ${option.symbol}")
                            onClose()
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun BudgetDialog(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var text by remember {
        mutableStateOf(
            if (state.settings.monthlyBudgetCents > 0) Money.plain(state.settings.monthlyBudgetCents) else "",
        )
    }
    val colors = CouiTheme.colors

    Column(
        modifier = Modifier
            .padding(horizontal = 28.dp)
            .fillMaxWidth()
            .couiCard(CouiSquircleShape(28.dp))
            .padding(22.dp),
    ) {
        CouiText("月度预算", style = CouiTheme.type.headline, color = colors.textPrimary)
        CouiText(
            text = "填 0 表示关闭预算追踪。预算只影响统计页的进度条，不会限制记账。",
            modifier = Modifier.padding(top = 6.dp),
            style = CouiTheme.type.footnote,
            color = colors.textSecondary,
        )
        Box(Modifier.padding(top = 16.dp)) {
            CouiTextField(
                value = text,
                onValueChange = { input ->
                    text = input.filter { it.isDigit() || it == '.' }.take(10)
                },
                placeholder = "0.00",
                keyboardType = KeyboardType.Decimal,
                singleLine = true,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiButton(
                text = "取消",
                onClick = onClose,
                modifier = Modifier.weight(1f),
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Default,
            )
            CouiButton(
                text = "保存",
                onClick = {
                    val cents = Money.parseToCents(text) ?: 0L
                    scope.launch {
                        state.updateSettings { it.copy(monthlyBudgetCents = cents) }
                        state.refreshLedger()
                        toast.show(if (cents == 0L) "已关闭预算" else "预算已设为 ${state.money(cents)}")
                        onClose()
                    }
                },
                modifier = Modifier.weight(1f),
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Primary,
            )
        }
    }
}

@Composable
fun RetentionSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val options = listOf(7 to "7 天", 30 to "30 天", 90 to "90 天", 0 to "永久保留")

    CouiSheet(title = "已取记录保留", onClose = onClose) {
        GroupCard {
            options.forEachIndexed { index, (days, label) ->
                CouiRow(
                    title = label,
                    subtitle = if (days == 0) "不自动清理，历史一直在" else "超过 $label 的已取记录会自动删除",
                    position = cardListPositionOf(index, options.size),
                    trailing = {
                        if (state.settings.pickupRetentionDays == days) {
                            CouiIcon(CouiIcons.Check, tint = CouiTheme.colors.accent, size = 18.dp)
                        }
                    },
                    onClick = {
                        scope.launch {
                            state.updateSettings { it.copy(pickupRetentionDays = days) }
                            state.purgeHistory()
                            toast.show("保留策略：$label")
                            onClose()
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun MirrorSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val settings = state.settings
    var selectedId by remember { mutableStateOf(settings.mirrorId) }
    var customPrefix by remember { mutableStateOf(settings.customMirrorPrefix) }
    var overridePrefix by remember { mutableStateOf(settings.mirrorPrefixOverride) }

    val effectivePrefix = when {
        overridePrefix.isNotBlank() -> overridePrefix
        selectedId == Mirrors.CUSTOM_ID -> customPrefix
        else -> Mirrors.presetOf(selectedId).prefix
    }
    val sample = Mirrors.downloadUrl(
        effectivePrefix,
        "https://github.com/${AppConfig.GITHUB_OWNER}/${AppConfig.GITHUB_REPO}/releases/download/v1.0.0/app.apk",
    )
    val valid = Mirrors.isValid(effectivePrefix)

    CouiSheet(
        title = "GitHub 下载镜像",
        onClose = onClose,
        footer = {
            CouiButton(
                text = "保存镜像设置",
                onClick = {
                    if (!valid) {
                        toast.show("前缀需要以 http:// 或 https:// 开头")
                        return@CouiButton
                    }
                    state.updateSettings {
                        it.copy(
                            mirrorId = selectedId,
                            customMirrorPrefix = Mirrors.normalize(customPrefix),
                            mirrorPrefixOverride = Mirrors.normalize(overridePrefix),
                        )
                    }
                    toast.show("已切换为 ${state.settings.mirrorDisplayName}")
                    onClose()
                },
                modifier = Modifier.fillMaxWidth(),
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Primary,
            )
        },
    ) {
        CouiText(
            text = "选择镜像",
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        GroupCard(Modifier.padding(top = 8.dp)) {
            val presets = Mirrors.presets
            presets.forEachIndexed { index, preset ->
                CouiRow(
                    title = preset.name,
                    subtitle = preset.prefix.ifEmpty { "直接访问 github.com" },
                    position = cardListPositionOf(index, presets.size + 1),
                    trailing = {
                        if (selectedId == preset.id) {
                            CouiIcon(CouiIcons.Check, tint = CouiTheme.colors.accent, size = 18.dp)
                        }
                    },
                    onClick = {
                        selectedId = preset.id
                        overridePrefix = ""
                    },
                )
            }
            CouiRow(
                title = "自定义",
                subtitle = "填写任意「前缀 + 原链接」型加速站",
                position = cardListPositionOf(presets.size, presets.size + 1),
                trailing = {
                    if (selectedId == Mirrors.CUSTOM_ID) {
                        CouiIcon(CouiIcons.Check, tint = CouiTheme.colors.accent, size = 18.dp)
                    }
                },
                onClick = {
                    selectedId = Mirrors.CUSTOM_ID
                    overridePrefix = ""
                },
            )
        }

        if (selectedId == Mirrors.CUSTOM_ID) {
            CouiText(
                text = "自定义前缀",
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textSecondary,
            )
            CouiTextField(
                value = customPrefix,
                onValueChange = { customPrefix = it.take(80) },
                placeholder = "https://example.com/",
                singleLine = true,
                keyboardType = KeyboardType.Uri,
            )
        }

        CouiText(
            text = "临时修正（可选）",
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        CouiTextField(
            value = overridePrefix,
            onValueChange = { overridePrefix = it.take(80) },
            placeholder = "留空则使用所选预设的前缀",
            singleLine = true,
            keyboardType = KeyboardType.Uri,
        )

        CouiText(
            text = "实际下载地址",
            modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .background(CouiTheme.colors.field, CouiSquircleShape(14.dp))
                .padding(12.dp),
        ) {
            CouiText(
                text = sample,
                style = CouiTheme.type.caption.copy(fontSize = 11.sp),
                color = if (valid) CouiTheme.colors.textSecondary else CouiTheme.colors.danger,
            )
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
                text = if (valid) "格式有效" else "格式无效",
                tone = if (valid) StatusTone.Success else StatusTone.Danger,
            )
            Spacer(Modifier.width(8.dp))
            CouiText(
                text = "镜像只是前缀，不会改变更新检查所用的 API。",
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textTertiary,
            )
        }
    }
}

@Composable
fun StationsSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var editing by remember { mutableStateOf<Station?>(null) }
    var draftName by remember { mutableStateOf("") }
    var draftKeywords by remember { mutableStateOf("") }
    var draftNumber by remember { mutableStateOf(1) }
    var confirmDelete by remember { mutableStateOf(false) }
    // 多选：长按任意一行进入，选中集合按 id 存，删除是批量删
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }

    fun toggleSelect(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    fun exitSelect() {
        selectMode = false
        selectedIds = emptySet()
        confirmBatchDelete = false
    }

    fun startEdit(station: Station) {
        editing = station
        draftName = station.name
        draftKeywords = station.keywords.joinToString("、")
        draftNumber = station.number
        confirmDelete = false
        exitSelect()
    }

    CouiSheet(title = "快递房规则", onClose = onClose) {
        CouiText(
            text = "短信解析用关键词判断包裹属于哪个快递房，命中任意一个即可。",
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textSecondary,
        )
        GroupCard(Modifier.padding(top = 10.dp)) {
            val stations = state.stations
            stations.forEachIndexed { index, station ->
                CouiRow(
                    title = "${station.badge} ${station.name}",
                    subtitle = station.keywords.take(3).joinToString(" / ").ifEmpty { "未设置关键词" },
                    position = cardListPositionOf(index, stations.size),
                    trailing = {
                        if (selectMode) {
                            CouiCheckbox(
                                checked = station.id in selectedIds,
                                onCheckedChange = { toggleSelect(station.id) },
                            )
                        } else {
                            CouiButton(
                                text = "编辑",
                                onClick = { startEdit(station) },
                                style = CouiButtonStyle.Small,
                                tone = CouiButtonTone.Default,
                            )
                        }
                    },
                    onClick = {
                        if (selectMode) toggleSelect(station.id) else startEdit(station)
                    },
                    onLongClick = {
                        if (!selectMode) {
                            editing = null
                            selectMode = true
                            selectedIds = setOf(station.id)
                        }
                    },
                )
            }
        }

        if (state.stations.size > 1 || selectMode) {
            if (selectMode) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CouiText(
                        text = "已选 ${selectedIds.size} 个",
                        modifier = Modifier.weight(1f),
                        style = CouiTheme.type.footnote,
                        color = CouiTheme.colors.textSecondary,
                    )
                    CouiButton(
                        text = if (selectedIds.size == state.stations.size) "取消全选" else "全选",
                        onClick = {
                            selectedIds = if (selectedIds.size == state.stations.size) {
                                emptySet()
                            } else {
                                state.stations.map { it.id }.toSet()
                            }
                        },
                        style = CouiButtonStyle.Small,
                        tone = CouiButtonTone.Default,
                    )
                    CouiButton(
                        text = "退出",
                        onClick = { exitSelect() },
                        modifier = Modifier.padding(start = 8.dp),
                        style = CouiButtonStyle.Small,
                        tone = CouiButtonTone.Default,
                    )
                }
            } else {
                CouiText(
                    text = "长按任意一行可以多选，批量删除不再用的快递房。",
                    modifier = Modifier.padding(top = 8.dp),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.textTertiary,
                )
            }
        }

        if (selectMode) {
            if (confirmBatchDelete) {
                CouiText(
                    text = "将删除所选的 ${selectedIds.size} 个快递房；已归入的包裹会留在原地，但不再按快递房分组。",
                    modifier = Modifier.padding(top = 12.dp),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.danger,
                )
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CouiButton(
                        text = "取消",
                        onClick = { confirmBatchDelete = false },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Large,
                        tone = CouiButtonTone.Default,
                    )
                    CouiButton(
                        text = "确认删除 ${selectedIds.size} 个",
                        onClick = {
                            val ids = selectedIds.toList()
                            scope.launch {
                                ids.forEach { state.deleteStation(it) }
                                toast.show("已删除 ${ids.size} 个快递房")
                                exitSelect()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Large,
                        tone = CouiButtonTone.Danger,
                    )
                }
            } else {
                CouiButton(
                    text = "删除所选（${selectedIds.size}）",
                    onClick = { confirmBatchDelete = true },
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                    style = CouiButtonStyle.Small,
                    tone = CouiButtonTone.Danger,
                    enabled = selectedIds.isNotEmpty(),
                )
            }
        } else {
            CouiButton(
                text = "新增快递房",
                onClick = {
                    scope.launch {
                        val number = state.nextStationNumber()
                        startEdit(
                            Station(
                                id = 0L,
                                number = number,
                                name = "${number}号快递房",
                                keywords = listOf("${number}号快递房", "${number}号房"),
                            ),
                        )
                    }
                },
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                style = CouiButtonStyle.Small,
                tone = CouiButtonTone.Default,
            )
        }

        val current = editing
        if (current != null) {
            CouiText(
                text = if (current.id == 0L) "新增快递房" else "编辑「${current.name}」",
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textSecondary,
            )
            CouiTextField(
                value = draftName,
                onValueChange = { draftName = it.take(20) },
                placeholder = "显示名称，例如 3号快递房",
                singleLine = true,
            )
            Box(Modifier.padding(top = 10.dp)) {
                CouiTextField(
                    value = draftKeywords,
                    onValueChange = { draftKeywords = it.take(120) },
                    placeholder = "关键词，用、或空格分隔",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 3,
                )
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CouiButton(
                    text = "保存",
                    onClick = {
                        val keywords = draftKeywords
                            .split('、', '，', ',', ' ', '/', '|')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        if (draftName.isBlank()) {
                            toast.show("名称不能为空")
                            return@CouiButton
                        }
                        scope.launch {
                            state.saveStation(
                                current.copy(
                                    name = draftName.trim(),
                                    number = draftNumber,
                                    keywords = keywords,
                                ),
                            )
                            toast.show("已保存「${draftName.trim()}」")
                            editing = null
                        }
                    },
                    modifier = Modifier.weight(1f),
                    style = CouiButtonStyle.Large,
                    tone = CouiButtonTone.Primary,
                )
                if (current.id != 0L) {
                    CouiButton(
                        text = "删除",
                        onClick = { confirmDelete = true },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Large,
                        tone = CouiButtonTone.Danger,
                    )
                }
            }
            if (confirmDelete) {
                CouiText(
                    text = "删除后，已归入该快递房的包裹会留在原地但不再分组显示。",
                    modifier = Modifier.padding(top = 10.dp),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.danger,
                )
                CouiButton(
                    text = "确认删除该快递房",
                    onClick = {
                        scope.launch {
                            state.deleteStation(current.id)
                            toast.show("已删除快递房")
                            editing = null
                            confirmDelete = false
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                    style = CouiButtonStyle.Small,
                    tone = CouiButtonTone.Danger,
                )
            }
        }
    }
}

@Composable
fun UpdateDialog(state: PocketBoxAppState, info: ReleaseInfo, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var downloading by remember { mutableStateOf(false) }
    val colors = CouiTheme.colors
    val prefix = state.settings.effectiveMirrorPrefix

    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .then(
                if (CouiTheme.isGlass) {
                    Modifier.glassSurface(CouiSquircleShape(28.dp))
                } else {
                    Modifier.couiCard(CouiSquircleShape(28.dp))
                },
            )
            .padding(22.dp),
    ) {
        CouiText(
            text = "发现新版本",
            style = CouiTheme.type.caption,
            color = colors.accent,
        )
        CouiText(
            text = "v${info.version}",
            modifier = Modifier.padding(top = 2.dp),
            style = CouiTheme.type.title2,
            color = colors.textPrimary,
        )
        CouiText(
            text = "当前 v${state.platform.appVersion} · 镜像 ${state.settings.mirrorDisplayName}" +
                if (info.apkSize > 0) " · ${info.apkSize / 1024} KB" else "",
            modifier = Modifier.padding(top = 6.dp),
            style = CouiTheme.type.footnote,
            color = colors.textSecondary,
        )
        if (info.notes.isNotBlank()) {
            Column(
                Modifier
                    .padding(top = 14.dp)
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                CouiText(
                    text = info.notes.take(1200),
                    style = CouiTheme.type.footnote,
                    color = colors.textSecondary,
                )
            }
        }
        CouiText(
            text = info.downloadUrl(prefix),
            modifier = Modifier.padding(top = 12.dp),
            style = CouiTheme.type.caption.copy(fontSize = 11.sp),
            color = colors.textTertiary,
        )
        if (downloading) {
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(text = "正在下载", tone = StatusTone.Accent)
                CouiText(
                    text = " 通过当前镜像获取安装包…",
                    style = CouiTheme.type.footnote,
                    color = colors.textSecondary,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CouiButton(
                text = "稍后",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Default,
            )
            CouiButton(
                text = "下载并安装",
                onClick = {
                    if (downloading) return@CouiButton
                    scope.launch {
                        downloading = true
                        runCatching { state.updateService.download(info, prefix) }
                            .onSuccess { bytes ->
                                val ok = state.platform.installApk(info.apkName, bytes)
                                if (ok) {
                                    onDismiss()
                                } else {
                                    state.platform.copyToClipboard(info.downloadUrl(prefix))
                                    toast.show("无法直接安装，下载链接已复制")
                                }
                            }
                            .onFailure { error ->
                                state.platform.copyToClipboard(info.downloadUrl(prefix))
                                toast.show("下载失败：${error.message ?: "未知错误"}，链接已复制")
                            }
                        downloading = false
                    }
                },
                modifier = Modifier.weight(1f),
                style = CouiButtonStyle.Large,
                tone = CouiButtonTone.Primary,
                enabled = !downloading,
            )
        }
        CouiText(
            text = "下载与安装完全由系统完成，应用不保留安装包。",
            modifier = Modifier.padding(top = 12.dp),
            style = CouiTheme.type.caption,
            color = colors.textTertiary,
        )
    }
}

/** 更新日志面板：只写用户能感知的变化，版本号与应用版本同源。 */
@Composable
fun ChangelogSheet(currentVersion: String, onClose: () -> Unit) {    val colors = CouiTheme.colors
    CouiSheet(title = "更新日志", onClose = onClose) {
        Changelog.entries.forEachIndexed { index, entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (index == 0) 2.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiText("v${entry.version}", style = CouiTheme.type.headline, color = colors.textPrimary)
                if (entry.version == currentVersion) {
                    Box(Modifier.padding(start = 8.dp)) {
                        StatusPill(text = "当前版本", tone = StatusTone.Accent)
                    }
                }
                Spacer(Modifier.weight(1f))
                CouiText(entry.date, style = CouiTheme.type.caption, color = colors.textTertiary)
            }
            CouiText(
                text = entry.summary,
                modifier = Modifier.padding(top = 2.dp),
                style = CouiTheme.type.footnote,
                color = colors.textSecondary,
            )
            GroupCard(Modifier.padding(top = 8.dp)) {
                entry.items.forEach { line ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp)) {
                        Box(
                            Modifier
                                .padding(top = 7.dp)
                                .size(5.dp)
                                .background(colors.accent, CircleShape),
                        )
                        CouiText(
                            text = line,
                            modifier = Modifier.padding(start = 10.dp),
                            style = CouiTheme.type.footnote,
                            color = colors.textPrimary,
                        )
                    }
                }
            }
        }
        CouiText(
            text = "版本号与「检查更新」读取同一处；这里只记录用户能感知的变化。",
            modifier = Modifier.padding(top = 18.dp),
            style = CouiTheme.type.caption,
            color = colors.textTertiary,
        )
    }
}

/**
 * 导出面板：先选范围，点下去立刻生成文件，再问「打开还是分享」。
 *
 * 早先是选完范围就直接弹系统分享，想用文件管理器另存一份的人没有出口；
 * 现在文件先落到 exports 目录，两个动作都由用户点。
 */
@Composable
fun ExportSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var busy by remember { mutableStateOf(false) }
    var exported by remember { mutableStateOf<ExportedBackup?>(null) }
    val file = exported

    CouiSheet(
        title = if (file == null) "导出备份" else "备份已生成",
        onClose = onClose,
        footer = if (file == null) {
            null
        } else {
            {
                CouiButton(
                    text = "完成",
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth(),
                    style = CouiButtonStyle.Large,
                )
            }
        },
    ) {
        if (file == null) {
            CouiText(
                text = "生成 JSON 文件，之后可以打开查看或分享到网盘。读取只发生在导出这一刻，不上传任何内容。",
                style = CouiTheme.type.footnote,
                color = CouiTheme.colors.textSecondary,
            )
            GroupCard(Modifier.padding(top = 10.dp)) {
                ExportScope.entries.forEachIndexed { index, option ->
                    CouiRow(
                        title = option.label,
                        subtitle = option.detail,
                        position = cardListPositionOf(index, ExportScope.entries.size),
                        showArrow = true,
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val json = state.exportJson(option)
                                val name = "pocketbox-${option.id}-${Dates.today()}.json"
                                val path = state.platform.writeExportFile(name, json)
                                busy = false
                                if (path == null) {
                                    state.platform.copyToClipboard(json)
                                    toast.show("写文件失败，已复制到剪贴板")
                                } else {
                                    exported = ExportedBackup(name = name, path = path, json = json)
                                }
                            }
                        },
                    )
                }
            }
            CouiText(
                text = if (busy) "正在生成…" else "文件名带范围标记（all / ledger / pickup / work），多份备份放在一起也分得清。",
                modifier = Modifier.padding(top = 12.dp),
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textTertiary,
            )
        } else {
            CouiText(
                text = "已生成 ${file.name}",
                style = CouiTheme.type.headline,
                color = CouiTheme.colors.textPrimary,
            )
            CouiText(
                text = file.path,
                modifier = Modifier.padding(top = 4.dp),
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textTertiary,
                maxLines = 2,
            )
            GroupCard(Modifier.padding(top = 12.dp)) {
                CouiRow(
                    title = "打开文件",
                    subtitle = "用文件管理器、记事本或网盘客户端打开",
                    position = cardListPositionOf(0, 3),
                    showArrow = true,
                    onClick = {
                        val ok = state.platform.openFile(file.path)
                        if (!ok) toast.show("没有能打开 JSON 的应用，试试分享")
                    },
                )
                CouiRow(
                    title = "分享文件",
                    subtitle = "发到聊天、邮件，或存进网盘",
                    position = cardListPositionOf(1, 3),
                    showArrow = true,
                    onClick = {
                        val ok = state.platform.shareFile(file.path)
                        if (!ok) toast.show("分享失败，可试试打开文件")
                    },
                )
                CouiRow(
                    title = "复制文件内容",
                    subtitle = "内容不大，也可以直接粘到备忘录里",
                    position = cardListPositionOf(2, 3),
                    onClick = {
                        state.platform.copyToClipboard(file.json)
                        toast.show("已复制到剪贴板")
                    },
                )
            }
            CouiText(
                text = "文件放在应用专属目录，卸载应用会一起消失。重要备份请用「分享」存到别处。",
                modifier = Modifier.padding(top = 12.dp),
                style = CouiTheme.type.caption,
                color = CouiTheme.colors.textTertiary,
            )
        }
    }
}

private data class ExportedBackup(val name: String, val path: String, val json: String)

/** 启动页面：冷启动后直接落在这一页。 */
@Composable
fun StartPageSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val options = StartPage.entries
    CouiSheet(title = "启动页面", onClose = onClose) {
        CouiText(
            text = "只影响冷启动时停在哪个页面，运行中切页不受限制。",
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textSecondary,
        )
        GroupCard(Modifier.padding(top = 10.dp)) {
            options.forEachIndexed { index, page ->
                CouiRow(
                    title = page.label,
                    position = cardListPositionOf(index, options.size),
                    trailing = {
                        if (state.settings.startTab == page) {
                            CouiIcon(CouiIcons.Check, tint = CouiTheme.colors.accent, size = 18.dp)
                        }
                    },
                    onClick = {
                        state.updateSettings { it.copy(startPage = page.id) }
                        onClose()
                    },
                )
            }
        }
    }
}

/** 默认时薪。工时页与补录面板都从这里取初值。 */
@Composable
fun HourlyRateDialog(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var text by remember {
        val current = state.settings.hourlyRateCents
        mutableStateOf(if (current > 0) Money.plain(current) else "")
    }
    val cents = Money.parseToCents(text)

    CouiSheet(
        title = "默认时薪",
        onClose = onClose,
        footer = {
            CouiButton(
                text = "保存",
                onClick = {
                    if (cents == null) {
                        toast.show("请输入数字，最多两位小数")
                    } else {
                        scope.launch {
                            state.setHourlyRate(cents)
                            toast.show("默认时薪已更新，只影响之后新建的班次")
                            onClose()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                style = CouiButtonStyle.Large,
                enabled = cents != null,
            )
        },
    ) {
        CouiText(
            text = "每小时收入（${state.settings.currencySymbol}）",
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        CouiTextField(
            value = text,
            onValueChange = { text = it.take(10) },
            placeholder = "25",
            keyboardType = KeyboardType.Decimal,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(15L, 20L, 25L, 30L).forEach { value ->
                val optionCents = value * 100
                SelectChip(
                    text = "${state.settings.currencySymbol}$value",
                    selected = cents == optionCents,
                    onClick = { text = value.toString() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        CouiText(
            text = "已经记下的班次保留当时的时薪，改这里不会追溯修改历史收入。",
            modifier = Modifier.padding(top = 12.dp),
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textTertiary,
        )
        Spacer(Modifier.size(8.dp))
    }
}

/**
 * 识别规则：关键词 + 字段开关 + 现场预览。
 *
 * 之前解析器把关键词写死，短信换了措辞就识别不出来，用户只能反馈「不好用」。
 * 现在每条规则都能改，改完立刻用预览框验证，不用先保存再去试。
 */
@Composable
fun ParseOptionsSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val parse = state.settings.parse
    var keywordText by remember { mutableStateOf(parse.keywordSpec) }
    var preview by remember { mutableStateOf("") }

    fun apply(next: ParseOptions) {
        state.updateSettings { it.copy(parse = next.normalized()) }
    }

    val result = remember(preview, parse, state.stations) {
        if (preview.isBlank()) emptyList() else PickupSmsParser.parse(preview, state.stations, parse)
    }

    CouiSheet(
        title = "识别规则",
        onClose = onClose,
        footer = {
            CouiButton(
                text = "完成",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
                style = CouiButtonStyle.Large,
            )
        },
    ) {
        CouiText(
            text = "取件码关键词",
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        CouiTextField(
            value = keywordText,
            onValueChange = { input ->
                keywordText = input.take(200)
                apply(parse.copy(codeKeywords = ParseOptions.cleanKeywords(input)))
            },
            placeholder = "取件码|开箱码|取件密码",
            singleLine = false,
            minLines = 2,
            maxLines = 3,
            modifier = Modifier.padding(top = 6.dp),
        )
        CouiText(
            text = "用竖线或逗号分隔。命中任意一个词后，紧跟的字母数字串会被当作取件码。",
            modifier = Modifier.padding(top = 6.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textTertiary,
        )

        CouiText(
            text = "识别哪些内容",
            modifier = Modifier.padding(top = 18.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        GroupCard(Modifier.padding(top = 6.dp)) {
            ParseToggleRow(
                title = "快递柜柜号",
                subtitle = "「3号柜」「柜机号：3」，位置显示为 3号柜",
                checked = parse.detectLocker,
                position = cardListPositionOf(0, 5),
                onCheckedChange = { apply(parse.copy(detectLocker = it)) },
            )
            ParseToggleRow(
                title = "货架 / 格口",
                subtitle = "「货架 A-12」「格口 8」",
                checked = parse.detectShelf,
                position = cardListPositionOf(1, 5),
                onCheckedChange = { apply(parse.copy(detectShelf = it)) },
            )
            ParseToggleRow(
                title = "手机尾号",
                subtitle = "「尾号 1234」，用于核对是不是自己的包裹",
                checked = parse.detectPhoneTail,
                position = cardListPositionOf(2, 5),
                onCheckedChange = { apply(parse.copy(detectPhoneTail = it)) },
            )
            ParseToggleRow(
                title = "没有关键词时按形状识别",
                subtitle = "抓 8-3-1024 这类取件码；老把订单号也认进来时可以关掉",
                checked = parse.fallbackCode,
                position = cardListPositionOf(3, 5),
                onCheckedChange = { apply(parse.copy(fallbackCode = it)) },
            )
            ParseToggleRow(
                title = "自动归入快递房",
                subtitle = "按关键词与「N号房」匹配；关掉后全部落到未归类，由你手动选",
                checked = parse.autoStation,
                position = cardListPositionOf(4, 5),
                onCheckedChange = { apply(parse.copy(autoStation = it)) },
            )
        }

        CouiText(
            text = "试一试",
            modifier = Modifier.padding(top = 20.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textSecondary,
        )
        CouiTextField(
            value = preview,
            onValueChange = { preview = it.take(600) },
            placeholder = "把收到的取件短信粘到这里",
            singleLine = false,
            minLines = 3,
            maxLines = 4,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (preview.isNotBlank()) {
            if (result.isEmpty()) {
                CouiText(
                    text = "没识别到取件码。可以补一个关键词，或打开「按形状识别」。",
                    modifier = Modifier.padding(top = 8.dp),
                    style = CouiTheme.type.footnote,
                    color = CouiTheme.colors.warning,
                )
            } else {
                GroupCard(Modifier.padding(top = 8.dp)) {
                    result.forEachIndexed { index, item ->
                        CouiRow(
                            title = item.code,
                            subtitle = buildString {
                                append(item.stationName)
                                if (item.shelf.isNotBlank()) append(" · ${item.shelf}")
                                if (item.phoneTail.isNotBlank()) append(" · 尾号 ${item.phoneTail}")
                            },
                            position = cardListPositionOf(index, result.size),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.size(8.dp))
    }
}

@Composable
private fun ParseToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    position: com.pocketbox.core.designsystem.CardListPosition,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = CouiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        if (!position.isFirst) {
            Box(
                Modifier
                    .padding(start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
                    .height(CouiTheme.dimens.hairline)
                    .background(colors.separator),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                CouiText(title, style = CouiTheme.type.body, color = colors.textPrimary)
                CouiText(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = CouiTheme.type.caption,
                    color = colors.textTertiary,
                )
            }
            CouiSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/**
 * WebDAV 备份：填地址 → 测试 → 上传 / 恢复。
 * 不引 dav 库，PUT/GET/PROPFIND 三个方法够用（见 WebDavClient）。
 */
@Composable
fun WebDavSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val settings = state.settings

    var url by remember { mutableStateOf(settings.webdavUrl) }
    var user by remember { mutableStateOf(settings.webdavUser) }
    var password by remember { mutableStateOf(settings.webdavPassword) }
    var path by remember { mutableStateOf(settings.webdavPath) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }

    fun persist() {
        state.updateSettings {
            it.copy(
                webdavUrl = url.trim(),
                webdavUser = user.trim(),
                webdavPassword = password,
                webdavPath = path.trim().ifBlank { AppSettings.DEFAULT_WEBDAV_PATH },
            )
        }
    }

    fun report(text: String, error: Boolean) {
        status = text
        statusError = error
    }

    CouiSheet(
        title = "WebDAV 备份",
        onClose = onClose,
        footer = {
            CouiButton(
                text = "完成",
                onClick = {
                    persist()
                    onClose()
                },
                modifier = Modifier.fillMaxWidth(),
                style = CouiButtonStyle.Large,
            )
        },
    ) {
        CouiText(
            text = "填 WebDAV 地址后，把「全部数据 + 设置」上传成一个 JSON；换设备时从这里拉回来。",
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textSecondary,
        )
        CouiTextField(
            value = url,
            onValueChange = { url = it.take(200) },
            placeholder = "https://dav.jianguoyun.com/dav/",
            keyboardType = KeyboardType.Uri,
            modifier = Modifier.padding(top = 12.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CouiTextField(
                value = user,
                onValueChange = { user = it.take(60) },
                placeholder = "用户名",
                modifier = Modifier.weight(1f),
            )
            CouiTextField(
                value = password,
                onValueChange = { password = it.take(80) },
                placeholder = "密码 / 应用密码",
                keyboardType = KeyboardType.Password,
                modifier = Modifier.weight(1f),
            )
        }
        CouiTextField(
            value = path,
            onValueChange = { path = it.take(120) },
            placeholder = AppSettings.DEFAULT_WEBDAV_PATH,
            modifier = Modifier.padding(top = 8.dp),
        )
        CouiText(
            text = "地址填到目录一级（末尾带 /），文件路径相对于它。密码只存在本机，不会写进备份文件。",
            modifier = Modifier.padding(top = 6.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textTertiary,
        )

        GroupCard(Modifier.padding(top = 14.dp)) {
            CouiRow(
                title = "测试连接",
                subtitle = "只发一次 PROPFIND，不读不写文件",
                position = cardListPositionOf(0, 3),
                enabled = !busy,
                trailing = {
                    if (busy) StatusPill(text = "请稍候", tone = StatusTone.Accent)
                },
                onClick = {
                    persist()
                    busy = true
                    report("正在连接…", false)
                    scope.launch {
                        val result = state.testWebDav()
                        busy = false
                        result
                            .onSuccess { report("连接正常，可以上传或恢复", false) }
                            .onFailure { report(it.message ?: "连接失败", true) }
                    }
                },
            )
            CouiRow(
                title = "上传备份",
                subtitle = "用本机数据覆盖云端文件；会先做一次完整导出",
                position = cardListPositionOf(1, 3),
                enabled = !busy,
                trailing = {
                    if (busy) StatusPill(text = "上传中", tone = StatusTone.Accent)
                },
                onClick = {
                    persist()
                    busy = true
                    report("正在上传…", false)
                    scope.launch {
                        val result = state.uploadWebDav()
                        busy = false
                        result
                            .onSuccess {
                                report("已上传：${state.settings.webdavPath}", false)
                                toast.show("已上传到 WebDAV")
                            }
                            .onFailure { report(it.message ?: "上传失败", true) }
                    }
                },
            )
            CouiRow(
                title = "从云端恢复",
                subtitle = "下载云端文件并覆盖本机；会先自动留一份本机备份",
                position = cardListPositionOf(2, 3),
                titleColor = CouiTheme.colors.danger,
                enabled = !busy,
                onClick = { confirmRestore = true },
            )
        }

        if (status != null) {
            CouiText(
                text = status.orEmpty(),
                modifier = Modifier.padding(top = 12.dp),
                style = CouiTheme.type.footnote,
                color = if (statusError) CouiTheme.colors.danger else CouiTheme.colors.success,
            )
        }

        if (confirmRestore) {
            GroupCard(Modifier.padding(top = 14.dp)) {
                Column(Modifier.padding(16.dp)) {
                    CouiText(
                        text = "恢复会覆盖本机全部账目、取件码、工时与设置",
                        style = CouiTheme.type.body,
                        color = CouiTheme.colors.textPrimary,
                    )
                    CouiText(
                        text = "覆盖前会把当前数据另存为 pocketbox-before-restore-日期.json，路径会在完成提示里给出。",
                        modifier = Modifier.padding(top = 4.dp),
                        style = CouiTheme.type.caption,
                        color = CouiTheme.colors.textTertiary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CouiButton(
                            text = "取消",
                            onClick = { confirmRestore = false },
                            modifier = Modifier.weight(1f),
                            style = CouiButtonStyle.Small,
                            tone = CouiButtonTone.Default,
                        )
                        CouiButton(
                            text = "下载并覆盖",
                            onClick = {
                                confirmRestore = false
                                busy = true
                                report("正在下载…", false)
                                scope.launch {
                                    val result = state.downloadWebDav()
                                    val json = result.getOrNull()
                                    if (json == null) {
                                        busy = false
                                        report(result.exceptionOrNull()?.message ?: "下载失败", true)
                                        return@launch
                                    }
                                    val restore = runCatching { state.restoreBackup(json) }
                                    busy = false
                                    restore
                                        .onSuccess { outcome ->
                                            report(
                                                buildString {
                                                    append(outcome.report.summary())
                                                    outcome.safetyPath?.let { append("\n覆盖前备份：$it") }
                                                },
                                                false,
                                            )
                                            toast.show(outcome.report.summary())
                                        }
                                        .onFailure {
                                            report(it.message ?: "备份文件解析失败", true)
                                        }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            style = CouiButtonStyle.Small,
                            tone = CouiButtonTone.Danger,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.size(8.dp))
    }
}

/** 开源依赖与致谢：两份清单一页看完，不再占设置页半屏。 */
@Composable
fun CreditsSheet(state: PocketBoxAppState, onClose: () -> Unit) {
    val colors = CouiTheme.colors

    CouiSheet(title = "开源依赖与致谢", onClose = onClose) {
        CouiText(
            text = "打包进安装包的依赖",
            style = CouiTheme.type.caption,
            color = colors.textSecondary,
        )
        GroupCard(Modifier.padding(top = 8.dp)) {
            Credits.dependencies.forEachIndexed { index, entry ->
                CreditRow(
                    entry = entry,
                    position = cardListPositionOf(index, Credits.dependencies.size),
                    onOpen = entry.url?.let { url -> { state.platform.openUrl(url) } },
                )
            }
        }
        CouiText(
            text = "以上是真正打进安装包的库，全部为 Apache-2.0 或公有领域许可，可随应用一起分发。点条目打开上游仓库。",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            style = CouiTheme.type.footnote,
            color = colors.textTertiary,
        )

        CouiText(
            text = "信息架构与视觉参考",
            modifier = Modifier.padding(top = 22.dp),
            style = CouiTheme.type.caption,
            color = colors.textSecondary,
        )
        GroupCard(Modifier.padding(top = 8.dp)) {
            Credits.references.forEachIndexed { index, entry ->
                CreditRow(
                    entry = entry,
                    position = cardListPositionOf(index, Credits.references.size),
                    onOpen = entry.url?.let { url -> { state.platform.openUrl(url) } },
                )
            }
        }
        CouiText(
            text = Credits.REFERENCE_NOTE,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            style = CouiTheme.type.footnote,
            color = colors.textTertiary,
        )
    }
}

/** 第三方清单一行的统一外观：名称 + 许可胶囊 + 可换行的说明，右侧箭头表示可跳转。 */
@Composable
private fun CreditRow(
    entry: CreditEntry,
    position: com.pocketbox.core.designsystem.CardListPosition,
    onOpen: (() -> Unit)?,
) {
    val colors = CouiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        if (!position.isFirst) {
            Box(
                Modifier
                    .padding(start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
                    .height(CouiTheme.dimens.hairline)
                    .background(colors.separator),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .couiClickable(
                    shape = RectangleShape,
                    enabled = onOpen != null,
                    onClick = onOpen,
                )
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CouiText(
                        text = entry.name,
                        style = CouiTheme.type.body,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    Box(Modifier.padding(start = 8.dp)) {
                        StatusPill(text = entry.license, tone = StatusTone.Neutral)
                    }
                }
                CouiText(
                    text = entry.detail,
                    modifier = Modifier.padding(top = 2.dp),
                    style = CouiTheme.type.footnote,
                    color = colors.textSecondary,
                    maxLines = 2,
                )
            }
            if (onOpen != null) {
                CouiIcon(
                    icon = CouiIcons.ArrowUpRight,
                    tint = colors.textTertiary,
                    size = 14.dp,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}
