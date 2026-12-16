package uz.ekadr.employee.feature.requests

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import uz.ekadr.employee.core.components.ToastCenter
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.WorkCalendar
import uz.ekadr.employee.core.util.addingDays
import uz.ekadr.employee.core.util.startOfDay
import uz.ekadr.employee.core.util.weekdayNumber
import uz.ekadr.employee.core.util.year
import uz.ekadr.employee.data.model.DayKind
import uz.ekadr.employee.data.model.EmployeeRequest
import uz.ekadr.employee.data.model.LeaveBalance
import uz.ekadr.employee.data.model.LeaveType
import uz.ekadr.employee.data.model.PublicHoliday
import uz.ekadr.employee.data.model.RequestDraft
import uz.ekadr.employee.data.model.RequestStatus
import uz.ekadr.employee.data.model.RequestType
import uz.ekadr.employee.data.model.ScheduleDay
import uz.ekadr.employee.data.model.ShiftTemplate
import uz.ekadr.employee.data.repo.RequestRepository
import uz.ekadr.employee.feature.attendance.AttendanceStore
import uz.ekadr.employee.feature.auth.LoadState
import java.time.Instant

/** Employee requests (incl. leave) and leave-balance rules. */
class RequestsStore(
    private val repository: RequestRepository,
    private val toasts: ToastCenter,
    private val onChange: () -> Unit,
) {
    var requests by mutableStateOf<List<EmployeeRequest>>(emptyList())
        private set
    var entitlement by mutableStateOf(0)
        private set
    var state by mutableStateOf<LoadState>(LoadState.Idle)

    /** Forget the signed-in employee's data (logout). */
    fun clear() { requests = emptyList(); entitlement = 0; state = LoadState.Idle }

    suspend fun load(force: Boolean = false) {
        if (state == LoadState.Loaded && !force) return
        if (requests.isEmpty()) state = LoadState.Loading
        try {
            coroutineScope {
                val r = async { repository.fetchRequests() }
                val e = async { repository.fetchLeaveEntitlement() }
                requests = r.await()
                entitlement = e.await()
            }
            state = LoadState.Loaded
            onChange()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (requests.isEmpty()) state = LoadState.Failed(e.userMessage) else toasts.error(e)
        }
    }

    fun request(id: String): EmployeeRequest? = requests.firstOrNull { it.id == id }

    val active: List<EmployeeRequest> get() = requests.filter { it.status.isActive }
    val leaveRequests: List<EmployeeRequest> get() = requests.filter { it.type == RequestType.leave }

    /** Approved or pending leave that has not ended yet. */
    val upcomingLeave: List<EmployeeRequest>
        get() {
            val today = Instant.now().startOfDay
            return leaveRequests
                .filter { (it.status == RequestStatus.approved || it.status.isActive) && (it.endDate ?: Instant.MIN) >= today }
                .sortedBy { it.startDate ?: Instant.MAX }
        }

    val approvedAbsences: List<EmployeeRequest>
        get() = requests.filter { it.status == RequestStatus.approved && it.type in setOf(RequestType.leave, RequestType.sickLeave, RequestType.businessTrip) }

    val leaveBalance: LeaveBalance
        get() {
            val year = Instant.now().year
            val annual = leaveRequests.filter { it.leaveType == LeaveType.annual && (it.startDate?.year ?: Int.MIN_VALUE) == year }
            val used = annual.filter { it.status == RequestStatus.approved }.sumOf { it.workDays ?: 0 }
            val pending = annual.filter { it.status.isActive }.sumOf { it.workDays ?: 0 }
            return LeaveBalance(entitlement, used, pending)
        }

    /** Existing approved/pending absence that overlaps the given range. */
    fun overlappingAbsence(start: Instant, end: Instant): EmployeeRequest? = requests.firstOrNull { r ->
        val s = r.startDate
        val e = r.endDate
        (r.status == RequestStatus.approved || r.status.isActive) &&
            r.type in setOf(RequestType.leave, RequestType.sickLeave, RequestType.businessTrip) &&
            s != null && e != null && s.startOfDay <= end.startOfDay && e.startOfDay >= start.startOfDay
    }

    /**
     * First range of `workdays` working days starting on/after `earliest` that does not collide with an
     * existing absence — used to pre-fill the leave form with a submittable suggestion.
     */
    fun suggestedFreeRange(workdays: Int, earliest: Instant): Pair<Instant, Instant> {
        var start = if (WorkCalendar.isWorkday(earliest)) earliest.startOfDay else WorkCalendar.nextWorkday(earliest)
        repeat(24) {
            val end = WorkCalendar.addWorkdays(workdays, start)
            val clashEnd = overlappingAbsence(start, end)?.endDate ?: return start to end
            start = WorkCalendar.nextWorkday(clashEnd)
        }
        return start to WorkCalendar.addWorkdays(workdays, start)
    }

    suspend fun submit(draft: RequestDraft): EmployeeRequest {
        val r = repository.submit(draft)
        requests = listOf(r) + requests
        onChange()
        return r
    }

    suspend fun cancel(id: String) {
        try {
            val r = repository.cancel(id)
            requests = requests.map { if (it.id == id) r else it }
            toasts.success(L("request.toast.cancelled"))
            onChange()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            toasts.error(e)
        }
    }
}

/** Builds the work calendar from the shift template, public holidays and approved absences. */
class ScheduleStore(private val attendance: AttendanceStore, private val requests: RequestsStore) {
    val shift: ShiftTemplate? get() = attendance.shift

    fun day(date: Instant): ScheduleDay {
        val d = date.startOfDay
        PublicHoliday.holiday(d)?.let { return ScheduleDay(d, DayKind.holiday, null, it.name) }
        val weekdays = shift?.workWeekdays ?: WorkCalendar.defaultWorkWeekdays
        if (d.weekdayNumber !in weekdays) return ScheduleDay(d, DayKind.weekend, null)
        requests.approvedAbsences.firstOrNull { it.covers(d) }?.let { r ->
            return ScheduleDay(d, DayKind.leave, null, r.title, r.id)
        }
        return ScheduleDay(d, DayKind.workday, shift)
    }

    fun days(inMonth: Instant): List<ScheduleDay> = WorkCalendar.monthGrid(inMonth).filterNotNull().map { day(it) }

    data class MonthStats(val work: Int, val rest: Int, val holidays: Int, val leave: Int)

    fun monthStats(month: Instant): MonthStats {
        val days = days(month)
        return MonthStats(days.count { it.kind == DayKind.workday }, days.count { it.kind == DayKind.weekend },
            days.count { it.kind == DayKind.holiday }, days.count { it.kind == DayKind.leave })
    }

    fun upcomingHolidays(limit: Int = 3): List<ScheduleDay> {
        val out = mutableListOf<ScheduleDay>()
        var d = Instant.now().startOfDay
        var guard = 0
        while (out.size < limit && guard < 400) {
            if (PublicHoliday.holiday(d) != null) out.add(day(d))
            d = d.addingDays(1)
            guard++
        }
        return out
    }
}
