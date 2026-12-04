package com.pocketbox.app.ui.pickup

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pocketbox.app.PocketBoxAppState
import com.pocketbox.app.ui.LocalToast
import com.pocketbox.app.ui.SelectChip
import com.pocketbox.core.data.repository.NewPickup
import com.pocketbox.core.data.sms.ParsedPickup
import com.pocketbox.core.data.sms.PickupSmsParser
import com.pocketbox.core.designsystem.CouiButton
import com.pocketbox.core.designsystem.CouiButtonStyle
import com.pocketbox.core.designsystem.CouiButtonTone
import com.pocketbox.core.designsystem.CouiIcon
import com.pocketbox.core.designsystem.CouiIcons
import com.pocketbox.core.designsystem.CouiRow
import com.pocketbox.core.designsystem.CouiSegmented
import com.pocketbox.core.designsystem.CouiSheet
import com.pocketbox.core.designsystem.CouiTextField
import com.pocketbox.core.designsystem.CouiText
import com.pocketbox.core.designsystem.CouiTheme
import com.pocketbox.core.designsystem.GroupCard
import com.pocketbox.core.designsystem.cardListPositionOf
import com.pocketbox.core.designsystem.couiClickable
import com.pocketbox.core.model.PickupSource
import kotlinx.coroutines.launch

private enum class InputMode(val label: String) {
    Manual("手动录入"),
    Paste("粘贴识别"),
}

/** 取件地点有两种：驿站按货架找，快递柜按柜号找。 */
private enum class PlaceKind(val label: String) {
    Station("驿站代收"),
    Locker("快递柜"),
}

