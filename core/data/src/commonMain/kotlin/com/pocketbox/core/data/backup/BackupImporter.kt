package com.pocketbox.core.data.backup

import com.pocketbox.core.data.db.PocketBoxDatabase
import com.pocketbox.core.model.AccountType
import com.pocketbox.core.model.AppSettings
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.GlassMode
import com.pocketbox.core.model.NavPosition
import com.pocketbox.core.model.ParseOptions
import com.pocketbox.core.model.PickupSource
import com.pocketbox.core.model.PickupStatus
import com.pocketbox.core.model.StartPage
import com.pocketbox.core.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** 恢复完成后给界面看的一份账：恢复了多少条、带了哪些设置。 */
data class RestoreReport(
    val scope: String = "",
    val exportedAt: Long = 0L,
    val accounts: Int = 0,
    val categories: Int = 0,
    val entries: Int = 0,
    val stations: Int = 0,
    val pickups: Int = 0,
    val shifts: Int = 0,
    val settingsApplied: Boolean = false,
) {
    val total: Int get() = accounts + categories + entries + stations + pickups + shifts

    fun summary(): String = buildString {
        append("恢复完成：")
        val parts = buildList {
            if (entries > 0) add("$entries 笔账目")
            if (pickups > 0) add("$pickups 条取件记录")
            if (shifts > 0) add("$shifts 段工时")
            if (accounts > 0) add("$accounts 个账户")
            if (stations > 0) add("$stations 个快递房")
        }
        append(if (parts.isEmpty()) "没有可恢复的记录" else parts.joinToString("、"))
        if (settingsApplied) append("；设置项已套用")
    }
}

/**
 * 备份恢复。语义是「替换」而不是「合并」：
 * 备份代表某台设备某一刻的完整状态，合并会造出两边都没有的第三种状态，
 * 更难解释。所以导入前会先把本机现状另存一份（由调用方负责），
 * 界面上也会明确提示会覆盖。
 */
object BackupImporter {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 只解析，不落库。设置项单独返回，交给调用方决定是否套用。 */
    fun parse(raw: String): BackupSnapshot {
        val root = runCatching {
            json.parseToJsonElement(raw.trim()) as? JsonObject
        }.getOrNull() ?: error("不是有效的 JSON 备份文件")

        val schema = root.long("schema")?.toInt() ?: 0
        require(schema in 1..BackupExporter.SCHEMA_VERSION) {
            "备份版本 $schema 不受支持（当前最高 ${BackupExporter.SCHEMA_VERSION}）"
        }

        return BackupSnapshot(
            schema = schema,
            scope = root.str("scope") ?: "all",
            exportedAt = root.long("exportedAt") ?: 0L,
            settings = root["settings"]?.let { parseSettings(it) },
            // 只恢复文件里真实存在的部分：拿「仅取件码」的备份去恢复，不该顺手清空账本
            hasLedger = root.containsKey("accounts") || root.containsKey("entries"),
            hasPickup = root.containsKey("stations") || root.containsKey("pickups"),
            hasWork = root.containsKey("workShifts"),
            accounts = root.arr("accounts").map {
                AccountRow(
                    oldId = it.long("id") ?: 0L,
                    name = it.str("name").orEmpty().ifBlank { "账户" },
                    type = enumOf(it.str("type"), AccountType.OTHER),
                    balanceCents = it.long("balanceCents") ?: 0L,
                )
            },
            categories = root.arr("categories").map {
                CategoryRow(
                    oldId = it.long("id") ?: 0L,
                    name = it.str("name").orEmpty().ifBlank { "未分类" },
                    kind = enumOf(it.str("kind"), EntryKind.EXPENSE),
                    colorArgb = it.long("colorArgb") ?: 0xFF9AA0A6,
                )
            },
            entries = root.arr("entries").mapNotNull {
                val accountId = it.long("accountId") ?: return@mapNotNull null
                EntryRow(
                    kind = enumOf(it.str("kind"), EntryKind.EXPENSE),
                    amountCents = it.long("amountCents") ?: 0L,
                    accountId = accountId,
                    targetAccountId = it.long("targetAccountId"),
                    categoryId = it.long("categoryId"),
                    note = it.str("note").orEmpty(),
                    occurredAt = it.long("occurredAt") ?: 0L,
                )
            },
            stations = root.arr("stations").map {
                StationRow(
                    oldId = it.long("id") ?: 0L,
                    number = it.long("number")?.toInt() ?: 0,
                    name = it.str("name").orEmpty().ifBlank { "快递房" },
                    keywords = it.str("keywords").orEmpty(),
                )
            },
            pickups = root.arr("pickups").mapNotNull {
                val stationId = it.long("stationId") ?: return@mapNotNull null
                PickupRow(
                    stationId = stationId,
                    code = it.str("code").orEmpty(),
                    shelf = it.str("shelf").orEmpty(),
                    phoneTail = it.str("phoneTail").orEmpty(),
                    note = it.str("note").orEmpty(),
                    status = enumOf(it.str("status"), PickupStatus.PENDING),
                    source = enumOf(it.str("source"), PickupSource.IMPORT),
                    receivedAt = it.long("receivedAt") ?: 0L,
                    pickedAt = it.long("pickedAt"),
                )
            }.filter { it.code.isNotBlank() },
            shifts = root.arr("workShifts").map {
                ShiftRow(
                    startedAt = it.long("startedAt") ?: 0L,
                    endedAt = it.long("endedAt"),
                    breakMinutes = it.long("breakMinutes")?.toInt() ?: 0,
                    hourlyRateCents = it.long("hourlyRateCents") ?: 0L,
                    note = it.str("note").orEmpty(),
                )
            }.filter { it.startedAt > 0L },
        )
    }

