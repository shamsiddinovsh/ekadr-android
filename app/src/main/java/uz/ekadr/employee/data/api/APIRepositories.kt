package uz.ekadr.employee.data.api

import kotlinx.serialization.Serializable
import uz.ekadr.employee.core.network.APIClient
import uz.ekadr.employee.core.network.APIError
import uz.ekadr.employee.core.network.Empty
import uz.ekadr.employee.core.security.SecureStore
import uz.ekadr.employee.core.util.APIDate
import uz.ekadr.employee.core.util.addingDays
import uz.ekadr.employee.core.util.trimmed
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.data.repo.*
import java.time.Instant
import java.util.UUID

// Real eKadr backend repositories (`api` mode). Endpoints: docs/api/EMPLOYEE_API.md (in ekadr-ios).
// No fallbacks to demo data and no invented results: every failure reaches the UI as an `APIError`
// (missing endpoint → `not_implemented`, shown as "not available yet").

// MARK: - Auth

class APIAuthRepository(private val api: APIClient, private val deviceId: String) : AuthRepository {
    private var resetId: String? = null
    private var resetToken: String? = null

    @Serializable
    data class LoginBody(val identifier: String, val password: String, val client: String = "employee_app", val deviceId: String)
    @Serializable data class RefreshBody(val refreshToken: String)
    @Serializable data class IdentifierBody(val identifier: String)
    @Serializable data class ForgotResp(val resetId: String, val destination: String)
    @Serializable data class VerifyBody(val resetId: String, val code: String)
    @Serializable data class VerifyResp(val resetToken: String)
    @Serializable data class ResetBody(val resetToken: String, val newPassword: String)
    @Serializable data class ChangeBody(val currentPassword: String, val newPassword: String)

    override suspend fun login(identifier: String, password: String): AuthSession =
        api.post("auth/login", LoginBody(identifier.trimmed, password, deviceId = deviceId), auth = false)

    override suspend fun logout() {
        val refresh = api.tokens.refreshToken ?: return
        runCatching { api.postVoid("auth/logout", RefreshBody(refresh), auth = false) }
    }

    override suspend fun requestPasswordReset(identifier: String): String {
        val r: ForgotResp = api.post("auth/password/forgot", IdentifierBody(identifier.trimmed), auth = false)
        resetId = r.resetId
        resetToken = null
        return r.destination
    }

    override suspend fun verifyOTP(code: String) {
        val id = resetId ?: throw APIError("invalid_code")
        val r: VerifyResp = api.post("auth/password/verify", VerifyBody(id, code), auth = false)
        resetToken = r.resetToken
    }

    override suspend fun resetPassword(newPassword: String) {
        val token = resetToken ?: throw APIError("invalid_code")
        api.postVoid("auth/password/reset", ResetBody(token, newPassword), auth = false)
        resetToken = null
        resetId = null
    }

    override suspend fun changePassword(current: String, new: String) {
        api.postVoid("auth/password/change", ChangeBody(current, new))
    }
}

/**
 * Random per-install identifier (not the advertising id), kept encrypted so the server can list and
 * revoke this device's session. Contains nothing about the person.
 */
object DeviceID {
    fun value(secure: SecureStore): String {
        secure.data("device-id")?.let { return String(it) }
        val s = UUID.randomUUID().toString().uppercase()
        secure.set(s.toByteArray(), "device-id")
        return s
    }
}

// MARK: - Employee

class APIEmployeeRepository(private val api: APIClient) : EmployeeRepository {
    private var avatarData: ByteArray? = null

    @Serializable
    data class ContactBody(
        val phone: String, val email: String, val address: String,
        val emergencyContactName: String, val emergencyContactRelation: String, val emergencyContactPhone: String,
        val completeProfile: Boolean,
    ) {
        constructor(e: Employee, complete: Boolean) : this(e.phone, e.email, e.address,
            e.emergencyContactName, e.emergencyContactRelation, e.emergencyContactPhone, complete)
    }

    override suspend fun fetchContext(): EmployeeContext = api.get("me")
    override suspend fun updateContactInfo(employee: Employee): Employee = api.patch("me/contact", ContactBody(employee, false))
    override suspend fun completeProfile(employee: Employee): Employee = api.patch("me/contact", ContactBody(employee, true))
    override fun avatar(): ByteArray? = avatarData

    override suspend fun updateAvatar(jpeg: ByteArray?) {
        if (jpeg != null) {
            api.upload<Empty>("me/avatar", emptyMap(), listOf(APIClient.UploadFile("file", "avatar.jpg", "image/jpeg", jpeg)))
        } else {
            api.delete("me/avatar")
        }
        avatarData = jpeg
    }
}

// MARK: - Attendance

class APIAttendanceRepository(private val api: APIClient) : AttendanceRepository {
    override suspend fun fetchShift(): ShiftTemplate = api.get("me/shift")

