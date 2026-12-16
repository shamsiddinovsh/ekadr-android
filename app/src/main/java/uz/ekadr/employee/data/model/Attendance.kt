package uz.ekadr.employee.data.model

import kotlinx.serialization.Serializable
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.EKDate
import uz.ekadr.employee.core.util.minuteOfDay
import uz.ekadr.employee.core.util.secondsSince
import java.time.Instant
import java.util.UUID

/** Semantic colour of a badge / icon chip. */
enum class BadgeTone { success, warning, error, info, neutral, teal }

@Serializable
enum class AttendanceStatus {
    present, late, absent, onLeave, sick, holiday;

    val title: String get() = L("attendance.status.$name")

    val tone: BadgeTone
        get() = when (this) {
            present -> BadgeTone.success
            late -> BadgeTone.warning
            absent -> BadgeTone.error
            onLeave, holiday -> BadgeTone.info
            sick -> BadgeTone.neutral
        }

    /** Statuses that count as "attended" for attendance percentage. */
    val countsAsAttended: Boolean get() = this == present || this == late
}

/** Grace period before an arrival is counted as late (mock business rule). */
const val lateGraceMinutes = 5

@Serializable
data class AttendanceRecord(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val date: EKDate,
    val checkIn: EKDate? = null,
    val checkOut: EKDate? = null,
    val breakStart: EKDate? = null,
    val breakEnd: EKDate? = null,
    val shiftStartMinute: Int,
    val shiftEndMinute: Int,
    val expectedMinutes: Int,
    val status: AttendanceStatus,
    val location: String,
    val note: String? = null,
) {
    fun breakMinutes(now: Instant = Instant.now()): Int {
        val bs = breakStart ?: return 0
        val end = breakEnd ?: checkOut ?: now
        return maxOf(0, (end.secondsSince(bs) / 60).toInt())
    }

    fun workedMinutes(now: Instant = Instant.now()): Int {
        val ci = checkIn ?: return 0
        val end = checkOut ?: now
        return maxOf(0, (end.secondsSince(ci) / 60).toInt() - breakMinutes(now))
    }

    val lateMinutes: Int
        get() {
            val ci = checkIn ?: return 0
            val late = ci.minuteOfDay - shiftStartMinute
            return if (late > lateGraceMinutes) late else 0
        }

    fun overtimeMinutes(now: Instant = Instant.now()): Int {
        if (checkOut == null) return 0
        return maxOf(0, workedMinutes(now) - expectedMinutes)
    }

    val earlyLeaveMinutes: Int
        get() {
            val co = checkOut ?: return 0
            return maxOf(0, shiftEndMinute - co.minuteOfDay)
        }

    val workState: WorkState
        get() = when {
            checkOut != null -> WorkState.finished
            breakStart != null && breakEnd == null -> WorkState.onBreak
            checkIn != null -> WorkState.working
            else -> WorkState.notStarted
        }
}

enum class WorkState {
    notStarted, working, onBreak, finished;

    val title: String get() = L("work.state.$name")
}

/** Aggregated attendance statistics for a period. */
data class AttendanceSummary(
    var workdays: Int = 0,
    var attended: Int = 0,
    var lateCount: Int = 0,
    var lateMinutes: Int = 0,
    var absences: Int = 0,
    var leaveDays: Int = 0,
    var workedMinutes: Int = 0,
    var expectedMinutes: Int = 0,
    var overtimeMinutes: Int = 0,
) {
    val attendanceRate: Double
        get() {
            val base = workdays - leaveDays
            if (base <= 0) return 0.0
            return minOf(1.0, attended.toDouble() / base)
        }
}