    /** 清空并重建。整个过程在一个事务里，中途失败不会留下半套数据。 */
    suspend fun apply(snapshot: BackupSnapshot, database: PocketBoxDatabase): RestoreReport =
        withContext(Dispatchers.Default) {
            val ledger = database.ledgerQueries
            val pickup = database.pickupQueries
            val work = database.workQueries

            var accounts = 0
            var categories = 0
            var entries = 0
            var stations = 0
            var pickups = 0
            var shifts = 0

            database.transaction {
                if (snapshot.hasLedger) {
                    ledger.deleteAllEntries()
                    ledger.deleteAllAccounts()
                    ledger.deleteAllCategories()
                }
                if (snapshot.hasPickup) {
                    pickup.deleteAllPickups()
                    pickup.deleteAllStations()
                }
                if (snapshot.hasWork) {
                    work.deleteAllShifts()
                }

                if (ledger.countLedgers().executeAsOne() == 0L) {
                    ledger.insertLedger(
                        name = "PocketBox",
                        currencySymbol = snapshot.settings?.currencySymbol ?: "¥",
                    )
                }

                val accountMap = mutableMapOf<Long, Long>()
                snapshot.accounts.forEach { row ->
                    ledger.insertAccount(
                        name = row.name,
                        type = row.type.name,
                        balanceCents = row.balanceCents,
                        iconKey = "wallet",
                        sortOrder = 0L,
                    )
                    accountMap[row.oldId] = ledger.lastInsertedId().executeAsOne()
                    accounts++
                }

                val categoryMap = mutableMapOf<Long, Long>()
                snapshot.categories.forEachIndexed { index, row ->
                    ledger.insertCategory(
                        parentId = null,
                        name = row.name,
                        kind = row.kind.name,
                        iconKey = if (row.kind == EntryKind.INCOME) "wallet" else "tag",
                        colorArgb = row.colorArgb,
                        sortOrder = index.toLong(),
                    )
                    categoryMap[row.oldId] = ledger.lastInsertedId().executeAsOne()
                    categories++
                }

                snapshot.entries.forEach { row ->
                    val accountId = accountMap[row.accountId] ?: return@forEach
                    ledger.insertEntry(
                        kind = row.kind.name,
                        amountCents = row.amountCents,
                        accountId = accountId,
                        targetAccountId = row.targetAccountId?.let { accountMap[it] },
                        categoryId = row.categoryId?.let { categoryMap[it] },
                        note = row.note,
                        occurredAt = row.occurredAt,
                        createdAt = row.occurredAt,
                    )
                    entries++
                }

                val stationMap = mutableMapOf<Long, Long>()
                snapshot.stations.forEachIndexed { index, row ->
                    pickup.insertStation(
                        number = row.number.toLong(),
                        name = row.name,
                        keywords = row.keywords,
                        sortOrder = index.toLong(),
                    )
                    stationMap[row.oldId] = pickup.lastPickupId().executeAsOne()
                    stations++
                }

                snapshot.pickups.forEach { row ->
                    val stationId = stationMap[row.stationId] ?: return@forEach
                    pickup.insertPickup(
                        stationId = stationId,
                        code = row.code,
                        shelf = row.shelf,
                        phoneTail = row.phoneTail,
                        note = row.note,
                        source = row.source.name,
                        status = row.status.name,
                        receivedAt = row.receivedAt,
                        rawSms = "",
                    )
                    if (row.status == PickupStatus.PICKED) {
                        pickup.markPicked(
                            pickedAt = row.pickedAt ?: row.receivedAt,
                            id = pickup.lastPickupId().executeAsOne(),
                        )
                    }
                    pickups++
                }

                snapshot.shifts.forEach { row ->
                    work.insertShift(
                        startedAt = row.startedAt,
                        endedAt = row.endedAt,
                        breakMinutes = row.breakMinutes.toLong(),
                        hourlyRateCents = row.hourlyRateCents,
                        note = row.note,
                    )
                    shifts++
                }
            }

            RestoreReport(
                scope = snapshot.scope,
                exportedAt = snapshot.exportedAt,
                accounts = accounts,
                categories = categories,
                entries = entries,
                stations = stations,
                pickups = pickups,
                shifts = shifts,
                settingsApplied = snapshot.settings != null,
            )
        }

