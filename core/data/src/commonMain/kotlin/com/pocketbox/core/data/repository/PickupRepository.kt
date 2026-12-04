package com.pocketbox.core.data.repository

import com.pocketbox.core.data.db.PocketBoxDatabase
import com.pocketbox.core.data.db.Pickup as DbPickup
import com.pocketbox.core.data.db.Station as DbStation
import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.PickupItem
import com.pocketbox.core.model.PickupSource
import com.pocketbox.core.model.PickupStatus
import com.pocketbox.core.model.Station
import com.pocketbox.core.model.StationGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PickupRepository(private val database: PocketBoxDatabase) {

    private val queries = database.pickupQueries

    suspend fun stations(): List<Station> = io {
        queries.selectStations().executeAsList().map { it.toModel() }
    }

    suspend fun saveStation(station: Station): Long = io {
        if (station.id == 0L) {
            queries.insertStation(
                number = station.number.toLong(),
                name = station.name,
                keywords = station.keywords.joinToString("|"),
                sortOrder = station.sortOrder.toLong(),
            )
            queries.lastPickupId().executeAsOne()
        } else {
            queries.updateStation(
                number = station.number.toLong(),
                name = station.name,
                keywords = station.keywords.joinToString("|"),
                sortOrder = station.sortOrder.toLong(),
                id = station.id,
            )
            station.id
        }
    }

    suspend fun deleteStation(id: Long) = io { queries.deleteStation(id) }

    suspend fun nextStationNumber(): Int = io { queries.maxStationNumber().executeAsOne().toInt() + 1 }

    suspend fun pickups(status: PickupStatus? = null): List<PickupItem> = io {
        val rows = if (status == null) {
            queries.selectAllPickups().executeAsList()
        } else {
            queries.selectPickupsByStatus(status.name).executeAsList()
        }
        rows.map { it.toModel() }
    }

    suspend fun pendingGroups(): List<StationGroup> = io {
        val stationRows = queries.selectStations().executeAsList().map { it.toModel() }
        val pending = queries.selectPickupsByStatus(PickupStatus.PENDING.name).executeAsList().map { it.toModel() }
        stationRows.mapNotNull { station ->
            val items = pending.filter { it.stationId == station.id }
            if (items.isEmpty()) null else StationGroup(station, items.sortedWith(pickupComparator))
        }
    }

    /** 录入：同一快递房内取件码重复时直接跳过，避免短信重复扫描造成脏数据。 */
    suspend fun addPickups(items: List<NewPickup>): Int = io {
        var inserted = 0
        items.forEach { item ->
            val code = item.code.trim()
            if (code.isEmpty()) return@forEach
            val existing = queries.selectPickupByCode(code).executeAsOneOrNull()
            if (existing != null) {
                if (existing.station_id != item.stationId) {
                    queries.updatePickupStation(item.stationId, existing.shelf, existing.phone_tail, existing.note, existing.id)
                }
                return@forEach
            }
            queries.insertPickup(
                stationId = item.stationId,
                code = code,
                shelf = item.shelf.trim(),
                phoneTail = item.phoneTail.trim(),
                note = item.note.trim(),
                source = item.source.name,
                status = PickupStatus.PENDING.name,
                receivedAt = item.receivedAt,
                rawSms = item.rawSms,
            )
            inserted += 1
        }
        inserted
    }

    suspend fun addPickup(item: NewPickup): Int = addPickups(listOf(item))

    suspend fun markPicked(ids: List<Long>) = io {
        val now = Dates.nowMillis()
        ids.forEach { queries.markPicked(now, it) }
    }

    suspend fun markPending(ids: List<Long>) = io {
        ids.forEach { queries.markPending(it) }
    }

    suspend fun delete(ids: List<Long>) = io {
        if (ids.isNotEmpty()) queries.deletePickups(ids)
    }

    suspend fun purgePickedBefore(timestamp: Long) = io {
        queries.deletePickedBefore(timestamp)
    }

    suspend fun pendingCount(): Long = io {
        queries.countPickupsByStatus(PickupStatus.PENDING.name).executeAsOne()
    }

    suspend fun pickedCount(): Long = io {
        queries.countPickupsByStatus(PickupStatus.PICKED.name).executeAsOne()
    }

    suspend fun clearAll() = io { queries.deleteAllPickups() }

    suspend fun purgeByRetention(days: Int) = io {
        if (days <= 0) return@io
        val cutoff = Dates.nowMillis() - days.toLong() * 24L * 60L * 60L * 1000L
        queries.deletePickedBefore(cutoff)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.Default) { block() }
}

data class NewPickup(
    val stationId: Long,
    val code: String,
    val shelf: String = "",
    val phoneTail: String = "",
    val note: String = "",
    val source: PickupSource = PickupSource.MANUAL,
    val receivedAt: Long = Dates.nowMillis(),
    val rawSms: String = "",
)

/**
 * 货架号自然升序：A-2 排在 A-10 之前。
 * 取件码应用最怕的就是「按字符串排」，那样 10 会插在 2 前面。
 */
private val pickupComparator = Comparator<PickupItem> { a, b ->
    val byShelf = naturalCompare(a.shelf, b.shelf)
    if (byShelf != 0) byShelf else naturalCompare(a.code, b.code)
}

internal fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            val startA = i
            val startB = j
            while (i < a.length && a[i].isDigit()) i++
            while (j < b.length && b[j].isDigit()) j++
            val numA = a.substring(startA, i).trimStart('0')
            val numB = b.substring(startB, j).trimStart('0')
            if (numA.length != numB.length) return numA.length - numB.length
            val cmp = numA.compareTo(numB)
            if (cmp != 0) return cmp
        } else {
            if (ca != cb) return ca.uppercaseChar().compareTo(cb.uppercaseChar())
            i++
            j++
        }
    }
    return (a.length - i) - (b.length - j)
}

private fun DbStation.toModel(): Station = Station(
    id = id,
    number = number.toInt(),
    name = name,
    keywords = if (keywords.isBlank()) emptyList() else keywords.split("|").filter { it.isNotBlank() },
    sortOrder = sort_order.toInt(),
)

private fun DbPickup.toModel(): PickupItem = PickupItem(
    id = id,
    stationId = station_id,
    code = code,
    shelf = shelf,
    phoneTail = phone_tail,
    note = note,
    source = runCatching { PickupSource.valueOf(source) }.getOrDefault(PickupSource.MANUAL),
    status = runCatching { PickupStatus.valueOf(status) }.getOrDefault(PickupStatus.PENDING),
    receivedAt = received_at,
    pickedAt = picked_at,
    rawSms = raw_sms,
)
