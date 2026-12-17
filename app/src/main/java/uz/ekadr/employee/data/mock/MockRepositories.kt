package uz.ekadr.employee.data.mock

import android.util.Base64
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.location.Geofence
import uz.ekadr.employee.core.network.APIError
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.WorkCalendar
import uz.ekadr.employee.core.util.addingDays
import uz.ekadr.employee.core.util.at
import uz.ekadr.employee.core.util.digits
import uz.ekadr.employee.core.util.isToday
import uz.ekadr.employee.core.util.minuteOfDay
import uz.ekadr.employee.core.util.secondsSince
import uz.ekadr.employee.core.util.startOfDay
import uz.ekadr.employee.core.util.trimmed
import uz.ekadr.employee.core.util.updated
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.data.repo.*
import java.time.Instant

// MARK: - Auth

class MockAuthRepository(private val source: MockDataSource) : AuthRepository {
    private var resetVerified = false

    private fun matches(identifier: String): Boolean {
        val e = source.db.employee
        val id = identifier.trimmed.lowercase()
        if (id.isEmpty()) return false
        if (id == e.id.lowercase() || id == e.email.lowercase()) return true
        val d = id.digits
        return d.length >= 9 && e.phone.digits.endsWith(d.takeLast(9))
    }

    override suspend fun login(identifier: String, password: String): AuthSession {
        source.simulateNetwork()
        if (!matches(identifier) || MockDataSource.hash(password) != source.db.passwordHash) throw RepositoryError.InvalidCredentials
        val e = source.db.employee
        // Demo tokens are opaque placeholders; they never leave the device and authorize nothing.
        return AuthSession("demo-access", "demo-refresh", 3600,
            SessionUser(id = "acc_demo_employee", fullName = e.fullName, email = e.email, role = "employee",
                scope = "company", companyId = DemoTenant.company.id, company = DemoTenant.company,
                employeeId = e.id, mustChangePassword = source.db.mustChangePassword ?: false))
    }

    override suspend fun logout() {}

    override suspend fun requestPasswordReset(identifier: String): String {
        source.simulateNetwork()
        if (!matches(identifier)) throw RepositoryError.Rule(L("auth.error.unknownUser"))
        resetVerified = false
        val digits = source.db.employee.phone.digits
        return "+998 •• ••• •• ${digits.takeLast(2)}"
    }

    override suspend fun verifyOTP(code: String) {
        source.simulateNetwork()
        if (code != MockDataSource.demoOTP) throw RepositoryError.InvalidOTP
        resetVerified = true
    }

    override suspend fun resetPassword(newPassword: String) {
        source.simulateNetwork()
        if (!resetVerified) throw RepositoryError.InvalidOTP
        source.mutate { it.copy(passwordHash = MockDataSource.hash(newPassword)) }
        resetVerified = false
    }

    override suspend fun changePassword(current: String, new: String) {
        source.simulateNetwork()
        if (MockDataSource.hash(current) != source.db.passwordHash) throw RepositoryError.Rule(L("security.error.currentPassword"))
        source.mutate { it.copy(passwordHash = MockDataSource.hash(new), mustChangePassword = false) }
    }
}

// MARK: - Employee

class MockEmployeeRepository(private val source: MockDataSource) : EmployeeRepository {
    override suspend fun fetchContext(): EmployeeContext {
        source.simulateNetwork()
        val db = source.db
        return EmployeeContext(
            employee = db.employee, company = DemoTenant.company, employmentStatus = "active",
            branch = OrgUnit("br_demo_tash", db.employee.branch),
            department = OrgUnit("dep_demo_it", db.employee.department),
            offices = listOf(DemoTenant.office), attendancePolicy = db.policy ?: DemoTenant.defaultPolicy,
            permissions = DemoTenant.permissions,
            faceEnrollment = db.faceEnrollment ?: FaceEnrollmentInfo(FaceEnrollmentState.notEnrolled),
            hrContact = DemoTenant.hr, mustChangePassword = db.mustChangePassword)
    }

