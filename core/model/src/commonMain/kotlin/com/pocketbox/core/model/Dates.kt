package com.pocketbox.core.model

import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** 日期/时间的统一入口，避免各处散落 TimeZone.currentSystemDefault()。 */
object Dates {

    fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    fun today(): LocalDate = toLocalDate(nowMillis())

    fun toLocalDate(millis: Long): LocalDate = toLocalDateTime(millis).date

    fun toLocalDateTime(millis: Long): LocalDateTime =
        Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())

    fun startOfDay(date: LocalDate): Long =
        date.atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    fun startOfDay(millis: Long): Long = startOfDay(toLocalDate(millis))

    fun startOfMonth(date: LocalDate): LocalDate = LocalDate(date.year, date.monthNumber, 1)

    fun startOfNextMonth(date: LocalDate): LocalDate = startOfMonth(date).plus(DatePeriod(months = 1))

    /** [from, to) 的毫秒区间，用于 SQL 查询。 */
    fun monthRange(date: LocalDate): Pair<Long, Long> {
        val from = startOfDay(startOfMonth(date))
        val to = startOfDay(startOfNextMonth(date))
        return from to to
    }

    fun shiftMonths(date: LocalDate, delta: Int): LocalDate =
        startOfMonth(date).plus(DatePeriod(months = delta))

    fun shiftDays(date: LocalDate, delta: Int): LocalDate = date.plus(DatePeriod(days = delta))

    fun daysInMonth(date: LocalDate): Int {
        val first = startOfMonth(date)
        return first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).dayOfMonth
    }

    fun monthLabel(date: LocalDate): String = "${date.year}年${date.monthNumber}月"

    fun monthShortLabel(date: LocalDate): String = "${date.monthNumber}月"

    /** 12月2日 周三 */
    fun dayLabel(date: LocalDate): String =
        "${date.monthNumber}月${date.dayOfMonth}日 ${weekdayLabel(date)}"

    fun weekdayLabel(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        else -> "周日"
    }

    /** 今天 / 昨天 / 前天，其它回退到 dayLabel。 */
    fun relativeDayLabel(date: LocalDate, today: LocalDate = today()): String {
        val diff = date.toEpochDays() - today.toEpochDays()
        return when (diff) {
            0 -> "今天"
            -1 -> "昨天"
            -2 -> "前天"
            else -> dayLabel(date)
        }
    }

    fun timeLabel(millis: Long): String {
        val dt = toLocalDateTime(millis)
        return "${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
    }

    /** 指定日期的某个时刻，工时补录用。 */
    fun atTime(date: LocalDate, hour: Int, minute: Int): Long =
        LocalDateTime(date, LocalTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
            .toInstant(TimeZone.currentSystemDefault())
            .toEpochMilliseconds()

    fun isSameDay(a: Long, b: Long): Boolean = toLocalDate(a) == toLocalDate(b)
}
