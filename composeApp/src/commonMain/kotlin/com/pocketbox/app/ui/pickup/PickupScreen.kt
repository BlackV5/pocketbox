package com.pocketbox.app.ui.pickup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiCheckbox
import com.pocketbox.core.designsystem.CouiEmptyState
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiPage
import com.pocketbox.core.designsystem.CouiRow
import com.pocketbox.core.designsystem.CouiSheet
import com.pocketbox.core.designsystem.CouiSquircleShape
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.LocalCouiOverlay
import com.pocketbox.core.designsystem.LocalCouiPageMetrics
import com.pocketbox.core.designsystem.StatusPill
import com.pocketbox.core.designsystem.StatusTone
import com.pocketbox.core.designsystem.cardListPositionOf
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.designsystem.glassSurface
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.PickupItem
import com.pocketbox.core.model.StationGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PickupScreen(state: PocketBoxAppState) {
    val scope = rememberCoroutineScope()
    val overlay = LocalCouiOverlay.current
    val toast = LocalToast.current
    val metrics = LocalCouiPageMetrics.current
    val listState = rememberLazyListState()

    var showHistory by remember { mutableStateOf(false) }
    var undoIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var undoVisible by remember { mutableStateOf(false) }
    // 正在播放删除动画的行：动画走完再真删，避免列表高度在一帧内突变
    var removingIds by remember { mutableStateOf(emptySet<Long>()) }
    // 撤销条是页面内的底部浮层，实测高度后交给 CouiPage，让「添加」按钮抬到它上面
    var undoBarHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    fun finish(ids: List<Long>) {
        scope.launch {
            state.markPicked(ids)
            undoIds = ids
            undoVisible = true
            // 撤销条本身已经写着「已取 N 件」，再弹一条同内容 Toast 会叠两层、还把按钮埋住
        }
    }

    // 撤销条不会自己走，但也不能一直占着底部：6 秒后收起，把位置还给「添加」按钮
    LaunchedEffect(undoVisible, undoIds) {
        if (undoVisible) {
            delay(6000)
            undoVisible = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        CouiPage(
            title = "取件码",
            subtitle = "${state.pendingCount} 件待取 · ${state.historyCount} 件已取",
            listState = listState,
            actions = {
                if (state.selectionMode) {
                    CouiText(
                        text = if (state.selectedIds.isEmpty()) "全选" else "已选 ${state.selectedIds.size}",
                        style = CouiTheme.type.footnote,
                        color = CouiTheme.colors.accent,
                        modifier = Modifier
                            .couiClickable(shape = CircleShape) {
                                if (state.selectedIds.isEmpty()) state.selectAll() else state.clearSelection()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            },
            floating = {
                CouiButton(
                    text = "添加",
                    onClick = {
                        overlay.show {
                            AddPickupSheet(state = state, onDismiss = { overlay.dismiss() })
                        }
                    },
                    icon = CouiIcons.Plus,
                    style = CouiButtonStyle.Large,
                    tone = CouiButtonTone.Primary,
                )
            },
            showFloating = !state.selectionMode,
            // 撤销条的底边在 bottomContentInset，按钮底边在 +10dp，要留 14dp 间隙，
            // 因此抬升量 = 条带高度 + 4dp；第一帧还没量到高度时先按 44dp 起跳，避免先重叠一下
            floatingLift = if (undoVisible && !state.selectionMode) {
                maxOf(undoBarHeight, 44.dp) + 4.dp
            } else {
                0.dp
            },
        ) {
            item(key = "pickup-overview") {
                OverviewCard(
                    pending = state.pendingCount,
                    picked = state.historyCount,
                    selectionMode = state.selectionMode,
                    onToggleSelection = {
                        if (state.selectionMode) state.clearSelection() else state.selectAll()
                    },
                )
            }

            if (state.stationGroups.isEmpty() && !state.pickupLoading) {
                item(key = "pickup-empty") {
                    CouiEmptyState(
                        icon = CouiIcons.Box,
                        title = "没有待取包裹",
                        description = "点「添加」手动录入，或粘贴快递短信自动识别取件码。",
                    )
                }
            }

            state.stationGroups.forEach { group ->
                item(key = "station-${group.station.id}") {
                    StationCard(
                        group = group,
                        state = state,
                        onCopy = { item ->
                            state.platform.copyToClipboard(item.code)
                            toast.show("已复制 ${item.code}")
                        },
                        onLongPress = { item ->
                            overlay.show {
                                PickupActionSheet(
                                    item = item,
                                    onPicked = {
                                        overlay.dismiss()
                                        finish(listOf(item.id))
                                    },
                                    onCopy = {
                                        overlay.dismiss()
                                        state.platform.copyToClipboard(item.code)
                                        toast.show("已复制 ${item.code}")
                                    },
                                    onDelete = {
                                        overlay.dismiss()
                                        scope.launch {
                                            state.deletePickup(item.id)
                                            toast.show("已删除 ${item.code}")
                                        }
                                    },
                                    onClose = { overlay.dismiss() },
                                )
                            }
                        },
                    )
                }
            }

            item(key = "history-header") {
                HistoryHeader(
                    count = state.historyCount,
                    expanded = showHistory,
                    onToggle = { showHistory = !showHistory },
                )
            }

            if (showHistory) {
                if (state.historyItems.isEmpty()) {
                    item(key = "history-empty") {
                        CouiText(
                            text = "还没有已取记录",
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
                            style = CouiTheme.type.footnote,
                            color = CouiTheme.colors.textTertiary,
                        )
                    }
                } else {
                    item(key = "history-list") {
                        GroupCard(Modifier.padding(horizontal = 16.dp)) {
                            state.historyItems.forEachIndexed { index, item ->
                                AnimatedVisibility(
                                    visible = item.id !in removingIds,
                                    // 先让这一行收缩再落库：直接删会让整张卡片瞬间变矮，
                                    // 列表高度突变，视觉上就是「乱跳」一下
                                    enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                                    exit = fadeOut(tween(140)) +
                                        shrinkVertically(tween(220), shrinkTowards = Alignment.Top),
                                ) {
                                    HistoryRow(
                                        item = item,
                                        position = cardListPositionOf(index, state.historyItems.size),
                                        onRestore = {
                                            scope.launch {
                                                state.restorePickup(item.id)
                                                toast.show("已恢复到待取")
                                            }
                                        },
                                        onDelete = {
                                            removingIds = removingIds + item.id
                                            scope.launch {
                                                delay(240)
                                                state.deletePickup(item.id)
                                                removingIds = removingIds - item.id
                                                toast.show("已删除")
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.selectionMode) {
            SelectionBar(
                count = state.selectedIds.size,
                onDelete = {
                    scope.launch {
                        val count = state.selectedIds.size
                        state.deleteSelected()
                        toast.show("已删除 $count 件")
                    }
                },
                onPick = {
                    val ids = state.selectedIds.toList()
                    finish(ids)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = metrics.bottomContentInset),
            )
        }

        AnimatedVisibility(
            visible = undoVisible && !state.selectionMode,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = metrics.bottomContentInset),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            UndoBar(
                count = undoIds.size,
                onUndo = {
                    scope.launch {
                        state.restorePickups(undoIds)
                        undoVisible = false
                        toast.show("已撤销")
                    }
                },
                onDismiss = { undoVisible = false },
                modifier = Modifier.onSizeChanged {
                    undoBarHeight = with(density) { it.height.toDp() }
                },
            )
        }
    }
}

@Composable
private fun OverviewCard(
    pending: Int,
    picked: Int,
    selectionMode: Boolean,
    onToggleSelection: () -> Unit,
) {
    val colors = CouiTheme.colors
    GroupCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CouiText("待取包裹", style = CouiTheme.type.caption, color = colors.textSecondary)
                Row(verticalAlignment = Alignment.Bottom) {
                    CouiText(
                        text = pending.toString(),
                        style = CouiTheme.type.largeTitle,
                        color = colors.textPrimary,
                    )
                    CouiText(
                        text = "件",
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                        style = CouiTheme.type.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                CouiText("已取", style = CouiTheme.type.caption, color = colors.textSecondary)
                CouiText(
                    text = picked.toString(),
                    style = CouiTheme.type.title2,
                    color = colors.textTertiary,
                )
            }
            CouiButton(
                text = if (selectionMode) "退出批量" else "批量管理",
                onClick = onToggleSelection,
                modifier = Modifier.padding(start = 14.dp),
                style = CouiButtonStyle.Small,
                tone = CouiButtonTone.Default,
            )
        }
    }
}

@Composable
private fun StationCard(
    group: StationGroup,
    state: PocketBoxAppState,
    onCopy: (PickupItem) -> Unit,
    onLongPress: (PickupItem) -> Unit,
) {
    val colors = CouiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = group.station.badge,
                style = CouiTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accent,
            )
            CouiText(
                text = group.station.name,
                modifier = Modifier.padding(start = 8.dp),
                style = CouiTheme.type.footnote,
                color = colors.textSecondary,
            )
            Spacer(Modifier.weight(1f))
            CouiText(
                text = "${group.pendingCount} 件",
                style = CouiTheme.type.caption,
                color = colors.textTertiary,
            )
        }
        GroupCard(Modifier.padding(horizontal = 16.dp)) {
            group.items.forEachIndexed { index, item ->
                PickupRowView(
                    item = item,
                    selectionMode = state.selectionMode,
                    selected = item.id in state.selectedIds,
                    showDivider = index > 0,
                    onToggle = { state.toggleSelection(item.id) },
                    onCopy = { onCopy(item) },
                    onLongPress = { onLongPress(item) },
                )
            }
        }
    }
}

@Composable
private fun PickupRowView(
    item: PickupItem,
    selectionMode: Boolean,
    selected: Boolean,
    showDivider: Boolean,
    onToggle: () -> Unit,
    onCopy: () -> Unit,
    onLongPress: () -> Unit,
) {
    val colors = CouiTheme.colors
    Column(Modifier.fillMaxWidth()) {
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp)
                    .height(CouiTheme.dimens.hairline)
                    .background(colors.separator),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .couiClickable(
                    shape = CouiSquircleShape(0.dp),
                    onLongClick = onLongPress,
                    onClick = onToggle,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiCheckbox(
                checked = if (selectionMode) selected else false,
                onCheckedChange = { onToggle() },
                size = 22.dp,
                modifier = Modifier.padding(end = 12.dp),
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CouiText(
                        text = item.code,
                        style = CouiTheme.type.mono.copy(fontSize = 20.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    if (item.shelf.isNotBlank()) {
                        Box(Modifier.padding(start = 8.dp)) {
                            StatusPill(text = item.shelf, tone = StatusTone.Accent)
                        }
                    }
                }
                val subtitle = listOfNotNull(
                    item.phoneTail.takeIf { it.isNotBlank() }?.let { "尾号 $it" },
                    item.note.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                CouiText(
                    text = subtitle.ifEmpty {
                        if (item.status == com.pocketbox.core.model.PickupStatus.PICKED) "已取" else "等待取件"
                    },
                    modifier = Modifier.padding(top = 2.dp),
                    style = CouiTheme.type.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            CouiButton(
                text = "复制",
                onClick = onCopy,
                style = CouiButtonStyle.Small,
                tone = CouiButtonTone.Default,
            )
        }
    }
}

@Composable
private fun HistoryHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp)
            .couiClickable(shape = CircleShape, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = "历史包裹",
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textSecondary,
        )
        CouiText(
            text = " $count",
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textTertiary,
        )
        Spacer(Modifier.weight(1f))
        CouiIcon(
            icon = if (expanded) CouiIcons.ChevronDown else CouiIcons.ChevronRight,
            tint = CouiTheme.colors.textTertiary,
            size = 14.dp,
        )
    }
}

@Composable
private fun HistoryRow(
    item: PickupItem,
    position: com.pocketbox.core.designsystem.CardListPosition,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    CouiRow(
        title = item.code,
        subtitle = "已取 · ${Dates.dayLabel(Dates.toLocalDate(item.pickedAt ?: item.receivedAt))}",
        position = position,
        trailing = {
            CouiButton(
                text = "恢复",
                onClick = onRestore,
                style = CouiButtonStyle.Small,
                tone = CouiButtonTone.Default,
            )
            Box(Modifier.width(8.dp))
            CouiButton(
                text = "删除",
                onClick = onDelete,
                style = CouiButtonStyle.Small,
                tone = CouiButtonTone.Danger,
            )
        },
    )
}

@Composable
private fun SelectionBar(
    count: Int,
    onDelete: () -> Unit,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(shape = CircleShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CouiText(
            text = "已选 $count 件",
            modifier = Modifier.padding(start = 6.dp),
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textSecondary,
        )
        Spacer(Modifier.weight(1f))
        CouiButton(
            text = "删除",
            onClick = onDelete,
            style = CouiButtonStyle.Large,
            tone = CouiButtonTone.Danger,
        )
        CouiButton(
            text = "确认已取",
            onClick = onPick,
            style = CouiButtonStyle.Large,
            tone = CouiButtonTone.Primary,
        )
    }
}

@Composable
private fun UndoBar(
    count: Int,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(shape = CircleShape)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = "已取 $count 件",
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textPrimary,
        )
        Spacer(Modifier.weight(1f))
        CouiText(
            text = "撤销",
            modifier = Modifier.couiClickable(shape = CircleShape, onClick = onUndo).padding(8.dp),
            style = CouiTheme.type.footnote.copy(fontWeight = FontWeight.Medium),
            color = CouiTheme.colors.accent,
        )
        CouiText(
            text = "关闭",
            modifier = Modifier.couiClickable(shape = CircleShape, onClick = onDismiss).padding(8.dp),
            style = CouiTheme.type.footnote,
            color = CouiTheme.colors.textTertiary,
        )
    }
}

@Composable
private fun PickupActionSheet(
    item: PickupItem,
    onPicked: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    CouiSheet(title = "包裹操作", onClose = onClose) {
        GroupCard {
            Column(Modifier.padding(18.dp)) {
                CouiText(
                    text = item.code,
                    style = CouiTheme.type.mono.copy(fontSize = 24.sp),
                    color = CouiTheme.colors.textPrimary,
                )
                CouiText(
                    text = listOfNotNull(
                        item.shelf.takeIf { it.isNotBlank() }?.let { "货架 $it" },
                        item.phoneTail.takeIf { it.isNotBlank() }?.let { "尾号 $it" },
                        "录入于 ${Dates.dayLabel(Dates.toLocalDate(item.receivedAt))}",
                    ).joinToString(" · "),
                    modifier = Modifier.padding(top = 6.dp),
                    style = CouiTheme.type.footnote,
                    color = CouiTheme.colors.textSecondary,
                )
            }
        }
        GroupCard(Modifier.padding(top = 12.dp)) {
            CouiRow(
                title = "确认已取",
                position = com.pocketbox.core.designsystem.CardListPosition(true, false),
                leading = { CouiIcon(CouiIcons.CircleCheck, tint = CouiTheme.colors.success, size = 22.dp) },
                onClick = onPicked,
            )
            CouiRow(
                title = "复制取件码",
                position = com.pocketbox.core.designsystem.CardListPosition(false, false),
                leading = { CouiIcon(CouiIcons.Copy, tint = CouiTheme.colors.textSecondary, size = 22.dp) },
                onClick = onCopy,
            )
            CouiRow(
                title = "删除包裹",
                position = com.pocketbox.core.designsystem.CardListPosition(false, true),
                leading = { CouiIcon(CouiIcons.Trash, tint = CouiTheme.colors.danger, size = 22.dp) },
                titleColor = CouiTheme.colors.danger,
                onClick = onDelete,
            )
        }
    }
}