    override suspend fun updateContactInfo(employee: Employee): Employee {
        source.simulateNetwork()
        source.mutate { db ->
            db.copy(employee = db.employee.copy(
                phone = employee.phone, email = employee.email, address = employee.address,
                emergencyContactName = employee.emergencyContactName,
                emergencyContactRelation = employee.emergencyContactRelation,
                emergencyContactPhone = employee.emergencyContactPhone))
        }
        return source.db.employee
    }

    override suspend fun completeProfile(employee: Employee): Employee {
        updateContactInfo(employee)
        source.mutate { it.copy(employee = it.employee.copy(profileCompleted = true)) }
        return source.db.employee
    }

    override fun avatar(): ByteArray? = source.db.avatarJPEG?.let { Base64.decode(it, Base64.NO_WRAP) }

    override suspend fun updateAvatar(jpeg: ByteArray?) {
        source.simulateNetwork()
        source.mutate { it.copy(avatarJPEG = jpeg?.let { b -> Base64.encodeToString(b, Base64.NO_WRAP) }) }
    }
}

// MARK: - Attendance

class MockAttendanceRepository(private val source: MockDataSource, private val face: MockFaceRepository) : AttendanceRepository {
    private val seenEvents = mutableSetOf<String>()

    /**
     * The demo "server": the same checks the backend must run (docs/api/EMPLOYEE_API.md → attendance/events).
     * Time comes from this side (`Instant.now()` here = server clock), never from the request.
     */
    override suspend fun submit(event: AttendanceEventRequest): AttendanceRecord {
        source.simulateNetwork()
        if (!seenEvents.add(event.clientEventId)) throw APIError("duplicate_event", 409)
        val policy = source.db.policy ?: DemoTenant.defaultPolicy
        // Location + geofence only for check-in / check-out (breaks are recorded where the employee is).
        val needsChecks = event.type == AttendanceEventKind.checkIn || event.type == AttendanceEventKind.checkOut
        if (needsChecks && policy.requireLocation) {
            val fix = event.location ?: throw APIError("location_required", 422)
            if (fix.accuracyM > policy.maxAccuracyM) throw APIError("location_accuracy_low", 422)
            val offices = listOf(DemoTenant.office)
            event.officeId?.let { id -> offices.firstOrNull { it.id == id }?.let { if (!it.active) throw APIError("office_disabled", 409) } }
            // DEMO: the geofence is not enforced — a check-in is accepted wherever the employee is.
            // The real backend must reject `outside_geofence` (docs/api/EMPLOYEE_API.md → attendance/events).
        }
        if (needsChecks && policy.requireFace) {
            if (!face.consume(event.faceVerificationId)) throw APIError("face_verification_required", 403)
        }
        if ((event.type == AttendanceEventKind.breakStart || event.type == AttendanceEventKind.breakEnd) && !policy.allowBreaks) {
            throw APIError("break_not_allowed", 403)
        }
        val now = Instant.now()
        return when (event.type) {
            AttendanceEventKind.checkIn -> record(now)
            AttendanceEventKind.breakStart -> startBreak(now)
            AttendanceEventKind.breakEnd -> endBreak(now)
            AttendanceEventKind.checkOut -> checkOut(now)
        }
    }

    override suspend fun requestReview(review: AttendanceReviewRequest) {
        source.simulateNetwork()
        if (!(source.db.policy ?: DemoTenant.defaultPolicy).allowManualReview) throw APIError("forbidden", 403)
        source.mutate { it.copy(reviewRequests = (it.reviewRequests ?: 0) + 1) }
    }

    override suspend fun fetchShift(): ShiftTemplate {
        source.simulateNetwork()
        return source.db.shift
    }

    override suspend fun fetchRecords(): List<AttendanceRecord> {
        source.simulateNetwork()
        backfill()
        return source.db.attendance.sortedByDescending { it.date }
    }

