package com.pocketbox.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pocketbox.core.data.DatabaseSeeder
import com.pocketbox.core.data.analytics.LedgerAnalytics
import com.pocketbox.core.data.backup.BackupExporter
import com.pocketbox.core.data.backup.BackupImporter
import com.pocketbox.core.data.backup.ExportScope
import com.pocketbox.core.data.backup.RestoreReport
import com.pocketbox.core.data.db.openDatabase
import com.pocketbox.core.data.platform.Platform
import com.pocketbox.core.data.repository.LedgerRepository
import com.pocketbox.core.data.repository.PickupRepository
import com.pocketbox.core.data.repository.SettingsRepository
import com.pocketbox.core.data.repository.WorkRepository
import com.pocketbox.core.data.update.UpdateService
import com.pocketbox.core.data.webdav.WebDavClient
import com.pocketbox.core.data.webdav.WebDavConfig
import com.pocketbox.core.model.Account
import com.pocketbox.core.model.AppSettings
import com.pocketbox.core.model.Category
import com.pocketbox.core.model.CategoryStat
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.DayGroup
import com.pocketbox.core.model.Entry
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.Money
import com.pocketbox.core.model.MonthPoint
import com.pocketbox.core.model.MonthSummary
import com.pocketbox.core.model.PickupItem
import com.pocketbox.core.model.Station
import com.pocketbox.core.model.StationGroup
import com.pocketbox.core.model.WorkShift
import kotlinx.datetime.LocalDate

/**
 * 单实例应用状态容器：数据库、仓储、以及三个页面的 UI 快照。
 * 没有用 ViewModel —— 应用只有一棵界面树，状态跟着 Activity 生命周期走，
 * 这样 KMP 两端（Android / 桌面）行为完全一致。
 */
