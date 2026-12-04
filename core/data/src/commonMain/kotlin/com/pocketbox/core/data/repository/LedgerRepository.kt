package com.pocketbox.core.data.repository

import com.pocketbox.core.data.db.PocketBoxDatabase
import com.pocketbox.core.data.db.Entry as DbEntry
import com.pocketbox.core.data.db.Account as DbAccount
import com.pocketbox.core.data.db.Category as DbCategory
import com.pocketbox.core.model.Account
import com.pocketbox.core.model.AccountType
import com.pocketbox.core.model.Category
import com.pocketbox.core.model.Entry
import com.pocketbox.core.model.EntryKind
import com.pocketbox.core.model.Ledger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 记账数据访问。所有方法都是挂起函数并在 Default 调度器上执行，
 * SQLite 的同步调用不会阻塞 UI 线程。
 */
class LedgerRepository(private val database: PocketBoxDatabase) {

    private val queries = database.ledgerQueries

    suspend fun currentLedger(): Ledger? = io {
        queries.selectLedger().executeAsOneOrNull()?.let {
            Ledger(id = it.id, name = it.name, currencySymbol = it.currency_symbol)
        }
    }

    suspend fun accounts(): List<Account> = io {
        queries.selectAccounts().executeAsList().map { it.toModel() }
    }

    suspend fun categories(): List<Category> = io {
        queries.selectCategories().executeAsList().map { it.toModel() }
    }

    suspend fun entries(from: Long, to: Long? = null): List<Entry> = io {
        val rows = if (to == null) {
            queries.selectEntriesFrom(from).executeAsList()
        } else {
            queries.selectEntriesBetween(from, to).executeAsList()
        }
        rows.map { it.toModel() }
    }

    suspend fun entryById(id: Long): Entry? = io {
        queries.selectEntryById(id).executeAsOneOrNull()?.toModel()
    }

    suspend fun addEntry(
        kind: EntryKind,
        amountCents: Long,
        accountId: Long,
        targetAccountId: Long?,
        categoryId: Long?,
        note: String,
        occurredAt: Long,
    ): Long = io {
        queries.insertEntry(
            kind = kind.name,
            amountCents = amountCents,
            accountId = accountId,
            targetAccountId = targetAccountId,
            categoryId = categoryId,
            note = note.trim(),
            occurredAt = occurredAt,
            createdAt = com.pocketbox.core.model.Dates.nowMillis(),
        )
        applyBalanceDelta(kind, amountCents, accountId, targetAccountId)
        queries.lastInsertedId().executeAsOne()
    }

    suspend fun updateEntry(
        id: Long,
        kind: EntryKind,
        amountCents: Long,
        accountId: Long,
        targetAccountId: Long?,
        categoryId: Long?,
        note: String,
        occurredAt: Long,
    ) = io {
        val previous = queries.selectEntryById(id).executeAsOneOrNull()?.toModel()
        queries.updateEntry(
            kind = kind.name,
            amountCents = amountCents,
            accountId = accountId,
            targetAccountId = targetAccountId,
            categoryId = categoryId,
            note = note.trim(),
            occurredAt = occurredAt,
            id = id,
        )
        // 先冲销旧账，再记新账，保证账户余额始终与账目一致。
        previous?.let { applyBalanceDelta(it.kind, -it.amountCents, it.accountId, it.targetAccountId) }
        applyBalanceDelta(kind, amountCents, accountId, targetAccountId)
    }

    suspend fun deleteEntry(id: Long) = io {
        val previous = queries.selectEntryById(id).executeAsOneOrNull()?.toModel()
        queries.deleteEntry(id)
        previous?.let { applyBalanceDelta(it.kind, -it.amountCents, it.accountId, it.targetAccountId) }
    }

    suspend fun entryCount(): Long = io { queries.countEntries().executeAsOne() }

    suspend fun clearEntries() = io {
        queries.deleteAllEntries()
        queries.selectAccounts().executeAsList().forEach { account ->
            queries.updateAccountBalance(0L, account.id)
        }
    }

    suspend fun updateCurrencySymbol(symbol: String) = io {
        queries.updateLedgerCurrency(symbol)
    }

    suspend fun accountsWithBalance(): List<Account> = accounts()

    private fun applyBalanceDelta(kind: EntryKind, amount: Long, accountId: Long, targetAccountId: Long?) {
        when (kind) {
            EntryKind.EXPENSE -> adjust(accountId, -amount)
            EntryKind.INCOME -> adjust(accountId, amount)
            EntryKind.TRANSFER -> {
                adjust(accountId, -amount)
                targetAccountId?.let { adjust(it, amount) }
            }
        }
    }

    private fun adjust(accountId: Long, delta: Long) {
        val account = queries.selectAccountById(accountId).executeAsOneOrNull() ?: return
        queries.updateAccountBalance(account.balance_cents + delta, accountId)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.Default) { block() }
}

private fun DbAccount.toModel(): Account = Account(
    id = id,
    name = name,
    type = runCatching { AccountType.valueOf(type) }.getOrDefault(AccountType.OTHER),
    balanceCents = balance_cents,
    iconKey = icon_key,
    sortOrder = sort_order.toInt(),
    archived = archived != 0L,
)

private fun DbCategory.toModel(): Category = Category(
    id = id,
    parentId = parent_id,
    name = name,
    kind = runCatching { EntryKind.valueOf(kind) }.getOrDefault(EntryKind.EXPENSE),
    iconKey = icon_key,
    colorArgb = color_argb,
    sortOrder = sort_order.toInt(),
)

private fun DbEntry.toModel(): Entry = Entry(
    id = id,
    kind = runCatching { EntryKind.valueOf(kind) }.getOrDefault(EntryKind.EXPENSE),
    amountCents = amount_cents,
    accountId = account_id,
    targetAccountId = target_account_id,
    categoryId = category_id,
    note = note,
    occurredAt = occurred_at,
    createdAt = created_at,
)
