package com.pocketbox.core.data.analytics

import com.pocketbox.core.model.Dates
import com.pocketbox.core.model.WorkDay
import com.pocketbox.core.model.WorkShift
import com.pocketbox.core.model.WorkSummary

/**
 * 工时的纯函数汇总，和界面无关，方便单测。
 * 计算都带 [now]，因为历史数据里可能有「未结束」的记录需要按当前时刻算时长。
 */
object WorkAnalytics {

    /** 按开工日期分组，日期倒序。同一天多段班次合并成一张卡。 */
    fun groupByDay(shifts: List<WorkShift>, now: Long): List<WorkDay> =
        shifts.groupBy { Dates.toLocalDate(it.startedAt) }
            .map { (date, dayShifts) ->
                WorkDay(
                    date = date,
                    shifts = dayShifts.sortedBy { it.startedAt },
                    minutes = dayShifts.sumOf { it.paidMinutes(now) },
                    payCents = dayShifts.sumOf { it.payCents(now) },
                )
            }
            .sortedByDescending { it.date }

    /** 月度汇总。天数按「有班次的自然日」算，一天多段不重复计。 */
    fun summarize(shifts: List<WorkShift>, now: Long): WorkSummary {
        if (shifts.isEmpty()) return WorkSummary()
        return WorkSummary(
            days = shifts.map { Dates.toLocalDate(it.startedAt) }.distinct().size,
            minutes = shifts.sumOf { it.paidMinutes(now) },
            payCents = shifts.sumOf { it.payCents(now) },
            shiftCount = shifts.size,
        )
    }
}
