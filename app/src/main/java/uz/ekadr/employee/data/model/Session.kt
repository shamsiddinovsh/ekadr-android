package uz.ekadr.employee.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import uz.ekadr.employee.core.util.EKDate

// Shared eKadr identity contract — the same `Session` the Web Admin receives
// (ekadr-admin/docs/api/platform.md → "Kirish"), plus the employee-app context (`GET me`).

/** `POST auth/login`, `POST auth/refresh`. */
@Serializable
data class AuthSession(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresIn: Int,
    val user: SessionUser,
)

@Serializable
data class SessionUser(
    val id: String,
    val fullName: String,
    val email: String? = null,
    val role: String,
    /** `company` for employees. A `platform` token is refused by the employee app. */
    val scope: String,
    val companyId: String? = null,
    val company: CompanySummary? = null,
    /** Linked employee record. Null — the account is not linked to an employee (cannot use the app). */
    val employeeId: String? = null,
    val mustChangePassword: Boolean = false,
)

@Serializable
data class CompanySummary(
    val id: String,
    val displayName: String,
    val legalName: String,
    val logo: String? = null,
    /** `pending_verification | active | suspended | archived` */
    val status: String,
    val timezone: String,
    val currency: String,
    val language: String,
)

/** Everything the app needs about the signed-in employee — `GET me`. Loaded after every login / restore. */
@Serializable
data class EmployeeContext(
    val employee: Employee,
    val company: CompanySummary,
    /** Employment status from HR: `active | invited | suspended | terminated`. */
    val employmentStatus: String,
    val branch: OrgUnit? = null,
    val department: OrgUnit? = null,
    /** Offices where this employee may record attendance (the server re-checks every event). */
    val offices: List<Office> = emptyList(),
    val attendancePolicy: AttendancePolicy? = null,
    /** Server-side permission keys, e.g. `payroll.view`. Hiding UI is convenience — the API checks too. */
    val permissions: List<String> = emptyList(),
    val faceEnrollment: FaceEnrollmentInfo,
    val hrContact: HRContactInfo? = null,
    /** Account still has the temporary password from HR — must change it before anything else. */
    val mustChangePassword: Boolean? = null,
) {
    fun can(permission: String): Boolean = permission in permissions
    val isActive: Boolean get() = employmentStatus == "active"
}

@Serializable
data class OrgUnit(val id: String, val name: String)

@Serializable
data class Office(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    /** Geofence radius in metres. */
    val radiusM: Double,
    val active: Boolean,
)

/** Company attendance policy assigned to the employee (Web Admin → Davomat siyosatlari). */
@Serializable
data class AttendancePolicy(
    val id: String,
    val name: String,
    val requireLocation: Boolean,
    val requireFace: Boolean,
    /** Location fixes less accurate than this are refused (metres). */
    val maxAccuracyM: Double,
    val allowBreaks: Boolean,
    val lateGraceMinutes: Int,
    /** Employee may ask HR to review a failed check-in / missing record. */
    val allowManualReview: Boolean,
)

@Serializable
enum class FaceEnrollmentState {
    @SerialName("not_enrolled") notEnrolled,
    @SerialName("pending") pending,
    @SerialName("enrolled") enrolled,
    @SerialName("failed") failed,
    @SerialName("reenroll_required") reenrollRequired,
    @SerialName("consent_revoked") consentRevoked,
    @SerialName("under_review") underReview;

    /** The employee has to (re-)enroll before face-verified attendance. */
    val needsEnrollment: Boolean get() = this in setOf(notEnrolled, failed, reenrollRequired, consentRevoked)

    /** Wire value (`not_enrolled` …) — used for localization keys like the iOS rawValue. */
    val rawValue: String
        get() = when (this) {
            notEnrolled -> "not_enrolled"
            reenrollRequired -> "reenroll_required"
            consentRevoked -> "consent_revoked"
            underReview -> "under_review"
            else -> name
        }
}

@Serializable
data class FaceEnrollmentInfo(
    val state: FaceEnrollmentState,
    /** Version of the consent text the employee accepted (null — not accepted). */
    val consentVersion: String? = null,
    val updatedAt: EKDate? = null,
    /** Shown for `failed` / `under_review` (server-provided, already localized). */
    val message: String? = null,
)

@Serializable
data class HRContactInfo(
    val name: String,
    val phone: String,
    val email: String,
    val office: String,
    val hours: String,
)

/** Permission keys the app reacts to (full list: docs/api/EMPLOYEE_API.md). */
object EmployeePermission {
    const val payrollView = "payroll.view"
    const val documentsView = "documents.view"
    const val profileEdit = "profile.edit_contact"
}