    /**
     * Keeps the demo continuous when the app is opened on later days:
     * closes forgotten open days and generates plausible history for days the app was not used.
     */
    private fun backfill() {
        val today = Instant.now().startOfDay
        source.mutate { db ->
            var list = db.attendance.map { r ->
                if (r.date < today && r.checkIn != null && r.checkOut == null) {
                    val day = r.date
                    r.copy(
                        // Never close before the employee arrived (a check-in after the shift end would get 0 min).
                        breakEnd = if (r.breakStart != null && r.breakEnd == null) maxOf(day.at(db.shift.breakEndMinute), r.breakStart) else r.breakEnd,
                        checkOut = maxOf(day.at(db.shift.endMinute), r.checkIn),
                        note = L("attendance.autoClosed"))
                } else r
            }
            val last = list.maxOfOrNull { it.date } ?: today.addingDays(-30)
            var day = last.addingDays(1)
            val added = mutableListOf<AttendanceRecord>()
            while (day < today) {
                MockDataFactory.record(day, db.shift, db.requests)?.let { added.add(it) }
                day = day.addingDays(1)
            }
            list = list + added
            db.copy(attendance = list)
        }
    }

    private fun todayIndex(): Int = source.db.attendance.indexOfFirst { it.date.isToday }

    private fun notify(title: String, message: String) {
        source.mutate { db ->
            db.copy(notifications = listOf(AppNotification(title = title, message = message, date = Instant.now(),
                category = NotificationCategory.attendance, isRead = false, link = DeepLink.Attendance)) + db.notifications)
        }
    }

    private fun record(date: Instant): AttendanceRecord {
        val i = todayIndex()
        if (i >= 0 && source.db.attendance[i].checkIn != null) {
            throw APIError(if (source.db.attendance[i].checkOut == null) "already_checked_in" else "already_checked_out", 409)
        }
        val shift = source.db.shift
        val isWorkday = WorkCalendar.isWorkday(date, shift.workWeekdays)
        var rec = AttendanceRecord(
            date = date.startOfDay, checkIn = date,
            shiftStartMinute = shift.startMinute, shiftEndMinute = shift.endMinute,
            expectedMinutes = if (isWorkday) shift.expectedMinutes else 0,
            status = AttendanceStatus.present, location = DemoTenant.office.name,
            note = if (isWorkday) null else L("attendance.note.dayOffWork"))
        val grace = (source.db.policy ?: DemoTenant.defaultPolicy).lateGraceMinutes
        if (isWorkday && (date.minuteOfDay - shift.startMinute) > grace) rec = rec.copy(status = AttendanceStatus.late)
        source.mutate { db -> db.copy(attendance = db.attendance.filterNot { it.date.isToday } + rec) }
        if (rec.status == AttendanceStatus.late) notify(L("notification.late.title"), L("notification.late.message", rec.lateMinutes))
        else notify(L("notification.checkIn.title"), L("notification.checkIn.message", EKFormat.time(date)))
        return rec
    }

    private fun startBreak(date: Instant): AttendanceRecord {
        val i = todayIndex()
        if (i < 0 || source.db.attendance[i].workState != WorkState.working) throw APIError("not_checked_in", 409)
        if (source.db.attendance[i].breakStart != null) throw APIError("break_not_allowed", 409)
        source.mutate { it.copy(attendance = it.attendance.updated(i) { r -> r.copy(breakStart = date) }) }
        return source.db.attendance[i]
    }

    private fun endBreak(date: Instant): AttendanceRecord {
        val i = todayIndex()
        if (i < 0 || source.db.attendance[i].workState != WorkState.onBreak) throw APIError("not_on_break", 409)
        source.mutate { it.copy(attendance = it.attendance.updated(i) { r -> r.copy(breakEnd = date) }) }
        return source.db.attendance[i]
    }

