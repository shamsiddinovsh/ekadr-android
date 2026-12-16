package uz.ekadr.employee.core.util

import uz.ekadr.employee.data.model.PublicHoliday
import java.time.Instant

/** Working-day arithmetic shared by leave calculations, schedule and mock data. */
object WorkCalendar {
    /** Default working week: Monday–Friday (Foundation weekday numbers, 1 = Sunday). */
    val defaultWorkWeekdays: Set<Int> = setOf(2, 3, 4, 5, 6)

    fun isWorkday(date: Instant, workWeekdays: Set<Int> = defaultWorkWeekdays): Boolean =
        date.weekdayNumber in workWeekdays && PublicHoliday.holiday(date) == null

    /** Working days in the closed range [start, end]. */
    fun workdays(start: Instant, end: Instant, workWeekdays: Set<Int> = defaultWorkWeekdays): Int {
        var d = start.startOfDay
        val e = end.startOfDay
        if (d > e) return 0
        var n = 0
        while (d <= e) {
            if (isWorkday(d, workWeekdays)) n++
            d = d.addingDays(1)
        }
        return n
    }

    /** Calendar days in the closed range [start, end]. */
    fun calendarDays(start: Instant, end: Instant): Int {
        val n = java.time.temporal.ChronoUnit.DAYS.between(start.localDate, end.localDate).toInt()
        return maxOf(0, n + 1)
    }

    /** The date that is `count` working days after `start` (inclusive of start). */
    fun addWorkdays(count: Int, start: Instant): Instant {
        var d = start.startOfDay
        while (!isWorkday(d)) d = d.addingDays(1)
        var left = count - 1
        while (left > 0) {
            d = d.addingDays(1)
            if (isWorkday(d)) left--
        }
        return d
    }

    fun nextWorkday(after: Instant): Instant {
        var d = after.startOfDay.addingDays(1)
        while (!isWorkday(d)) d = d.addingDays(1)
        return d
    }

    /** All days of the month grid (Monday-first), padded with null for leading blanks. */
    fun monthGrid(month: Instant): List<Instant?> {
        val start = month.startOfMonth
        val days = start.localDate.lengthOfMonth()
        val leading = (start.zoned.dayOfWeek.value - 1) // Monday = 1
        val cells = MutableList<Instant?>(leading) { null }
        for (day in 1..days) cells.add(start.addingDays(day - 1))
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }

    fun weekDays(containing: Instant): List<Instant> {
        val start = containing.startOfWeek
        return (0 until 7).map { start.addingDays(it) }
    }
}
