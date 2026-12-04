package com.pocketbox.core.data.backup

import com.pocketbox.core.data.repository.LedgerRepository
import com.pocketbox.core.data.repository.PickupRepository
import com.pocketbox.core.data.repository.WorkRepository
import com.pocketbox.core.model.AppSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 导出范围。四选一，避免只想备份记账的人也被塞进一坨取件码。
 * id 同时用于 JSON 的 scope 字段与文件名，保持可读。
 */
enum class ExportScope(
    val id: String,
    val label: String,
    val detail: String,
) {
    ALL(
        id = "all",
        label = "全部数据",
        detail = "设置项、账目、取件记录与工时班次",
    ),
    LEDGER(
        id = "ledger",
        label = "仅记账",
        detail = "账户余额、分类与全部账目，不含取件码与工时",
    ),
    PICKUP(
        id = "pickup",
        label = "仅取件码",
        detail = "快递房规则与待取 / 已取记录，不含账目",
    ),
    WORK(
        id = "work",
        label = "仅工时",
        detail = "小时工记账的全部班次，不含账目与取件码",
    ),
}

/**
 * 结构化 JSON 快照。用途是「把数据从这台设备带走」，
 * 因此字段用自解释的驼峰命名，方便人工查看或二次处理。
 *
 * 未选中的范围整段不输出（而不是输出空数组）：
 * 这样拿到文件的人一眼能看出这份备份里有什么。
 *
 * WebDAV 密码不写进文件：备份常常被发到网盘或聊天窗口，
 * 明文口令跟着跑出去风险太大，恢复到新设备后重新输入一次即可。
 */
object BackupExporter {

    const val SCHEMA_VERSION = 2

    private val json = Json { prettyPrint = true }

    suspend fun export(
        ledger: LedgerRepository,
        pickup: PickupRepository,
        work: WorkRepository,
        settings: AppSettings,
        exportedAt: Long,
        scope: ExportScope = ExportScope.ALL,
    ): String {
        val withLedger = scope == ExportScope.ALL || scope == ExportScope.LEDGER
        val withPickup = scope == ExportScope.ALL || scope == ExportScope.PICKUP
        val withWork = scope == ExportScope.ALL || scope == ExportScope.WORK
        val withSettings = scope == ExportScope.ALL

        val payload = buildJsonObject {
            put("schema", SCHEMA_VERSION)
            put("scope", scope.id)
            put("exportedAt", exportedAt)

            if (withSettings) {
                put("settings", settingsJson(settings))
            }

            if (withLedger) {
                val accounts = ledger.accounts()
                val categories = ledger.categories()
                val entries = ledger.entries(from = 0L)
                put("accounts", buildJsonArray {
                    accounts.forEach { account ->
                        add(buildJsonObject {
                            put("id", account.id)
                            put("name", account.name)
                            put("type", account.type.name)
                            put("balanceCents", account.balanceCents)
                        })
                    }
                })
                put("categories", buildJsonArray {
                    categories.forEach { category ->
                        add(buildJsonObject {
                            put("id", category.id)
                            put("name", category.name)
                            put("kind", category.kind.name)
                            put("colorArgb", category.colorArgb)
                        })
                    }
                })
                put("entries", buildJsonArray {
                    entries.forEach { entry ->
                        add(buildJsonObject {
                            put("id", entry.id)
                            put("kind", entry.kind.name)
                            put("amountCents", entry.amountCents)
                            put("accountId", entry.accountId)
                            put("targetAccountId", entry.targetAccountId)
                            put("categoryId", entry.categoryId)
                            put("note", entry.note)
                            put("occurredAt", entry.occurredAt)
                        })
                    }
                })
            }

            if (withPickup) {
                val stations = pickup.stations()
                val pickups = pickup.pickups()
                put("stations", buildJsonArray {
                    stations.forEach { station ->
                        add(buildJsonObject {
                            put("id", station.id)
                            put("number", station.number)
                            put("name", station.name)
                            put("keywords", station.keywords.joinToString("|"))
                        })
                    }
                })
                put("pickups", buildJsonArray {
                    pickups.forEach { item ->
                        add(buildJsonObject {
                            put("id", item.id)
                            put("stationId", item.stationId)
                            put("code", item.code)
                            // shelf 同时承载驿站货架与快递柜柜号，见 PickupSmsParser
                            put("shelf", item.shelf)
                            put("phoneTail", item.phoneTail)
                            put("note", item.note)
                            put("status", item.status.name)
                            put("source", item.source.name)
                            put("receivedAt", item.receivedAt)
                            put("pickedAt", item.pickedAt)
                        })
                    }
                })
            }

            if (withWork) {
                put("workShifts", buildJsonArray {
                    work.allShifts().forEach { shift ->
                        add(buildJsonObject {
                            put("startedAt", shift.startedAt)
                            put("endedAt", shift.endedAt)
                            put("breakMinutes", shift.breakMinutes)
                            put("hourlyRateCents", shift.hourlyRateCents)
                            put("note", shift.note)
                        })
                    }
                })
            }
        }
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), payload)
    }

    private fun settingsJson(settings: AppSettings) = buildJsonObject {
        put("navPosition", settings.navPosition.name)
        put("themeMode", settings.themeMode.name)
        put("accentId", settings.accentId)
        put("glassMode", settings.glassMode.name)
        put("startPage", settings.startPage)
        put("currencySymbol", settings.currencySymbol)
        put("monthlyBudgetCents", settings.monthlyBudgetCents)
        put("pickupRetentionDays", settings.pickupRetentionDays)
        put("hourlyRateCents", settings.hourlyRateCents)
        put("autoCheckUpdate", settings.autoCheckUpdate)
        put("hapticsEnabled", settings.hapticsEnabled)
        put("webdavUrl", settings.webdavUrl)
        put("webdavUser", settings.webdavUser)
        put("webdavPath", settings.webdavPath)
        put("parse", buildJsonObject {
            put("codeKeywords", buildJsonArray {
                settings.parse.codeKeywords.forEach { add(JsonPrimitive(it)) }
            })
            put("detectLocker", settings.parse.detectLocker)
            put("detectShelf", settings.parse.detectShelf)
            put("detectPhoneTail", settings.parse.detectPhoneTail)
            put("fallbackCode", settings.parse.fallbackCode)
            put("autoStation", settings.parse.autoStation)
            put("noteLength", settings.parse.noteLength)
        })
    }
}