    private fun checkOut(date: Instant): AttendanceRecord {
        val i = todayIndex()
        if (i < 0 || source.db.attendance[i].checkIn == null) throw APIError("not_checked_in", 409)
        if (source.db.attendance[i].checkOut != null) throw APIError("already_checked_out", 409)
        source.mutate { db ->
            db.copy(attendance = db.attendance.updated(i) { r ->
                r.copy(breakEnd = if (r.workState == WorkState.onBreak) date else r.breakEnd, checkOut = date)
            })
        }
        val rec = source.db.attendance[i]
        notify(L("notification.checkOut.title"), L("notification.checkOut.message", EKFormat.duration(rec.workedMinutes(date))))
        return rec
    }
}

// MARK: - Requests

class MockRequestRepository(private val source: MockDataSource) : RequestRepository {
    /**
     * Demo-only: user-created requests move from "submitted" to "in review" after this delay,
     * imitating HR picking them up. Approval decisions are never simulated automatically.
     */
    private val reviewDelay = 120L

    override suspend fun fetchRequests(): List<EmployeeRequest> {
        source.simulateNetwork()
        progressDemoRequests()
        return source.db.requests.sortedByDescending { it.createdAt }
    }

    private fun progressDemoRequests() {
        val now = Instant.now()
        val seededAt = source.db.seededAt
        source.mutate { db ->
            val newNotes = mutableListOf<AppNotification>()
            val reqs = db.requests.map { r ->
                if (r.status != RequestStatus.submitted || r.createdAt <= seededAt || now.secondsSince(r.createdAt) <= reviewDelay) r
                else {
                    newNotes.add(AppNotification(
                        title = L("notification.requestInReview.title"),
                        message = L("notification.requestInReview.message", r.id, r.title),
                        date = now, category = NotificationCategory.requests, isRead = false, link = DeepLink.Request(r.id)))
                    r.copy(status = RequestStatus.inReview, history = r.history + RequestEvent(status = RequestStatus.inReview,
                        date = r.createdAt.plusSeconds(reviewDelay), actor = MockDataFactory.hrActor, comment = L("request.demo.inReviewComment")))
                }
            }
            db.copy(requests = reqs, notifications = newNotes.reversed() + db.notifications)
        }
    }

    override suspend fun fetchLeaveEntitlement(): Int {
        source.simulateNetwork()
        return source.db.leaveEntitlement
    }

    override suspend fun submit(draft: RequestDraft): EmployeeRequest {
        source.simulateNetwork()
        val now = Instant.now()
        val id = source.nextRequestID()
        val request = EmployeeRequest(
            id = id, type = draft.type, createdAt = now, status = RequestStatus.submitted,
            history = listOf(RequestEvent(status = RequestStatus.submitted, date = now, actor = source.db.employee.fullName)),
            startDate = draft.startDate, endDate = draft.endDate,
            startMinute = draft.startMinute, endMinute = draft.endMinute,
            leaveType = draft.leaveType, subject = draft.subject, destination = draft.destination,
            dataField = draft.dataField, newValue = draft.newValue,
            certificateKind = draft.certificateKind, copies = draft.copies,
            shiftOption = draft.shiftOption, colleague = draft.colleague, transport = draft.transport,
            reason = draft.reason.trimmed, attachments = draft.attachments, workDays = draft.workDays)
        source.mutate { db ->
            db.copy(requests = listOf(request) + db.requests,
                notifications = listOf(AppNotification(
                    title = L("notification.requestSent.title"),
                    message = L("notification.requestSent.message", request.id, request.title),
                    date = now, category = NotificationCategory.requests, isRead = false, link = DeepLink.Request(request.id))) + db.notifications)
        }
        return request
    }

    override suspend fun cancel(id: String): EmployeeRequest {
        source.simulateNetwork()
        val i = source.db.requests.indexOfFirst { it.id == id }
        if (i < 0) throw RepositoryError.NotFound
        if (!source.db.requests[i].status.isActive) throw RepositoryError.Rule(L("request.error.cannotCancel"))
        source.mutate { db ->
            db.copy(requests = db.requests.updated(i) { r ->
                r.copy(status = RequestStatus.cancelled, history = r.history + RequestEvent(status = RequestStatus.cancelled,
                    date = Instant.now(), actor = db.employee.fullName, comment = L("request.cancelledByEmployee")))
            })
        }
        return source.db.requests[i]
    }
}