    private fun parseSettings(element: JsonElement): AppSettings? {
        val obj = element as? JsonObject ?: return null
        val parseObj = obj["parse"] as? JsonObject
        val parsed = parseObj?.let {
            ParseOptions(
                codeKeywords = (it["codeKeywords"] as? JsonArray)
                    ?.mapNotNull { item -> (item as? JsonPrimitive)?.contentOrNull }
                    ?.filter { keyword -> keyword.isNotBlank() }
                    ?.takeIf { list -> list.isNotEmpty() }
                    ?: ParseOptions.DEFAULT_KEYWORDS,
                detectLocker = it.bool("detectLocker") ?: true,
                detectShelf = it.bool("detectShelf") ?: true,
                detectPhoneTail = it.bool("detectPhoneTail") ?: true,
                fallbackCode = it.bool("fallbackCode") ?: true,
                autoStation = it.bool("autoStation") ?: true,
                noteLength = it.long("noteLength")?.toInt() ?: ParseOptions.DEFAULT_NOTE_LENGTH,
            )
        } ?: ParseOptions()

        return AppSettings(
            navPosition = enumOf(obj.str("navPosition"), NavPosition.BOTTOM),
            themeMode = enumOf(obj.str("themeMode"), ThemeMode.SYSTEM),
            accentId = obj.str("accentId") ?: "blue",
            glassMode = enumOf(obj.str("glassMode"), GlassMode.AUTO),
            startPage = StartPage.of(obj.str("startPage") ?: StartPage.LEDGER.id).id,
            currencySymbol = (obj.str("currencySymbol") ?: "¥").take(4),
            monthlyBudgetCents = obj.long("monthlyBudgetCents") ?: 0L,
            pickupRetentionDays = obj.long("pickupRetentionDays")?.toInt() ?: 30,
            hourlyRateCents = obj.long("hourlyRateCents") ?: 0L,
            autoCheckUpdate = obj.bool("autoCheckUpdate") ?: true,
            hapticsEnabled = obj.bool("hapticsEnabled") ?: true,
            webdavUrl = obj.str("webdavUrl").orEmpty(),
            webdavUser = obj.str("webdavUser").orEmpty(),
            webdavPath = obj.str("webdavPath") ?: AppSettings.DEFAULT_WEBDAV_PATH,
            parse = parsed,
        )
    }

    private fun JsonObject.arr(key: String): List<JsonObject> =
        (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull ?: (this[key] as? JsonPrimitive)?.intOrNull?.toLong()

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private inline fun <reified T : Enum<T>> enumOf(raw: String?, fallback: T): T =
        raw?.let { value -> runCatching { enumValueOf<T>(value) }.getOrNull() } ?: fallback

    data class AccountRow(val oldId: Long, val name: String, val type: AccountType, val balanceCents: Long)
    data class CategoryRow(val oldId: Long, val name: String, val kind: EntryKind, val colorArgb: Long)
    data class EntryRow(
        val kind: EntryKind,
        val amountCents: Long,
        val accountId: Long,
        val targetAccountId: Long?,
        val categoryId: Long?,
        val note: String,
        val occurredAt: Long,
    )
    data class StationRow(val oldId: Long, val number: Int, val name: String, val keywords: String)
    data class PickupRow(
        val stationId: Long,
        val code: String,
        val shelf: String,
        val phoneTail: String,
        val note: String,
        val status: PickupStatus,
        val source: PickupSource,
        val receivedAt: Long,
        val pickedAt: Long?,
    )
    data class ShiftRow(
        val startedAt: Long,
        val endedAt: Long?,
        val breakMinutes: Int,
        val hourlyRateCents: Long,
        val note: String,
    )
}

data class BackupSnapshot(
    val schema: Int,
    val scope: String,
    val exportedAt: Long,
    val settings: AppSettings?,
    val hasLedger: Boolean,
    val hasPickup: Boolean,
    val hasWork: Boolean,
    val accounts: List<BackupImporter.AccountRow>,
    val categories: List<BackupImporter.CategoryRow>,
    val entries: List<BackupImporter.EntryRow>,
    val stations: List<BackupImporter.StationRow>,
    val pickups: List<BackupImporter.PickupRow>,
    val shifts: List<BackupImporter.ShiftRow>,
)
