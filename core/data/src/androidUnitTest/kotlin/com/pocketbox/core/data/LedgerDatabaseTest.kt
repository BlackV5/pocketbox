package com.pocketbox.core.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.pocketbox.core.data.analytics.LedgerAnalytics
import com.pocketbox.core.data.db.PocketBoxDatabase
import com.pocketbox.core.data.repository.LedgerRepository
import com.pocketbox.core.data.repository.NewPickup
import com.pocketbox.core.data.repository.PickupRepository
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.PickupSource
import com.pocketbox.core.model.PickupStatus
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 数据层集成测试：在内存 SQLite 上跑真实的 schema、SQL 与事务，
 * 校验「账目变动 => 账户余额联动」这条最容易出错的主线。
 */
class LedgerDatabaseTest {

    private lateinit var driver: SqlDriver
    private lateinit var database: PocketBoxDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var pickup: PickupRepository

    private val day = 1_700_000_000_000L

    @BeforeTest
    fun setUp() = runBlocking {
        driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        PocketBoxDatabase.Schema.create(driver)
        database = PocketBoxDatabase(driver)
        ledger = LedgerRepository(database)
        pickup = PickupRepository(database)
        DatabaseSeeder.seedIfNeeded(database)
    }

    @AfterTest
    fun tearDown() {
        driver.close()
    }

    private suspend fun accountId(name: String): Long =
        ledger.accounts().first { it.name == name }.id

    private suspend fun categoryId(name: String): Long? =
        ledger.categories().firstOrNull { it.name == name }?.id

    private suspend fun balanceOf(name: String): Long =
        ledger.accounts().first { it.name == name }.balanceCents

    @Test
    fun seedsOnceOnly() = runBlocking {
        assertNotNull(ledger.currentLedger())
        assertEquals(4, ledger.accounts().size)
        assertEquals(15, ledger.categories().size)
        assertEquals(8, pickup.stations().size)

        DatabaseSeeder.seedIfNeeded(database)
        assertEquals(4, ledger.accounts().size)
        assertEquals(15, ledger.categories().size)
        assertEquals(8, pickup.stations().size)
    }

    @Test
    fun expenseDecreasesBalance() = runBlocking {
        val cash = accountId("现金")
        val before = balanceOf("现金")

        ledger.addEntry(
            kind = EntryKind.EXPENSE,
            amountCents = 3_550L,
            accountId = cash,
            targetAccountId = null,
            categoryId = categoryId("餐饮"),
            note = "午饭",
            occurredAt = day,
        )

        assertEquals(before - 3_550L, balanceOf("现金"))
        assertEquals(1L, ledger.entryCount())
    }

    @Test
    fun incomeIncreasesBalance() = runBlocking {
        val bank = accountId("银行卡")
        ledger.addEntry(
            kind = EntryKind.INCOME,
            amountCents = 800_000L,
            accountId = bank,
            targetAccountId = null,
            categoryId = categoryId("工资"),
            note = "月薪",
            occurredAt = day,
        )
        assertEquals(800_000L, balanceOf("银行卡"))
    }

    @Test
    fun transferMovesMoneyBetweenAccounts() = runBlocking {
        val alipay = accountId("支付宝")
        val bank = accountId("银行卡")

        ledger.addEntry(
            kind = EntryKind.TRANSFER,
            amountCents = 100_000L,
            accountId = bank,
            targetAccountId = alipay,
            categoryId = null,
            note = "转到支付宝",
            occurredAt = day,
        )

        assertEquals(-100_000L, balanceOf("银行卡"))
        assertEquals(100_000L, balanceOf("支付宝"))
    }

    @Test
    fun deleteEntryRollsBackBalance() = runBlocking {
        val cash = accountId("现金")
        val id = ledger.addEntry(
            kind = EntryKind.EXPENSE,
            amountCents = 1_200L,
            accountId = cash,
            targetAccountId = null,
            categoryId = categoryId("交通"),
            note = "打车",
            occurredAt = day,
        )
        assertEquals(-1_200L, balanceOf("现金"))

        ledger.deleteEntry(id)
        assertEquals(0L, balanceOf("现金"))
        assertEquals(0L, ledger.entryCount())
    }

    @Test
    fun updateEntryReversesOldAmount() = runBlocking {
        val cash = accountId("现金")
        val id = ledger.addEntry(
            kind = EntryKind.EXPENSE,
            amountCents = 5_000L,
            accountId = cash,
            targetAccountId = null,
            categoryId = categoryId("购物"),
            note = "旧",
            occurredAt = day,
        )

        ledger.updateEntry(
            id = id,
            kind = EntryKind.EXPENSE,
            amountCents = 2_000L,
            accountId = cash,
            targetAccountId = null,
            categoryId = categoryId("购物"),
            note = "新",
            occurredAt = day,
        )

        // 先冲销 5000 再记 2000，净额 -2000
        assertEquals(-2_000L, balanceOf("现金"))
        assertEquals("新", ledger.entryById(id)?.note)
        assertEquals(1L, ledger.entryCount())
    }