// MARK: - Payroll, documents, tasks, announcements, notifications

class MockPayrollRepository(private val source: MockDataSource) : PayrollRepository {
    override suspend fun fetchSalaryInfo(): SalaryInfo {
        source.simulateNetwork()
        return source.db.salary
    }

    override suspend fun fetchPayslips(): List<Payslip> {
        source.simulateNetwork()
        return source.db.payslips.sortedByDescending { it.period }
    }
}

class MockDocumentRepository(private val source: MockDataSource) : DocumentRepository {
    override suspend fun fetchDocuments(): List<EmployeeDocument> {
        source.simulateNetwork()
        return source.db.documents.sortedByDescending { it.issuedAt }
    }

    override suspend fun acknowledge(id: String): EmployeeDocument {
        source.simulateNetwork()
        val i = source.db.documents.indexOfFirst { it.id == id }
        if (i < 0) throw RepositoryError.NotFound
        source.mutate { db ->
            db.copy(documents = db.documents.updated(i) { it.copy(status = DocumentStatus.signed, acknowledgedAt = Instant.now(), isNew = false) })
        }
        return source.db.documents[i]
    }

    override suspend fun markSeen(id: String) {
        val i = source.db.documents.indexOfFirst { it.id == id }
        if (i < 0 || !source.db.documents[i].isNew) return
        source.mutate { db -> db.copy(documents = db.documents.updated(i) { it.copy(isNew = false) }) }
    }
}

class MockTaskRepository(private val source: MockDataSource) : TaskRepository {
    override suspend fun fetchTasks(): List<EmployeeTask> {
        source.simulateNetwork()
        return source.db.tasks
    }

    override suspend fun update(task: EmployeeTask): EmployeeTask {
        source.simulateNetwork()
        val i = source.db.tasks.indexOfFirst { it.id == task.id }
        if (i < 0) throw RepositoryError.NotFound
        source.mutate { db -> db.copy(tasks = db.tasks.updated(i) { task }) }
        return task
    }
}

class MockAnnouncementRepository(private val source: MockDataSource) : AnnouncementRepository {
    override suspend fun fetchAnnouncements(): List<Announcement> {
        source.simulateNetwork()
        return source.db.announcements.sortedWith(compareByDescending<Announcement> { it.isPinned }.thenByDescending { it.publishedAt })
    }

    override suspend fun markRead(id: String) {
        val i = source.db.announcements.indexOfFirst { it.id == id }
        if (i < 0) return
        source.mutate { db -> db.copy(announcements = db.announcements.updated(i) { it.copy(isRead = true) }) }
    }

    override suspend fun setAttending(id: String, attending: Boolean): Announcement {
        source.simulateNetwork()
        val i = source.db.announcements.indexOfFirst { it.id == id }
        if (i < 0) throw RepositoryError.NotFound
        source.mutate { db -> db.copy(announcements = db.announcements.updated(i) { it.copy(isAttending = attending) }) }
        return source.db.announcements[i]
    }
}

class MockNotificationRepository(private val source: MockDataSource) : NotificationRepository {
    override suspend fun fetchNotifications(): List<AppNotification> {
        source.simulateNetwork()
        return source.db.notifications.sortedByDescending { it.date }
    }

    override suspend fun setRead(ids: List<String>, read: Boolean) {
        val set = ids.toSet()
        source.mutate { db -> db.copy(notifications = db.notifications.map { if (it.id in set) it.copy(isRead = read) else it }) }
    }

    override suspend fun delete(id: String) {
        source.mutate { db -> db.copy(notifications = db.notifications.filterNot { it.id == id }) }
    }
}
