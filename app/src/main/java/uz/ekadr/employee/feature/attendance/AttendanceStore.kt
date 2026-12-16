package uz.ekadr.employee.feature.attendance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import uz.ekadr.employee.core.components.ToastCenter
import uz.ekadr.employee.core.components.ToastMessage
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.WorkCalendar
import uz.ekadr.employee.core.util.addingDays
import uz.ekadr.employee.core.util.isSameDay
import uz.ekadr.employee.core.util.isSameMonth
import uz.ekadr.employee.core.util.isToday
import uz.ekadr.employee.core.util.minuteOfDay
import uz.ekadr.employee.core.util.startOfDay
import uz.ekadr.employee.core.util.startOfMonth
import uz.ekadr.employee.core.util.startOfWeek
import uz.ekadr.employee.data.model.AttendanceRecord
import uz.ekadr.employee.data.model.AttendanceStatus
import uz.ekadr.employee.data.model.AttendanceSummary
import uz.ekadr.employee.data.model.ShiftTemplate
import uz.ekadr.employee.data.model.WorkState
import uz.ekadr.employee.data.repo.AttendanceEventKind
import uz.ekadr.employee.data.repo.AttendanceEventRequest
import uz.ekadr.employee.data.repo.AttendanceRepository
import uz.ekadr.employee.data.repo.AttendanceReviewRequest
import uz.ekadr.employee.feature.auth.LoadState
import java.time.Instant

enum class AttendanceAction {
    checkIn, startBreak, endBreak, checkOut;

    val eventKind: AttendanceEventKind
        get() = when (this) {
            checkIn -> AttendanceEventKind.checkIn
            startBreak -> AttendanceEventKind.breakStart
            endBreak -> AttendanceEventKind.breakEnd
            checkOut -> AttendanceEventKind.checkOut
        }

    /** Check-in / check-out go through location, geofence and face checks; breaks do not. */
    val isBoundary: Boolean get() = this == checkIn || this == checkOut
}

