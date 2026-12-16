package uz.ekadr.employee.data.mock

import uz.ekadr.employee.core.network.APIError
import uz.ekadr.employee.data.model.AttendancePolicy
import uz.ekadr.employee.data.model.CompanySummary
import uz.ekadr.employee.data.model.EmployeePermission
import uz.ekadr.employee.data.model.FaceEnrollmentInfo
import uz.ekadr.employee.data.model.FaceEnrollmentState
import uz.ekadr.employee.data.model.HRContactInfo
import uz.ekadr.employee.data.model.Office
import uz.ekadr.employee.data.model.lateGraceMinutes
import uz.ekadr.employee.data.repo.AttendanceEventKind
import uz.ekadr.employee.data.repo.FaceCaptureIssue
import uz.ekadr.employee.data.repo.FaceEnrollmentSubmitResult
import uz.ekadr.employee.data.repo.FacePose
import uz.ekadr.employee.data.repo.FaceRepository
import uz.ekadr.employee.data.repo.FaceSession
import uz.ekadr.employee.data.repo.FaceVerificationResult
import java.time.Instant
import java.util.UUID

/**
 * The demo company the on-device DEMO data belongs to. Same id and name as the Web Admin demo
 * company (`cmp_demo`), so both demos describe one tenant. Used only in `demo` mode.
 */
object DemoTenant {
    val company = CompanySummary(
        id = "cmp_demo", displayName = "Namuna Savdo", legalName = "«Namuna Savdo» MChJ", logo = null,
        status = "active", timezone = "Asia/Tashkent", currency = "UZS", language = "uz")

    /**
     * Demo office (Toshkent, Amir Temur ko‘chasi 108). On the emulator set this location in
     * Extended controls → Location to be inside the geofence.
     */
    val office = Office(id = "off_demo_main", name = "Toshkent filiali — bosh ofis",
        address = "Toshkent, Amir Temur ko‘chasi 108",
        latitude = 41.338_100, longitude = 69.285_000, radiusM = 200.0, active = true)

    val defaultPolicy = AttendancePolicy(
        id = "pol_demo_office", name = "Ofis: joylashuv + yuz", requireLocation = true, requireFace = true,
        maxAccuracyM = 100.0, allowBreaks = true, lateGraceMinutes = lateGraceMinutes, allowManualReview = true)

    /** Instrumented tests — no location / camera on the test runner. */
    val relaxedPolicy = AttendancePolicy(
        id = "pol_demo_relaxed", name = "Erkin (test)", requireLocation = false, requireFace = false,
        maxAccuracyM = 100.0, allowBreaks = true, lateGraceMinutes = lateGraceMinutes, allowManualReview = true)

    val hr = HRContactInfo(name = "Nilufar Saidova", phone = "+998 71 200 00 00", email = "hr@namunasavdo.uz",
        office = "Bosh ofis, 3-qavat, 305-xona", hours = "Du–Ju, 09:00–18:00")

    val permissions = listOf(EmployeePermission.payrollView, EmployeePermission.documentsView, EmployeePermission.profileEdit,
        "attendance.record", "requests.create", "leave.request")

    const val consentVersion = "face-consent-v1"
}

/**
 * DEMO face service: runs the real camera capture and on-device quality checks, but there is no
 * biometric server — nothing is uploaded and no face is compared. The UI labels every result "DEMO".
 */
class MockFaceRepository(private val source: MockDataSource) : FaceRepository {
    private val sessions = mutableMapOf<String, Instant>()
    /** Issued verification ids (single use, 2 minutes) — checked by `MockAttendanceRepository`. */
    private val verifications = mutableMapOf<String, Instant>()

    private val info: FaceEnrollmentInfo
        get() = source.db.faceEnrollment ?: FaceEnrollmentInfo(FaceEnrollmentState.notEnrolled)

    private fun store(i: FaceEnrollmentInfo): FaceEnrollmentInfo {
        source.mutate { it.copy(faceEnrollment = i) }
        return i
    }

    private fun shortId(n: Int) = UUID.randomUUID().toString().uppercase().take(n)

    override suspend fun fetchEnrollment(): FaceEnrollmentInfo {
        source.simulateNetwork()
        return info
    }

    override suspend fun giveConsent(version: String): FaceEnrollmentInfo {
        source.simulateNetwork()
        val i = info
        return store(i.copy(
            consentVersion = version,
            state = if (i.state == FaceEnrollmentState.consentRevoked) FaceEnrollmentState.notEnrolled else i.state,
            updatedAt = Instant.now()))
    }

    override suspend fun revokeConsent(): FaceEnrollmentInfo {
        source.simulateNetwork()
        return store(FaceEnrollmentInfo(FaceEnrollmentState.consentRevoked, null, Instant.now(), null))
    }

    override suspend fun startEnrollment(): FaceSession {
        source.simulateNetwork()
        if (info.consentVersion == null) throw APIError("consent_required", 403)
        val id = "fes_demo_${shortId(8)}"
        val expires = Instant.now().plusSeconds(600)
        sessions[id] = expires
        return FaceSession(id, FacePose.entries.toList(), expires)
    }

    override suspend fun submitEnrollment(sessionId: String, captures: Map<FacePose, ByteArray>): FaceEnrollmentSubmitResult {
        source.simulateNetwork()
        val exp = sessions[sessionId]
        if (exp == null || exp <= Instant.now()) throw APIError("enrollment_session_expired", 409)
        // The JPEGs are dropped right here: the demo keeps no face data at all.
        val issues = FacePose.entries.mapNotNull { pose ->
            if (captures[pose]?.isEmpty() != false) FaceCaptureIssue(pose, "capture_quality_low") else null
        }
        if (issues.isNotEmpty()) return FaceEnrollmentSubmitResult(false, issues, null)
        sessions.remove(sessionId)
        val i = info.copy(state = FaceEnrollmentState.enrolled, updatedAt = Instant.now(), message = null)
        return FaceEnrollmentSubmitResult(true, emptyList(), store(i))
    }

    override suspend fun startVerification(purpose: AttendanceEventKind): FaceSession {
        source.simulateNetwork()
        if (info.state != FaceEnrollmentState.enrolled) throw APIError("face_not_enrolled", 409)
        val id = "fvs_demo_${shortId(8)}"
        val expires = Instant.now().plusSeconds(120)
        sessions[id] = expires
        return FaceSession(id, listOf(FacePose.front), expires)
    }

    override suspend fun verify(sessionId: String, jpeg: ByteArray): FaceVerificationResult {
        source.simulateNetwork()
        val exp = sessions.remove(sessionId)
        if (exp == null || exp <= Instant.now()) throw APIError("verification_expired", 409)
        if (jpeg.isEmpty()) return FaceVerificationResult("rejected")
        val id = "fv_demo_${shortId(10)}"
        val expires = Instant.now().plusSeconds(120)
        verifications[id] = expires
        return FaceVerificationResult("verified", id, expires)
    }

    /** Consumes a verification id (single use). Mirrors the server rule. */
    fun consume(id: String?): Boolean {
        val exp = id?.let { verifications.remove(it) } ?: return false
        return exp > Instant.now()
    }
}