    override suspend fun fetchRecords(): List<AttendanceRecord> {
        val to = Instant.now()
        val from = to.addingDays(-92)
        return api.get("attendance/records", mapOf("from" to APIDate.dayString(from), "to" to APIDate.dayString(to)))
    }

    override suspend fun submit(event: AttendanceEventRequest): AttendanceRecord =
        api.post("attendance/events", event, idempotencyKey = event.clientEventId)

    override suspend fun requestReview(review: AttendanceReviewRequest) {
        api.postVoid("attendance/reviews", review)
    }
}

// MARK: - Face verification

class APIFaceRepository(private val api: APIClient) : FaceRepository {
    @Serializable data class ConsentBody(val version: String? = null, val accepted: Boolean)
    @Serializable data class PurposeBody(val purpose: AttendanceEventKind)

    override suspend fun fetchEnrollment(): FaceEnrollmentInfo = api.get("face/enrollment")
    override suspend fun giveConsent(version: String): FaceEnrollmentInfo = api.post("face/consent", ConsentBody(version, true))
    override suspend fun revokeConsent(): FaceEnrollmentInfo = api.post("face/consent", ConsentBody(null, false))
    override suspend fun startEnrollment(): FaceSession = api.post("face/enrollment/sessions", Empty())

    /** One multipart request; each pose is its own file part named after the pose (`front`, `left`, `right`). */
    override suspend fun submitEnrollment(sessionId: String, captures: Map<FacePose, ByteArray>): FaceEnrollmentSubmitResult {
        val files = FacePose.entries.mapNotNull { pose ->
            captures[pose]?.let { APIClient.UploadFile(pose.name, "${pose.name}.jpg", "image/jpeg", it) }
        }
        return api.upload("face/enrollment/sessions/$sessionId/submit", emptyMap(), files)
    }

    override suspend fun startVerification(purpose: AttendanceEventKind): FaceSession =
        api.post("face/verification/sessions", PurposeBody(purpose))

    override suspend fun verify(sessionId: String, jpeg: ByteArray): FaceVerificationResult =
        api.upload("face/verification/sessions/$sessionId/capture", emptyMap(), listOf(APIClient.UploadFile("image", "face.jpg", "image/jpeg", jpeg)))
}

// MARK: - Requests, payroll, documents, tasks, announcements, notifications

class APIRequestRepository(private val api: APIClient) : RequestRepository {
    @Serializable data class EntitlementResp(val annualDays: Int)

    override suspend fun fetchRequests(): List<EmployeeRequest> = api.get("requests")
    override suspend fun fetchLeaveEntitlement(): Int = api.get<EntitlementResp>("leave/entitlement").annualDays
    override suspend fun submit(draft: RequestDraft): EmployeeRequest =
        api.post("requests", draft, idempotencyKey = UUID.randomUUID().toString().uppercase())
    override suspend fun cancel(id: String): EmployeeRequest = api.post("requests/$id/cancel", Empty())
}

class APIPayrollRepository(private val api: APIClient) : PayrollRepository {
    override suspend fun fetchSalaryInfo(): SalaryInfo = api.get("payroll/salary")
    override suspend fun fetchPayslips(): List<Payslip> = api.get("payroll/payslips")
}

class APIDocumentRepository(private val api: APIClient) : DocumentRepository {
    override suspend fun fetchDocuments(): List<EmployeeDocument> = api.get("documents")
    override suspend fun acknowledge(id: String): EmployeeDocument = api.post("documents/$id/acknowledge", Empty())
    override suspend fun markSeen(id: String) { runCatching { api.postVoid("documents/$id/seen", Empty()) } }
}

class APITaskRepository(private val api: APIClient) : TaskRepository {
    override suspend fun fetchTasks(): List<EmployeeTask> = api.get("tasks")
    override suspend fun update(task: EmployeeTask): EmployeeTask = api.patch("tasks/${task.id}", task)
}

class APIAnnouncementRepository(private val api: APIClient) : AnnouncementRepository {
    @Serializable data class RsvpBody(val attending: Boolean)

    override suspend fun fetchAnnouncements(): List<Announcement> = api.get("announcements")
    override suspend fun markRead(id: String) { runCatching { api.postVoid("announcements/$id/read", Empty()) } }
    override suspend fun setAttending(id: String, attending: Boolean): Announcement = api.post("announcements/$id/rsvp", RsvpBody(attending))
}

class APINotificationRepository(private val api: APIClient) : NotificationRepository {
    @Serializable data class ReadBody(val ids: List<String>, val read: Boolean)

    override suspend fun fetchNotifications(): List<AppNotification> = api.get("notifications")
    override suspend fun setRead(ids: List<String>, read: Boolean) { runCatching { api.postVoid("notifications/read", ReadBody(ids, read)) } }
    override suspend fun delete(id: String) { runCatching { api.delete("notifications/$id") } }
}
