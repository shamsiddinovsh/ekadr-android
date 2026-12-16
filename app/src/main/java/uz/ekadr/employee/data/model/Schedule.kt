package uz.ekadr.employee.data.model

import kotlinx.serialization.Serializable
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.dayOfMonth
import uz.ekadr.employee.core.util.month
import java.time.Instant

@Serializable
data class ShiftTemplate(
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val breakStartMinute: Int,
    val breakEndMinute: Int,
    val location: String,
    /** Calendar weekday numbers (1 = Sunday … 7 = Saturday). */
    val workWeekdays: Set<Int>,
) {
    val breakMinutes: Int get() = breakEndMinute - breakStartMinute
    val expectedMinutes: Int get() = endMinute - startMinute - breakMinutes
    val timeRange: String get() = "${EKFormat.clock(startMinute)} – ${EKFormat.clock(endMinute)}"
    val breakRange: String get() = "${EKFormat.clock(breakStartMinute)} – ${EKFormat.clock(breakEndMinute)}"
}

@Serializable
enum class DayKind {
    workday, weekend, holiday, leave;

    val title: String get() = L("schedule.kind.$name")

    val tone: BadgeTone
        get() = when (this) {
            workday -> BadgeTone.teal
            weekend -> BadgeTone.neutral
            holiday -> BadgeTone.warning
            leave -> BadgeTone.info
        }
}

data class ScheduleDay(
    val date: Instant,
    val kind: DayKind,
    val shift: ShiftTemplate? = null,
    val holidayName: String? = null,
    val leaveRequestId: String? = null,
) {
    val id: Instant get() = date
}

/**
 * Public holidays of Uzbekistan with fixed dates. Movable religious holidays (Ramazon hayiti,
 * Qurbon hayiti) are announced yearly and must come from the backend.
 */
data class PublicHoliday(val month: Int, val day: Int, val key: String) {
    val name: String get() = L("holiday.$key")

    companion object {
        val fixed = listOf(
            PublicHoliday(1, 1, "newYear"),
            PublicHoliday(1, 14, "defenders"),
            PublicHoliday(3, 8, "womensDay"),
            PublicHoliday(3, 21, "navruz"),
            PublicHoliday(5, 9, "remembrance"),
            PublicHoliday(9, 1, "independence"),
            PublicHoliday(10, 1, "teachers"),
            PublicHoliday(12, 8, "constitution"),
        )

        /** Days off (14-January is a memorable day, not a day off). */
        fun holiday(date: Instant): PublicHoliday? =
            fixed.firstOrNull { it.month == date.month && it.day == date.dayOfMonth && it.key != "defenders" }
    }
}
