package uz.ekadr.employee.data.repo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import uz.ekadr.employee.core.util.EKDate
import uz.ekadr.employee.data.model.Announcement
import uz.ekadr.employee.data.model.AppNotification
import uz.ekadr.employee.data.model.AttendanceRecord
import uz.ekadr.employee.data.model.AuthSession
import uz.ekadr.employee.data.model.Employee
import uz.ekadr.employee.data.model.EmployeeContext
import uz.ekadr.employee.data.model.EmployeeDocument
import uz.ekadr.employee.data.model.EmployeeRequest
import uz.ekadr.employee.data.model.EmployeeTask
import uz.ekadr.employee.data.model.FaceEnrollmentInfo
import uz.ekadr.employee.data.model.Payslip
import uz.ekadr.employee.data.model.RequestDraft
import uz.ekadr.employee.data.model.SalaryInfo
import uz.ekadr.employee.data.model.ShiftTemplate

// Repository contracts. UI and stores depend only on these interfaces.
// Two implementations, chosen once in `AppContainer` by `AppConfig.mode`:
//   * `API…Repository`  (data/api)  — the eKadr backend, docs/api/EMPLOYEE_API.md;
//   * `Mock…Repository` (data/mock) — on-device DEMO data only (no "DEMO" label in the UI since 2026-12-17).
//     Mock code is never used in `api` mode.

interface AuthRepository {
    /** Shared eKadr identity service. Returns tokens + the account (`scope` must be `company`). */
    suspend fun login(identifier: String, password: String): AuthSession
    /** Revokes the refresh token on the server (best effort — local tokens are cleared anyway). */
    suspend fun logout()
    /** Starts password recovery; returns the masked destination the code was "sent" to. */
    suspend fun requestPasswordReset(identifier: String): String
    suspend fun verifyOTP(code: String)
    suspend fun resetPassword(newPassword: String)
    suspend fun changePassword(current: String, new: String)
}

interface EmployeeRepository {
    /** `GET me` — employee, company, offices, attendance policy, permissions, face enrollment status. */
    suspend fun fetchContext(): EmployeeContext
    /** Updates fields the employee may change directly (contact details, emergency contact). */
    suspend fun updateContactInfo(employee: Employee): Employee
    suspend fun completeProfile(employee: Employee): Employee
    fun avatar(): ByteArray?
    suspend fun updateAvatar(jpeg: ByteArray?)
}

interface AttendanceRepository {
    suspend fun fetchShift(): ShiftTemplate
    suspend fun fetchRecords(): List<AttendanceRecord>
    /**
     * Records an attendance event. The SERVER sets the time and re-validates employee, company, office,
     * coordinates, accuracy, geofence, face verification and policy; the returned record is authoritative.
     */
    suspend fun submit(event: AttendanceEventRequest): AttendanceRecord
    /** Asks HR to review attendance manually (policy `allow_manual_review`). */
    suspend fun requestReview(review: AttendanceReviewRequest)
}

@Serializable
enum class AttendanceEventKind {
    @SerialName("check_in") checkIn,
    @SerialName("check_out") checkOut,
    @SerialName("break_start") breakStart,
    @SerialName("break_end") breakEnd;
}

/** `POST attendance/events`. No client timestamp and no "inside office" flag: the server decides. */
@Serializable
data class AttendanceEventRequest(
    val type: AttendanceEventKind,
    /** Office the employee believes they are at (preliminary client check); the server verifies it. */
    val officeId: String? = null,
    val location: LocationFix? = null,
    /** Single-use id from a successful face verification session. */
    val faceVerificationId: String? = null,
    /** Idempotency key — a retried request cannot create a second event. */
    val clientEventId: String,
)

/** One location reading, taken only for an attendance action. */
@Serializable
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Double,
    /** Device time of the fix — informational only; the server uses its own clock. */
    val capturedAt: EKDate,
    /** Android reports the location as mock (developer options / mock-location app). */
    val isSimulated: Boolean,
)

/** `POST attendance/reviews`. */
@Serializable
data class AttendanceReviewRequest(
    val type: AttendanceEventKind,
    /** Machine code of the failure that blocked the action (e.g. `outside_geofence`). */
    val failureCode: String,
    val comment: String,
    val officeId: String? = null,
    val location: LocationFix? = null,
    val clientEventId: String,
)

interface FaceRepository {
    suspend fun fetchEnrollment(): FaceEnrollmentInfo
    /** Records explicit consent for the given consent text version. */
    suspend fun giveConsent(version: String): FaceEnrollmentInfo
    /** Withdraws consent; the server deletes the biometric template. */
    suspend fun revokeConsent(): FaceEnrollmentInfo
    suspend fun startEnrollment(): FaceSession
    /**
     * Uploads ALL required captures (front, left, right) in one request and finishes the enrollment.
     * Images live only in memory and are never stored on the device.
     */
    suspend fun submitEnrollment(sessionId: String, captures: Map<FacePose, ByteArray>): FaceEnrollmentSubmitResult
    suspend fun startVerification(purpose: AttendanceEventKind): FaceSession
    suspend fun verify(sessionId: String, jpeg: ByteArray): FaceVerificationResult
}

@Serializable
enum class FacePose { front, left, right }

@Serializable
data class FaceSession(val id: String, val requiredPoses: List<FacePose>, val expiresAt: EKDate)

/**
 * Answer to the single enrollment upload: either the whole set is accepted (and `enrollment` holds the new
 * state), or it is rejected and `issues` says which photos to retake.
 */
@Serializable
data class FaceEnrollmentSubmitResult(
    val accepted: Boolean,
    val issues: List<FaceCaptureIssue>? = null,
    val enrollment: FaceEnrollmentInfo? = null,
)

@Serializable
data class FaceCaptureIssue(
    val pose: FacePose,
    /** `capture_quality_low`, `no_face`, `multiple_faces`, `pose_mismatch`, `liveness_failed` … */
    val issue: String,
)

@Serializable
data class FaceVerificationResult(
    /** `verified | rejected | liveness_failed` */
    val result: String,
    /** Present only when `verified`; single use, short-lived. */
    val verificationId: String? = null,
    val expiresAt: EKDate? = null,
) {
    val isVerified: Boolean get() = result == "verified" && verificationId != null
}

interface RequestRepository {
    suspend fun fetchRequests(): List<EmployeeRequest>
    suspend fun fetchLeaveEntitlement(): Int
    suspend fun submit(draft: RequestDraft): EmployeeRequest
    suspend fun cancel(id: String): EmployeeRequest
}

interface PayrollRepository {
    suspend fun fetchSalaryInfo(): SalaryInfo
    suspend fun fetchPayslips(): List<Payslip>
}

interface DocumentRepository {
    suspend fun fetchDocuments(): List<EmployeeDocument>
    suspend fun acknowledge(id: String): EmployeeDocument
    suspend fun markSeen(id: String)
}

interface TaskRepository {
    suspend fun fetchTasks(): List<EmployeeTask>
    suspend fun update(task: EmployeeTask): EmployeeTask
}

interface AnnouncementRepository {
    suspend fun fetchAnnouncements(): List<Announcement>
    suspend fun markRead(id: String)
    suspend fun setAttending(id: String, attending: Boolean): Announcement
}

interface NotificationRepository {
    suspend fun fetchNotifications(): List<AppNotification>
    suspend fun setRead(ids: List<String>, read: Boolean)
    suspend fun delete(id: String)
}
