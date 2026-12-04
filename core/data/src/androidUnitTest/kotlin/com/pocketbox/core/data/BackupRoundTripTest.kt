package com.pocketbox.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.pocketbox.core.data.backup.BackupExporter
import com.pocketbox.core.data.backup.BackupImporter
import com.pocketbox.core.data.backup.ExportScope
import com.pocketbox.core.data.db.PocketBoxDatabase
import com.pocketbox.core.data.repository.LedgerRepository
import com.pocketbox.core.data.repository.NewPickup
import com.pocketbox.core.data.repository.PickupRepository
import com.pocketbox.core.data.repository.WorkRepository
import com.pocketbox.core.model.AppSettings
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.ParseOptions
import com.pocketbox.core.model.PickupStatus
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 备份往返与工时表迁移。
 * 备份是「换设备/换机」唯一的退路，必须验证：导出的字段能原样导回，
 * 且恢复不会把账户余额重复累加（插入账目时不再走余额联动的业务方法）。
 */
class BackupRoundTripTest {

    private lateinit var driver: SqlDriver
    private lateinit var database: PocketBoxDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var pickup: PickupRepository
    private lateinit var work: WorkRepository

    @BeforeTest
    fun setUp() = runBlocking {
        driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        PocketBoxDatabase.Schema.create(driver)
        database = PocketBoxDatabase(driver)
        ledger = LedgerRepository(database)
        pickup = PickupRepository(database)
        work = WorkRepository(database)
        DatabaseSeeder.seedIfNeeded(database)
    }

    @AfterTest
    fun tearDown() {
        driver.close()
    }

    @Test
    fun roundTripsAllData() = runBlocking {
        val account = ledger.accounts().first()
        val category = ledger.categories().first()
        ledger.addEntry(
            kind = EntryKind.EXPENSE,
            amountCents = 1_234L,
            accountId = account.id,
            targetAccountId = null,
            categoryId = category.id,
            note = "午饭",
            occurredAt = 1_700_000_000_000L,
        )
        val station = pickup.stations().first()
        pickup.addPickups(
            listOf(
                NewPickup(
                    stationId = station.id,
                    code = "8-3-1024",
                    shelf = "A-12",
                    phoneTail = "1234",
                    note = "两件合并",
                ),
            ),
        )
        work.add(
            startedAt = 1_700_000_000_000L,
            endedAt = 1_700_000_000_000L + 8 * 3_600_000L,
            breakMinutes = 60,
            hourlyRateCents = 2500L,
            note = "夜班",
        )

        val settings = AppSettings(
            currencySymbol = "€",
            startPage = "work",
            hourlyRateCents = 2500L,
            webdavUrl = "https://dav.example.com/dav/",
            webdavPassword = "secret",
            parse = ParseOptions(codeKeywords = listOf("密令"), fallbackCode = false),
        )
        val json = BackupExporter.export(
            ledger = ledger,
            pickup = pickup,
            work = work,
            settings = settings,
            exportedAt = 1_700_000_000_000L,
            scope = ExportScope.ALL,
        )
        assertTrue(json.contains("\"settings\""))
        assertTrue(json.contains("workShifts"))
        // 密码绝不跟着备份跑
        assertTrue(!json.contains("secret"))

        val snapshot = BackupImporter.parse(json)
        assertEquals("work", snapshot.settings?.startPage)
        assertEquals(listOf("密令"), snapshot.settings?.parse?.codeKeywords)
        assertEquals(1, snapshot.entries.size)
        assertEquals(1, snapshot.shifts.size)
        assertEquals(1, snapshot.pickups.size)

        val report = BackupImporter.apply(snapshot, database)
        assertEquals(1, report.entries)
        assertEquals(1, report.shifts)
        assertEquals(1, report.pickups)
        assertTrue(report.settingsApplied)

        // 恢复后核对：账目、余额、取件状态、工时都还在
        val restoredEntries = ledger.entries(from = 0L)
        assertEquals(1, restoredEntries.size)
        assertEquals(1_234L, restoredEntries.first().amountCents)
        assertEquals("午饭", restoredEntries.first().note)

        val restoredAccount = ledger.accounts().first { it.name == account.name }
        assertEquals(
            account.balanceCents - 1_234L,
            restoredAccount.balanceCents,
            "恢复后余额应保持导出时的值，不能因为重新插入账目再扣一次",
        )

        val restoredPickup = pickup.pickups().first()
        assertEquals("8-3-1024", restoredPickup.code)
        assertEquals("A-12", restoredPickup.shelf)
        assertEquals(PickupStatus.PENDING, restoredPickup.status)

        val restoredShift = work.allShifts().first()
        assertEquals(60, restoredShift.breakMinutes)
        assertEquals(2500L, restoredShift.hourlyRateCents)
        assertEquals(420, restoredShift.paidMinutes(0L))
    }

    @Test
    fun workOnlyExportOmitsLedgerSections() = runBlocking {
        val json = BackupExporter.export(
            ledger = ledger,
            pickup = pickup,
            work = work,
            settings = AppSettings(),
            exportedAt = 1L,
            scope = ExportScope.WORK,
        )
        assertTrue(json.contains("workShifts"))
        assertTrue(!json.contains("\"accounts\""))
        assertTrue(!json.contains("\"pickups\""))
        assertTrue(!json.contains("\"settings\""))
    }

    @Test
    fun restoringPickupOnlyKeepsLedgerIntact() = runBlocking {
        val account = ledger.accounts().first()
        ledger.addEntry(
            kind = EntryKind.EXPENSE,
            amountCents = 500L,
            accountId = account.id,
            targetAccountId = null,
            categoryId = null,
            note = "不该被清掉",
            occurredAt = 1_700_000_000_000L,
        )
        val pickupJson = BackupExporter.export(
            ledger = ledger,
            pickup = pickup,
            work = work,
            settings = AppSettings(),
            exportedAt = 1L,
            scope = ExportScope.PICKUP,
        )
        val report = BackupImporter.apply(BackupImporter.parse(pickupJson), database)
        assertEquals(0, report.entries)
        assertEquals(1, ledger.entries(from = 0L).size, "只导取件码的备份不应清空账本")
        assertEquals("不该被清掉", ledger.entries(from = 0L).first().note)
    }

    @Test
    fun rejectsUnsupportedSchema() {
        val failure = runCatching { BackupImporter.parse("""{"schema":99}""") }
        assertTrue(failure.isFailure)
        assertNotNull(failure.exceptionOrNull()?.message)
    }

    @Test
    fun migrationFromVersion1CreatesWorkShiftTable() {
        // 模拟老版本库：先按最新 schema 建，再把新表拆掉，然后跑 1 -> 2 迁移
        driver.execute(null, "DROP TABLE IF EXISTS work_shift", 0)
        driver.execute(null, "DROP INDEX IF EXISTS work_shift_started_index", 0)

        PocketBoxDatabase.Schema.migrate(driver, 1, 2)

        driver.execute(
            null,
            "INSERT INTO work_shift(started_at, ended_at, break_minutes, hourly_rate_cents, note) " +
                "VALUES (1, 2, 0, 100, 'm')",
            0,
        )
        val queries = database.workQueries
        val rows = queries.selectAllShifts().executeAsList()
        assertEquals(1, rows.size)
        assertEquals(100L, rows.first().hourly_rate_cents)
    }
}
