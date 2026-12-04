package com.pocketbox.core.data.repository

import com.pocketbox.core.data.db.PocketBoxDatabase
import com.pocketbox.core.data.db.Work_shift
import com.pocketbox.core.model.WorkShift
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 工时数据访问。一行业务最小单位是「一段班次」，
 * 打卡只是「先插入一条没有下班时间的班次，下班时补上 end」。
 */
class WorkRepository(private val database: PocketBoxDatabase) {

    private val queries = database.workQueries

    suspend fun shifts(from: Long, to: Long): List<WorkShift> = io {
        queries.selectShiftsBetween(from, to).executeAsList().map { it.toModel() }
    }

    suspend fun allShifts(): List<WorkShift> = io {
        queries.selectAllShifts().executeAsList().map { it.toModel() }
    }

    suspend fun running(): WorkShift? = io {
        queries.selectRunningShift().executeAsOneOrNull()?.toModel()
    }

    suspend fun add(
        startedAt: Long,
        endedAt: Long?,
        breakMinutes: Int,
        hourlyRateCents: Long,
        note: String,
    ): Long = io {
        queries.insertShift(
            startedAt = startedAt,
            endedAt = endedAt,
            breakMinutes = breakMinutes.toLong(),
            hourlyRateCents = hourlyRateCents,
            note = note.trim(),
        )
        queries.lastShiftId().executeAsOne()
    }

    suspend fun update(shift: WorkShift) = io {
        queries.updateShift(
            startedAt = shift.startedAt,
            endedAt = shift.endedAt,
            breakMinutes = shift.breakMinutes.toLong(),
            hourlyRateCents = shift.hourlyRateCents,
            note = shift.note.trim(),
            id = shift.id,
        )
    }

    suspend fun stop(id: Long, endedAt: Long) = io {
        queries.stopShift(endedAt = endedAt, id = id)
    }

    suspend fun delete(id: Long) = io { queries.deleteShift(id) }

    suspend fun clearAll() = io { queries.deleteAllShifts() }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.Default) { block() }
}

private fun Work_shift.toModel(): WorkShift = WorkShift(
    id = id,
    startedAt = started_at,
    endedAt = ended_at,
    breakMinutes = break_minutes.toInt(),
    hourlyRateCents = hourly_rate_cents,
    note = note,
)
