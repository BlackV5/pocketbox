package com.pocketbox.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

/** 工时收入按分钟结算，这里锁住取整规则与休息扣除。 */
class WorkShiftTest {

    @Test
    fun payRoundsToNearestCent() {
        // 25 元/时干 8 分钟 = 333.33 分 → 333
        assertEquals(333L, WorkShift.payOf(8, 2500L))
        // 30 元/时干 1 分钟 = 50 分
        assertEquals(50L, WorkShift.payOf(1, 3000L))
        // 19.9 元/时干 3 分钟 = 99.5 分 → 四舍五入到 100
        assertEquals(100L, WorkShift.payOf(3, 1990L))
        assertEquals(0L, WorkShift.payOf(0, 2500L))
        assertEquals(0L, WorkShift.payOf(60, 0L))
    }

    @Test
    fun breakIsDeductedFromPaidMinutes() {
        val start = 1_700_000_000_000L
        val shift = WorkShift(
            startedAt = start,
            endedAt = start + 8 * 3_600_000L,
            breakMinutes = 60,
            hourlyRateCents = 2500L,
        )
        assertEquals(480, shift.durationMinutes(0L))
        assertEquals(420, shift.paidMinutes(0L))
        assertEquals(17_500L, shift.payCents(0L))
        assertFalse(shift.isRunning)
    }

    @Test
    fun runningShiftGrowsWithNow() {
        val start = 1_700_000_000_000L
        val shift = WorkShift(startedAt = start, hourlyRateCents = 1200L)
        assertTrue(shift.isRunning)
        assertEquals(60, shift.paidMinutes(start + 3_600_000L))
        assertEquals(1200L, shift.payCents(start + 3_600_000L))
        // 时钟回拨或刚点下按钮时不应该出现负数
        assertEquals(0, shift.paidMinutes(start - 5_000L))
    }

    @Test
    fun overlongBreakNeverProducesNegativePay() {
        val start = 1_700_000_000_000L
        val shift = WorkShift(startedAt = start, endedAt = start + 30 * 60_000L, breakMinutes = 90, hourlyRateCents = 3000L)
        assertEquals(0, shift.paidMinutes(0L))
        assertEquals(0L, shift.payCents(0L))
    }

    @Test
    fun formatsHoursAndMinutes() {
        assertEquals("0 分钟", WorkTime.formatMinutes(0))
        assertEquals("45 分钟", WorkTime.formatMinutes(45))
        assertEquals("8 小时", WorkTime.formatMinutes(480))
        assertEquals("8 小时 5 分", WorkTime.formatMinutes(485))
        assertEquals("8:05", WorkTime.clock(485))
        assertEquals("1h", WorkTime.shortDuration(60))
        assertEquals("8h", WorkTime.shortDuration(480))
        assertEquals("1h30m", WorkTime.shortDuration(90))
        assertEquals("45m", WorkTime.shortDuration(45))
    }

    @Test
    fun buildsShiftFromDuration() {
        val date = LocalDate(2026, 12, 4)
        val shift = WorkShift.of(
            date = date,
            startHour = 9,
            startMinute = 0,
            durationMinutes = 480,
            hourlyRateCents = 2500L,
        )
        assertEquals(480, shift.paidMinutes(0L))
        assertEquals(20_000L, shift.payCents(0L))
        assertEquals("09:00 - 17:00", WorkTime.rangeLabel(shift.startedAt, shift.endedAt))
        assertFalse(shift.isRunning)
    }

    @Test
    fun durationCrossingMidnightReadsAsNextDay() {
        val shift = WorkShift.of(
            date = LocalDate(2026, 12, 4),
            startHour = 22,
            startMinute = 0,
            durationMinutes = 240,
            hourlyRateCents = 3000L,
        )
        assertEquals("22:00 - 次日 02:00", WorkTime.rangeLabel(shift.startedAt, shift.endedAt))
    }

    @Test
    fun zeroDurationOrZeroRateYieldsNoPay() {
        val date = LocalDate(2026, 12, 4)
        assertEquals(0L, WorkShift.of(date, 9, 0, 0, 2500L).payCents(0L))
        assertEquals(0L, WorkShift.of(date, 9, 0, 480, 0L).payCents(0L))
    }
}