    @Test
    fun clearEntriesResetsBalances() = runBlocking {
        val cash = accountId("现金")
        ledger.addEntry(EntryKind.EXPENSE, 5_000L, cash, null, null, "a", day)
        ledger.clearEntries()
        assertEquals(0L, ledger.entryCount())
        assertEquals(0L, balanceOf("现金"))
    }

    @Test
    fun analyticsExcludeTransferFromIncomeAndExpense() = runBlocking {
        val cash = accountId("现金")
        val bank = accountId("银行卡")

        ledger.addEntry(EntryKind.EXPENSE, 3_000L, cash, null, categoryId("餐饮"), "", day)
        ledger.addEntry(EntryKind.INCOME, 10_000L, cash, null, categoryId("工资"), "", day)
        ledger.addEntry(EntryKind.TRANSFER, 1_000_000L, bank, cash, null, "", day)

        val entries = ledger.entries(from = day - 1)
        val summary = LedgerAnalytics.summarize(entries, budgetCents = 100_000L)
        assertEquals(3_000L, summary.expenseCents)
        assertEquals(10_000L, summary.incomeCents)
        // entryCount 只统计计入收支的笔数，转账不计
        assertEquals(2, summary.entryCount)
        assertEquals(7_000L, summary.balanceCents)
        assertEquals(0.03f, summary.budgetProgress, 1e-6f)
    }

    @Test
    fun pickupDeduplicatesByCode() = runBlocking {
        val station = pickup.stations().first()
        val added = pickup.addPickups(
            listOf(
                NewPickup(station.id, "8-3-1024", "A-12", "1234", "", PickupSource.SMS, day, ""),
                NewPickup(station.id, "8-3-1024", "A-12", "1234", "", PickupSource.SMS, day, ""),
                NewPickup(station.id, "8-3-1025", "A-2", "", "", PickupSource.MANUAL, day, ""),
            ),
        )
        assertEquals(2, added)
        assertEquals(2L, pickup.pendingCount())

        // 同号再次录入不会新增
        assertEquals(
            0,
            pickup.addPickups(
                listOf(NewPickup(station.id, "8-3-1025", "A-2", "", "", PickupSource.SMS, day, "")),
            ),
        )
        assertEquals(2L, pickup.pendingCount())
    }

    @Test
    fun pickupLifecycleMarkPickedAndRestore() = runBlocking {
        val station = pickup.stations().first()
        pickup.addPickups(
            listOf(NewPickup(station.id, "1-1-001", "A-1", "", "", PickupSource.MANUAL, day, "")),
        )
        val item = pickup.pickups(PickupStatus.PENDING).first()

        pickup.markPicked(listOf(item.id))
        assertEquals(0L, pickup.pendingCount())
        assertEquals(1L, pickup.pickedCount())

        pickup.markPending(listOf(item.id))
        assertEquals(1L, pickup.pendingCount())
        assertEquals(0L, pickup.pickedCount())

        pickup.delete(listOf(item.id))
        assertEquals(0L, pickup.pendingCount())
        assertNull(pickup.pickups(PickupStatus.PENDING).firstOrNull())
    }

    @Test
    fun pendingGroupsSortShelvesNaturally() = runBlocking {
        val station = pickup.stations().first()
        listOf("A-10", "A-2", "A-1").forEach { shelf ->
            pickup.addPickups(
                listOf(NewPickup(station.id, "code-$shelf", shelf, "", "", PickupSource.MANUAL, day, "")),
            )
        }
        val group = pickup.pendingGroups().first { it.station.id == station.id }
        assertEquals(listOf("A-1", "A-2", "A-10"), group.items.map { it.shelf })
        assertTrue(group.pendingCount == 3)
    }

    @Test
    fun purgeByRetentionRemovesOnlyOldPicked() = runBlocking {
        val station = pickup.stations().first()
        pickup.addPickups(
            listOf(
                NewPickup(station.id, "9-9-001", "", "", "", PickupSource.MANUAL, day, ""),
                NewPickup(station.id, "9-9-002", "", "", "", PickupSource.MANUAL, day, ""),
            ),
        )
        val items = pickup.pickups(PickupStatus.PENDING)
        pickup.markPicked(items.map { it.id })

        // 保留 30 天：刚标记的已取记录不应被清理
        pickup.purgeByRetention(30)
        assertEquals(2L, pickup.pickedCount())
    }
}