/** Attendance state and business rules (check-in/out, breaks, statistics). */
class AttendanceStore(
    private val repository: AttendanceRepository,
    val toasts: ToastCenter,
    private val onChange: () -> Unit,
) {
    var records by mutableStateOf<List<AttendanceRecord>>(emptyList())
        private set
    var shift by mutableStateOf<ShiftTemplate?>(null)
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)
    var pendingAction by mutableStateOf<AttendanceAction?>(null)
        private set

    fun clear() { records = emptyList(); shift = null; state = LoadState.Idle; pendingAction = null }

    val today: AttendanceRecord? get() = records.firstOrNull { it.date.isToday }
    val workState: WorkState get() = today?.workState ?: WorkState.notStarted
    val isTodayWorkday: Boolean get() = WorkCalendar.isWorkday(Instant.now(), shift?.workWeekdays ?: WorkCalendar.defaultWorkWeekdays)

    suspend fun load(force: Boolean = false) {
        if (state == LoadState.Loaded && !force) return
        if (records.isEmpty()) state = LoadState.Loading
        try {
            coroutineScope {
                val s = async { repository.fetchShift() }
                val r = async { repository.fetchRecords() }
                shift = s.await()
                records = r.await()
            }
            state = LoadState.Loaded
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (records.isEmpty()) state = LoadState.Failed(e.userMessage) else toasts.error(e)
        }
    }

    fun record(id: String): AttendanceRecord? = records.firstOrNull { it.id == id }

    /** True when checking out now would end the day before the shift ends. */
    val isEarlyCheckout: Boolean
        get() {
            val s = shift ?: return false
            if (!isTodayWorkday) return false
            return Instant.now().minuteOfDay < s.endMinute
        }

    /**
     * Sends an attendance event (built by [AttendanceFlow] after its checks). The UI changes only after
     * the server confirms: the returned record — with the server's time — replaces today's.
     */
    suspend fun submit(event: AttendanceEventRequest, action: AttendanceAction): AttendanceRecord {
        pendingAction = action
        try {
            val rec = repository.submit(event)
            val i = records.indexOfFirst { it.date.isSameDay(rec.date) }
            val list = records.toMutableList()
            if (i >= 0) list[i] = rec else list.add(0, rec)
            records = list.sortedByDescending { it.date }
            announce(action, rec)
            onChange()
            return rec
        } finally {
            pendingAction = null
        }
    }

    suspend fun requestReview(review: AttendanceReviewRequest) = repository.requestReview(review)

    private fun announce(action: AttendanceAction, rec: AttendanceRecord) {
        when (action) {
            AttendanceAction.checkIn -> {
                val t = rec.checkIn?.let { EKFormat.time(it) } ?: "--:--"
                if (rec.status == AttendanceStatus.late) {
                    toasts.show(ToastMessage.Style.warning, L("attendance.toast.checkedInLate", t), L("attendance.toast.lateBy", rec.lateMinutes))
                } else {
                    toasts.success(L("attendance.toast.checkedIn", t))
                }
            }
            AttendanceAction.startBreak -> toasts.info(L("attendance.toast.breakStarted", rec.breakStart?.let { EKFormat.time(it) } ?: "--:--"))
            AttendanceAction.endBreak -> toasts.success(L("attendance.toast.breakEnded", rec.breakEnd?.let { EKFormat.time(it) } ?: "--:--"))
            AttendanceAction.checkOut -> toasts.success(
                L("attendance.toast.checkedOut", rec.checkOut?.let { EKFormat.time(it) } ?: "--:--"),
                L("attendance.toast.workedToday", EKFormat.duration(rec.workedMinutes())))
        }
    }

    /** Local pre-check for instant feedback only — the server re-validates every event. */
    fun validationError(action: AttendanceAction): String? = when (action) {
        AttendanceAction.checkIn -> when (workState) {
            WorkState.notStarted -> null
            WorkState.finished -> L("attendance.error.dayFinished")
            else -> L("attendance.error.alreadyCheckedIn")
        }
        AttendanceAction.startBreak -> if (workState == WorkState.working) {
            if (today?.breakStart == null) null else L("attendance.error.breakUsed")
        } else L("attendance.error.notWorking")
        AttendanceAction.endBreak -> if (workState == WorkState.onBreak) null else L("attendance.error.notOnBreak")
        AttendanceAction.checkOut -> when (workState) {
            WorkState.working, WorkState.onBreak -> null
            WorkState.finished -> L("attendance.error.alreadyCheckedOut")
            WorkState.notStarted -> L("attendance.error.notCheckedIn")
        }
    }

    fun toastError(message: String) = toasts.error(L("common.errorTitle"), message)

    // MARK: Statistics

    fun summary(start: Instant, end: Instant, now: Instant = Instant.now()): AttendanceSummary {
        val s = AttendanceSummary()
        val byDay = HashMap<Instant, AttendanceRecord>()
        records.forEach { byDay.putIfAbsent(it.date.startOfDay, it) }
        var day = start.startOfDay
        val last = minOf(end.startOfDay, now.startOfDay)
        val weekdays = shift?.workWeekdays ?: WorkCalendar.defaultWorkWeekdays
        while (day <= last) {
            val rec = byDay[day]
            val workday = WorkCalendar.isWorkday(day, weekdays)
            run {
                if (!workday) {
                    if (rec != null && rec.checkIn != null) {
                        s.workedMinutes += rec.workedMinutes(now)
                        s.overtimeMinutes += rec.workedMinutes(now)
                    }
                    return@run
                }
                if (day.isToday && (rec == null || rec.checkIn == null)) return@run // day not started yet
                s.workdays += 1
                if (rec == null) { s.absences += 1; return@run }
                when (rec.status) {
                    AttendanceStatus.onLeave, AttendanceStatus.sick, AttendanceStatus.holiday -> s.leaveDays += 1
                    AttendanceStatus.absent -> { s.absences += 1; s.expectedMinutes += rec.expectedMinutes }
                    AttendanceStatus.present, AttendanceStatus.late -> {
                        s.attended += 1
                        s.expectedMinutes += rec.expectedMinutes
                        s.workedMinutes += rec.workedMinutes(now)
                        s.overtimeMinutes += rec.overtimeMinutes(now)
                        if (rec.lateMinutes > 0) { s.lateCount += 1; s.lateMinutes += rec.lateMinutes }
                    }
                }
            }
            day = day.addingDays(1)
        }
        return s
    }

    val weekSummary: AttendanceSummary get() = summary(Instant.now().startOfWeek, Instant.now())
    val monthSummary: AttendanceSummary get() = summary(Instant.now().startOfMonth, Instant.now())

    /** Mon–Sun bars for the current week. */
    data class DayBar(val date: Instant, val ratio: Double?, val status: AttendanceStatus?)

    val currentWeekBars: List<DayBar> get() = weekBars(Instant.now())

    /** The current week, or last week while the current one has no finished day before today (e.g. on Monday). */
    val displayWeekBars: List<DayBar>
        get() {
            val current = currentWeekBars
            val today = Instant.now().startOfDay
            return if (current.any { it.ratio != null && it.date < today }) current else weekBars(Instant.now().addingDays(-7))
        }

    fun weekBars(containing: Instant): List<DayBar> = WorkCalendar.weekDays(containing).map { d ->
        val rec = records.firstOrNull { it.date.isSameDay(d) }
        if (rec == null || rec.checkIn == null || rec.expectedMinutes <= 0) DayBar(d, null, rec?.status)
        else DayBar(d, minOf(1.2, rec.workedMinutes().toDouble() / rec.expectedMinutes), rec.status)
    }

    fun records(inMonth: Instant): List<AttendanceRecord> =
        records.filter { it.date.isSameMonth(inMonth) }.sortedByDescending { it.date }
}
