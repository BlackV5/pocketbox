package com.pocketbox.core.model

import kotlinx.datetime.LocalDate

/**
 * 一条工时记录。
 *
 * 记工时真正需要的信息只有三样：哪天、干多久、当时时薪多少。
 * [startedAt] 只是为了在列表里显示「几点到几点」，以及让跨夜班次有个锚点；
 * [endedAt] 为空时表示还没结束（历史数据里可能留着这种记录），按 [nowMillis] 计算时长。
 *
 * [hourlyRateCents] 是「当时」的时薪快照：以后改默认时薪，已经记下的班次不会跟着变，
 * 否则改一次设置就把历史收入全改了。
 */
data class WorkShift(
    val id: Long = 0L,
    val startedAt: Long,
    val endedAt: Long? = null,
    val breakMinutes: Int = 0,
    val hourlyRateCents: Long = 0L,
    val note: String = "",
) {
    val isRunning: Boolean get() = endedAt == null

    /** 含休息的总时长。 */
    fun durationMinutes(nowMillis: Long): Int {
        val end = endedAt ?: nowMillis
        return ((end - startedAt).coerceAtLeast(0L) / 60_000L).toInt()
    }

    /** 扣掉休息后的计薪分钟数。 */
    fun paidMinutes(nowMillis: Long): Int =
        (durationMinutes(nowMillis) - breakMinutes.coerceAtLeast(0)).coerceAtLeast(0)

    fun payCents(nowMillis: Long): Long = payOf(paidMinutes(nowMillis), hourlyRateCents)

    companion object {
        /** 分/分钟换算，四舍五入到分：25 元/时干 8 分钟 = 333 分。 */
        fun payOf(minutes: Int, hourlyRateCents: Long): Long =
            if (minutes <= 0 || hourlyRateCents <= 0) 0L
            else (hourlyRateCents * minutes + 30) / 60

        /**
         * 按「日期 + 开工时刻 + 时长」拼一条记录。
         * 界面上选时长比填下班时间快，跨夜也不用特殊处理 —— 时长是给定的。
         */
        fun of(
            date: LocalDate,
            startHour: Int,
            startMinute: Int,
            durationMinutes: Int,
            hourlyRateCents: Long,
            breakMinutes: Int = 0,
            note: String = "",
            id: Long = 0L,
        ): WorkShift {
            val start = Dates.atTime(date, startHour, startMinute)
            return WorkShift(
                id = id,
                startedAt = start,
                endedAt = start + durationMinutes.coerceAtLeast(0) * 60_000L,
                breakMinutes = breakMinutes.coerceAtLeast(0),
                hourlyRateCents = hourlyRateCents.coerceAtLeast(0L),
                note = note,
            )
        }
    }
}

/** 一天里的若干段班次，列表按天分组用。 */
data class WorkDay(
    val date: LocalDate,
    val shifts: List<WorkShift>,
    val minutes: Int,
    val payCents: Long,
)

data class WorkSummary(
    val days: Int = 0,
    val minutes: Int = 0,
    val payCents: Long = 0L,
    val shiftCount: Int = 0,
) {
    val averageMinutes: Int get() = if (days == 0) 0 else minutes / days
}

object WorkTime {

    /** 480 -> "8 小时"；485 -> "8 小时 5 分"；45 -> "45 分钟"。 */
    fun formatMinutes(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        if (safe == 0) return "0 分钟"
        val hours = safe / 60
        val rest = safe % 60
        return when {
            hours == 0 -> "$rest 分钟"
            rest == 0 -> "$hours 小时"
            else -> "$hours 小时 $rest 分"
        }
    }

    /** 列表里的紧凑写法：8:05。 */
    fun clock(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
    }

    /** "09:00 - 17:00"；跨天时补上「次日」。 */
    fun rangeLabel(startMillis: Long, endMillis: Long?): String {
        if (endMillis == null) return "${Dates.timeLabel(startMillis)} 起"
        val crossDay = !Dates.isSameDay(startMillis, endMillis)
        val endText = if (crossDay) {
            "次日 ${Dates.timeLabel(endMillis - 86_400_000L)}"
        } else {
            Dates.timeLabel(endMillis)
        }
        return "${Dates.timeLabel(startMillis)} - $endText"
    }

    /** 时长的短标签，用在 chips 上：60 -> "1h"，90 -> "1.5h"，480 -> "8h"。 */
    fun shortDuration(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val hours = safe / 60
        val rest = safe % 60
        return when {
            hours == 0 -> "${rest}m"
            rest == 0 -> "${hours}h"
            else -> "${hours}h${rest}m"
        }
    }
}