class PocketBoxAppState(
    val platform: Platform,
    updateOwner: String,
    updateRepo: String,
) {

    private val database = openDatabase(platform)
    val ledgerRepository = LedgerRepository(database)
    val pickupRepository = PickupRepository(database)
    val workRepository = WorkRepository(database)
    private val settingsRepository = SettingsRepository(platform.settingsStore())
    val updateService = UpdateService(platform, updateOwner, updateRepo)
    private val webDav = WebDavClient(platform)

    var settings by mutableStateOf(settingsRepository.current)
        private set

    // ---------- 记账 ----------
    var month by mutableStateOf(Dates.startOfMonth(Dates.today()))
        private set
    var accounts by mutableStateOf<List<Account>>(emptyList())
        private set
    var categories by mutableStateOf<List<Category>>(emptyList())
        private set
    var dayGroups by mutableStateOf<List<DayGroup>>(emptyList())
        private set
    var monthSummary by mutableStateOf(MonthSummary())
        private set
    var categoryStats by mutableStateOf<List<CategoryStat>>(emptyList())
        private set
    var trend by mutableStateOf<List<MonthPoint>>(emptyList())
        private set
    var ledgerLoading by mutableStateOf(true)
        private set

    // ---------- 取件码 ----------
    var stations by mutableStateOf<List<Station>>(emptyList())
        private set
    var stationGroups by mutableStateOf<List<StationGroup>>(emptyList())
        private set
    var historyItems by mutableStateOf<List<PickupItem>>(emptyList())
        private set
    var selectedIds by mutableStateOf<Set<Long>>(emptySet())
        private set
    var selectionMode by mutableStateOf(false)
        private set
    var pickupLoading by mutableStateOf(true)
        private set

    val pendingCount: Int get() = stationGroups.sumOf { it.pendingCount }
    val historyCount: Int get() = historyItems.size

    // ---------- 工时 ----------
    var workMonth by mutableStateOf(Dates.startOfMonth(Dates.today()))
        private set
    /** 当月班次原始数据。分钟数与收入由界面按「当前时刻」现算。 */
    var workShifts by mutableStateOf<List<WorkShift>>(emptyList())
        private set
    var workLoading by mutableStateOf(true)
        private set

    suspend fun bootstrap() {
        DatabaseSeeder.seedIfNeeded(database)
        settings = settingsRepository.current
        refreshLedger()
        refreshPickup()
        refreshWork()
        pickupRepository.purgeByRetention(settings.pickupRetentionDays)
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settings = settingsRepository.update(transform)
    }

    suspend fun setMonth(target: LocalDate) {
        month = Dates.startOfMonth(target)
        refreshLedger()
    }

    suspend fun shiftMonth(delta: Int) {
        month = Dates.shiftMonths(month, delta)
        refreshLedger()
    }

    suspend fun refreshLedger() {
        ledgerLoading = true
        val accountsSnapshot = ledgerRepository.accounts()
        val categoriesSnapshot = ledgerRepository.categories()
        val (from, to) = Dates.monthRange(month)
        val entries = ledgerRepository.entries(from, to)
        val accountMap = accountsSnapshot.associateBy { it.id }
        val categoryMap = categoriesSnapshot.associateBy { it.id }
        val rows = LedgerAnalytics.toRows(entries, categoryMap, accountMap)

        accounts = accountsSnapshot
        categories = categoriesSnapshot
        dayGroups = LedgerAnalytics.groupByDay(rows)
        monthSummary = LedgerAnalytics.summarize(entries, settings.monthlyBudgetCents)
        categoryStats = LedgerAnalytics.categoryStats(rows)

        val months = LedgerAnalytics.lastMonths(Dates.today(), 6)
        val trendEntries = ledgerRepository.entries(
            from = Dates.startOfDay(months.first()),
            to = Dates.startOfDay(Dates.startOfNextMonth(Dates.today())),
        )
        trend = LedgerAnalytics.monthPoints(trendEntries, months)
        ledgerLoading = false
    }

    suspend fun addEntry(
        kind: EntryKind,
        amountCents: Long,
        accountId: Long,
        targetAccountId: Long?,
        categoryId: Long?,
        note: String,
        occurredAt: Long,
    ) {
        ledgerRepository.addEntry(kind, amountCents, accountId, targetAccountId, categoryId, note, occurredAt)
        refreshLedger()
    }

    suspend fun updateEntry(entry: Entry) {
        ledgerRepository.updateEntry(
            id = entry.id,
            kind = entry.kind,
            amountCents = entry.amountCents,
            accountId = entry.accountId,
            targetAccountId = entry.targetAccountId,
            categoryId = entry.categoryId,
            note = entry.note,
            occurredAt = entry.occurredAt,
        )
        refreshLedger()
    }

    suspend fun deleteEntry(entry: Entry) {
        ledgerRepository.deleteEntry(entry.id)
        refreshLedger()
    }

    suspend fun clearLedger() {
        ledgerRepository.clearEntries()
        refreshLedger()
    }

    suspend fun setCurrencySymbol(symbol: String) {
        updateSettings { it.copy(currencySymbol = symbol) }
        ledgerRepository.updateCurrencySymbol(symbol)
        refreshLedger()
    }

    // ---------- 取件码 ----------

    suspend fun refreshPickup() {
        pickupLoading = true
        val stationsSnapshot = pickupRepository.stations()
        stations = stationsSnapshot
        stationGroups = pickupRepository.pendingGroups()
        historyItems = pickupRepository.pickups(com.pocketbox.core.model.PickupStatus.PICKED)
        selectedIds = selectedIds.filter { id -> stationGroups.any { group -> group.items.any { it.id == id } } }.toSet()
        if (selectedIds.isEmpty()) selectionMode = false
        pickupLoading = false
    }

    fun toggleSelection(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        selectionMode = selectedIds.isNotEmpty()
    }

    fun selectAll() {
        selectedIds = stationGroups.flatMap { group -> group.items.map { it.id } }.toSet()
        selectionMode = selectedIds.isNotEmpty()
    }

    fun clearSelection() {
        selectedIds = emptySet()
        selectionMode = false
    }

    suspend fun markSelectedPicked() {
        val ids = selectedIds.toList()
        pickupRepository.markPicked(ids)
        clearSelection()
        refreshPickup()
    }

    suspend fun markPicked(ids: List<Long>) {
        if (ids.isEmpty()) return
        pickupRepository.markPicked(ids)
        clearSelection()
        refreshPickup()
    }

    suspend fun restorePickups(ids: List<Long>) {
        if (ids.isEmpty()) return
        pickupRepository.markPending(ids)
        refreshPickup()
    }

    suspend fun restorePickup(id: Long) {
        pickupRepository.markPending(listOf(id))
        refreshPickup()
    }

    suspend fun deleteSelected() {
        pickupRepository.delete(selectedIds.toList())
        clearSelection()
        refreshPickup()
    }

    suspend fun deletePickup(id: Long) {
        pickupRepository.delete(listOf(id))
        refreshPickup()
    }

    suspend fun purgeHistory() {
        pickupRepository.purgeByRetention(settings.pickupRetentionDays)
        refreshPickup()
    }

    suspend fun clearPickups() {
        pickupRepository.clearAll()
        clearSelection()
        refreshPickup()
    }

    suspend fun saveStation(station: Station) {
        pickupRepository.saveStation(station)
        refreshPickup()
    }

    suspend fun deleteStation(id: Long) {
        pickupRepository.deleteStation(id)
        refreshPickup()
    }

    suspend fun nextStationNumber(): Int = pickupRepository.nextStationNumber()

    suspend fun addPickups(items: List<com.pocketbox.core.data.repository.NewPickup>): Int {
        val inserted = pickupRepository.addPickups(items)
        refreshPickup()
        return inserted
    }

    // ---------- 工时 ----------

    suspend fun refreshWork() {
        workLoading = true
        val (from, to) = Dates.monthRange(workMonth)
        workShifts = workRepository.shifts(from, to)
        workLoading = false
    }

    suspend fun setWorkMonth(target: LocalDate) {
        workMonth = Dates.startOfMonth(target)
        refreshWork()
    }

    suspend fun shiftWorkMonth(delta: Int) {
        workMonth = Dates.shiftMonths(workMonth, delta)
        refreshWork()
    }

    /** 记一笔 / 改一笔。id 为 0 时视为新增；新记录的时薪就是当时的默认时薪。 */
    suspend fun saveShift(shift: WorkShift) {
        if (shift.id == 0L) {
            workRepository.add(
                startedAt = shift.startedAt,
                endedAt = shift.endedAt,
                breakMinutes = shift.breakMinutes,
                hourlyRateCents = shift.hourlyRateCents,
                note = shift.note,
            )
        } else {
            workRepository.update(shift)
        }
        refreshWork()
    }

    suspend fun deleteShift(id: Long) {
        workRepository.delete(id)
        refreshWork()
    }

    suspend fun setHourlyRate(cents: Long) {
        updateSettings { it.copy(hourlyRateCents = cents.coerceAtLeast(0)) }
    }

    // ---------- 备份 / 恢复 ----------

    suspend fun exportJson(scope: ExportScope): String = BackupExporter.export(
        ledger = ledgerRepository,
        pickup = pickupRepository,
        work = workRepository,
        settings = settings,
        exportedAt = Dates.nowMillis(),
        scope = scope,
    )

    /**
     * 从 JSON 恢复。默认连设置一起套用，但保留本机已填的 WebDAV 密码：
     * 密码本来就不写进备份文件，覆盖会让用户莫名其妙地掉登录。
     */
    suspend fun restoreBackup(json: String, applySettings: Boolean = true): RestoreOutcome {
        val snapshot = BackupImporter.parse(json)
        // 覆盖前先把本机现状存一份，恢复错了还有退路
        val safetyPath = runCatching {
            val safety = exportJson(ExportScope.ALL)
            platform.writeExportFile("pocketbox-before-restore-${Dates.today()}.json", safety)
        }.getOrNull()

        val report = BackupImporter.apply(snapshot, database)

        if (applySettings) {
            snapshot.settings?.let { imported ->
                settings = settingsRepository.update { current ->
                    imported.copy(
                        webdavPassword = current.webdavPassword,
                        lastUpdateCheckAt = current.lastUpdateCheckAt,
                    )
                }
            }
        }
        workMonth = Dates.startOfMonth(Dates.today())
        refreshLedger()
        refreshPickup()
        refreshWork()
        return RestoreOutcome(report, safetyPath)
    }

    fun webDavConfig(): WebDavConfig = WebDavConfig(
        baseUrl = settings.webdavUrl,
        user = settings.webdavUser,
        password = settings.webdavPassword,
        remotePath = settings.webdavPath,
    )

    suspend fun testWebDav(): Result<Unit> = webDav.test(webDavConfig())

    suspend fun uploadWebDav(): Result<Unit> = webDav.upload(
        config = webDavConfig(),
        json = exportJson(ExportScope.ALL),
    )

    suspend fun downloadWebDav(): Result<String> = webDav.download(webDavConfig())

    fun money(cents: Long): String = Money.format(cents, settings.currencySymbol)
}

/** 恢复结果 + 覆盖前自动留的备份路径（写失败为 null）。 */
data class RestoreOutcome(
    val report: RestoreReport,
    val safetyPath: String?,
)