@Composable
fun AddPickupSheet(state: PocketBoxAppState, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current

    var mode by remember { mutableStateOf(InputMode.Manual) }
    var place by remember { mutableStateOf(PlaceKind.Station) }
    var stationId by remember { mutableStateOf(state.stations.firstOrNull()?.id ?: 0L) }
    var code by remember { mutableStateOf("") }
    var shelf by remember { mutableStateOf("") }
    var lockerNumber by remember { mutableStateOf("") }
    var tail by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var pasteText by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf<List<ParsedPickup>>(emptyList()) }

    // 快递柜只填「几号柜」，归属点位按编号自动对上（3号柜 → 3号点位），
    // 对不上才回落到上面选中的点位，避免多一个必填项
    val lockerStation = state.stations.firstOrNull { it.number == lockerNumber.toIntOrNull() }
    val resolvedStationId = if (place == PlaceKind.Locker) lockerStation?.id ?: stationId else stationId
    val targetStation = state.stations.firstOrNull { it.id == resolvedStationId }

    val canSave = when (mode) {
        InputMode.Manual -> code.isNotBlank() &&
            resolvedStationId != 0L &&
            (place == PlaceKind.Station || lockerNumber.isNotBlank())
        InputMode.Paste -> parsed.isNotEmpty()
    }

    fun runParse(text: String) {
        pasteText = text.take(600)
        parsed = PickupSmsParser.parse(pasteText, state.stations, state.settings.parse)
        if (parsed.isEmpty()) toast.show("没识别到取件码，可手动录入")
    }

    CouiSheet(
        title = "添加取件码",
        onClose = onDismiss,
        footer = {
            CouiButton(
                text = when (mode) {
                    InputMode.Manual -> "保存"
                    InputMode.Paste -> if (parsed.isEmpty()) "先识别" else "添加 ${parsed.size} 件"
                },
                onClick = {
                    scope.launch {
                        when (mode) {
                            InputMode.Manual -> {
                                val location = when (place) {
                                    PlaceKind.Locker -> "${lockerNumber.trim()}号柜"
                                    PlaceKind.Station -> shelf
                                }
                                val inserted = state.addPickups(
                                    listOf(
                                        NewPickup(
                                            stationId = resolvedStationId,
                                            code = code,
                                            shelf = location,
                                            phoneTail = tail,
                                            note = note,
                                            source = PickupSource.MANUAL,
                                        ),
                                    ),
                                )
                                onDismiss()
                                val label = if (location.isBlank()) code.trim() else "${code.trim()} · $location"
                                toast.show(if (inserted > 0) "已添加 $label" else "该取件码已在待取列表里")
                            }
                            InputMode.Paste -> {
                                val items = parsed.map { it ->
                                    NewPickup(
                                        stationId = if (it.stationId != 0L) it.stationId else stationId,
                                        code = it.code,
                                        shelf = it.shelf,
                                        phoneTail = it.phoneTail,
                                        note = it.note,
                                        source = PickupSource.SMS,
                                        rawSms = it.rawSms,
                                    )
                                }
                                val inserted = state.addPickups(items)
                                onDismiss()
                                toast.show(if (inserted > 0) "已添加 $inserted 件" else "识别到的取件码都已存在")
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                style = CouiButtonStyle.Large,
                tone = if (canSave) CouiButtonTone.Primary else CouiButtonTone.Default,
                enabled = canSave,
            )
        },
    ) {
        CouiSegmented(
            options = InputMode.entries,
            selected = mode,
            onSelect = {
                mode = it
                parsed = emptyList()
            },
            modifier = Modifier.fillMaxWidth(),
            label = { it.label },
        )

        when (mode) {
            InputMode.Manual -> {
                CouiSegmented(
                    options = PlaceKind.entries,
                    selected = place,
                    onSelect = { place = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    label = { it.label },
                )

                if (place == PlaceKind.Station) {
                    CouiText(
                        text = "快递房",
                        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
                        style = CouiTheme.type.caption,
                        color = CouiTheme.colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.stations.forEach { station ->
                            SelectChip(
                                text = "${station.badge} ${station.name}",
                                selected = stationId == station.id,
                                onClick = { stationId = station.id },
                            )
                        }
                    }
                } else {
                    CouiText(
                        text = "柜号决定归入哪个点位，取件码照抄柜机屏幕上的数字即可。",
                        modifier = Modifier.padding(top = 16.dp),
                        style = CouiTheme.type.footnote,
                        color = CouiTheme.colors.textSecondary,
                    )
                }

                CouiText(
                    text = "取件码",
                    modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.textSecondary,
                )
                CouiTextField(
                    value = code,
                    onValueChange = { code = it.take(20) },
                    placeholder = if (place == PlaceKind.Locker) "柜机上的取件码，如 12345678" else "例如 8-2-3021",
                    singleLine = true,
                )

                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        CouiText(
                            text = if (place == PlaceKind.Locker) "几号快递柜" else "货架 / 格口",
                            modifier = Modifier.padding(bottom = 8.dp),
                            style = CouiTheme.type.caption,
                            color = CouiTheme.colors.textSecondary,
                        )
                        if (place == PlaceKind.Locker) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CouiTextField(
                                    value = lockerNumber,
                                    onValueChange = { input ->
                                        lockerNumber = input.filter { it.isDigit() }.take(2).trimStart('0')
                                    },
                                    placeholder = "3",
                                    singleLine = true,
                                    keyboardType = KeyboardType.Number,
                                    modifier = Modifier.weight(1f),
                                )
                                CouiText(
                                    text = "号柜",
                                    style = CouiTheme.type.body,
                                    color = CouiTheme.colors.textSecondary,
                                )
                            }
                        } else {
                            CouiTextField(
                                value = shelf,
                                onValueChange = { shelf = it.take(12) },
                                placeholder = "A-12",
                                singleLine = true,
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        CouiText(
                            text = "手机尾号",
                            modifier = Modifier.padding(bottom = 8.dp),
                            style = CouiTheme.type.caption,
                            color = CouiTheme.colors.textSecondary,
                        )
                        CouiTextField(
                            value = tail,
                            onValueChange = { tail = it.filter { ch -> ch.isDigit() }.take(4) },
                            placeholder = "1234",
                            singleLine = true,
                            keyboardType = KeyboardType.Number,
                        )
                    }
                }

                val targetLine = buildString {
                    append("归入 ")
                    if (targetStation != null) append("${targetStation.badge} ${targetStation.name}") else append("未归类")
                    if (place == PlaceKind.Locker &&
                        lockerNumber.isNotBlank() &&
                        targetStation != null &&
                        lockerStation == null
                    ) {
                        append("（没有对应编号的点位，可在「快递房规则」里新增）")
                    }
                }
                CouiText(
                    text = targetLine,
                    modifier = Modifier.padding(top = 10.dp),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.textTertiary,
                )

                CouiText(
                    text = "备注",
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.textSecondary,
                )
                CouiTextField(
                    value = note,
                    onValueChange = { note = it.take(40) },
                    placeholder = "选填，例如「两件合并」",
                    singleLine = true,
                )
            }

            InputMode.Paste -> {
                CouiText(
                    text = "短信或柜机消息原文",
                    modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
                    style = CouiTheme.type.caption,
                    color = CouiTheme.colors.textSecondary,
                )
                CouiTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it.take(600) },
                    placeholder = "把取件短信粘贴到这里，点「识别取件码」",
                    singleLine = false,
                    minLines = 4,
                    maxLines = 6,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 复制过来的短信不用再手动粘贴一次：直接读剪贴板并识别
                    CouiButton(
                        text = "从剪贴板识别",
                        onClick = {
                            val text = state.platform.readClipboard()
                            if (text.isBlank()) toast.show("剪贴板里没有文本") else runParse(text)
                        },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Small,
                        tone = CouiButtonTone.Default,
                    )
                    CouiButton(
                        text = "识别取件码",
                        onClick = { runParse(pasteText) },
                        modifier = Modifier.weight(1f),
                        style = CouiButtonStyle.Small,
                        tone = CouiButtonTone.Default,
                        enabled = pasteText.isNotBlank(),
                    )
                }

                if (parsed.isNotEmpty()) {
                    CouiText(
                        text = "识别到 ${parsed.size} 个取件码",
                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                        style = CouiTheme.type.caption,
                        color = CouiTheme.colors.textSecondary,
                    )
                    GroupCard {
                        parsed.forEachIndexed { index, item ->
                            CouiRow(
                                title = item.code,
                                subtitle = listOfNotNull(
                                    item.stationName.takeIf { it != "未归类" },
                                    item.shelf.takeIf { it.isNotBlank() },
                                    item.phoneTail.takeIf { it.isNotBlank() }?.let { "尾号 $it" },
                                ).joinToString(" · ").ifEmpty { "将归入所选快递房" },
                                position = cardListPositionOf(index, parsed.size),
                                trailing = {
                                    // 识别多了可以当场剔掉，不必先加进去再删
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .couiClickable(shape = CircleShape) {
                                                parsed = parsed.filterNot { it.code == item.code }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CouiIcon(
                                            icon = CouiIcons.Close,
                                            tint = CouiTheme.colors.textTertiary,
                                            size = 14.dp,
                                        )
                                    }
                                },
                            )
                        }
                    }
                    CouiText(
                        text = "识别不准？到 设置 → 取件码 → 识别规则 里调关键词与识别字段。",
                        modifier = Modifier.padding(top = 8.dp),
                        style = CouiTheme.type.caption,
                        color = CouiTheme.colors.textTertiary,
                    )
                }
            }
        }

        CouiText(
            text = "解析只在本地进行：应用不申请短信权限，也不会上传任何内容。",
            modifier = Modifier.padding(top = 16.dp),
            style = CouiTheme.type.caption,
            color = CouiTheme.colors.textTertiary,
        )
    }
}
