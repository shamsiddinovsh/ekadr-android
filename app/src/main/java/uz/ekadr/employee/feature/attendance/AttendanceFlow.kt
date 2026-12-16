package uz.ekadr.employee.feature.attendance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.location.Geofence
import uz.ekadr.employee.core.location.LocationError
import uz.ekadr.employee.core.location.LocationProviding
import uz.ekadr.employee.core.network.APIError
import uz.ekadr.employee.core.network.apiCode
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.core.util.trimmed
import uz.ekadr.employee.data.model.AttendancePolicy
import uz.ekadr.employee.data.model.FaceEnrollmentState
import uz.ekadr.employee.data.model.Office
import uz.ekadr.employee.data.repo.AttendanceEventRequest
import uz.ekadr.employee.data.repo.AttendanceReviewRequest
import uz.ekadr.employee.data.repo.FaceRepository
import uz.ekadr.employee.data.repo.FaceSession
import uz.ekadr.employee.data.repo.LocationFix
import uz.ekadr.employee.feature.auth.SessionStore
import java.util.UUID
import kotlin.math.roundToInt

/**
 * "Ishni boshlash" / "Ishni tugatish" pipeline:
 *   1. eligibility (session, active account, policy, not already checked in, face enrolled)
 *   2. location — requested only now, one fix, accuracy checked against the policy
 *   3. office geofence — PRELIMINARY client check against the offices from `GET me`
 *   4. face verification — server / biometric provider decides verified / rejected / liveness
 *   5. submission — the server validates everything again and returns the authoritative record.
 * Nothing is shown as successful before step 5 returns.
 */
class AttendanceFlow(
    private val session: SessionStore,
    private val attendance: AttendanceStore,
    private val faces: FaceRepository,
    private val location: LocationProviding,
    private val scope: CoroutineScope,
    /** False only in DEMO mode: the location is still read (and its accuracy checked), but the employee may be
     *  anywhere. With the real API the geofence is enforced here and again by the server. */
    private val enforcesGeofence: Boolean = true,
) {
    enum class Step {
        eligibility, location, office, face, submit;

        val title: String get() = L("flow.step.$key")
        val key: String get() = name
    }

    enum class StepState { pending, running, done, skipped, failed }

    data class Failure(
        val step: Step,
        val code: String,
        val message: String,
        /** Retrying may help (network, accuracy, outside geofence after moving, face retake). */
        val canRetry: Boolean = true,
        /** Opens system Settings (location / camera permission). */
        val opensSettings: Boolean = false,
        /** Leads to face enrollment. */
        val opensEnrollment: Boolean = false,
        /** Policy lets the employee ask HR for a manual review. */
        val canRequestReview: Boolean = false,
    )

    sealed class Stage {
        data object Idle : Stage()
        data object Running : Stage()
        /** The camera is open; the verification session is requested meanwhile ([faceSessionJob]). */
        data object FaceCapture : Stage()
        data class Failed(val failure: Failure) : Stage()
    }

    var action by mutableStateOf<AttendanceAction?>(null)
        private set
    var stage by mutableStateOf<Stage>(Stage.Idle)
        private set
    private val states = mutableStateMapOf<Step, StepState>()
    /** Office matched by the preliminary check, and the distance to it. */
    var office by mutableStateOf<Office?>(null)
        private set
    var distance by mutableStateOf<Double?>(null)
        private set
    var fix by mutableStateOf<LocationFix?>(null)
        private set
    var reviewSent by mutableStateOf(false)
        private set

    private var faceVerificationId: String? = null
    /** The location fix, requested while the camera is open. */
    private var locationJob: Deferred<LocationFix>? = null
    /** The face verification session, requested while the camera is open. */
    private var faceSessionJob: Deferred<FaceSession>? = null
    /** Same idempotency key for retries of one attempt — a repeated request cannot double-record. */
    private var clientEventId = UUID.randomUUID().toString().uppercase()

    val isPresented: Boolean get() = stage != Stage.Idle

    val policy: AttendancePolicy? get() = session.context?.attendancePolicy

    /** Steps shown for the current action (breaks skip location / office / face). */
    val visibleSteps: List<Step>
        get() {
            val a = action
            if (a == null || !a.isBoundary) return listOf(Step.eligibility, Step.submit)
            val steps = mutableListOf(Step.eligibility)
            if (policy?.requireLocation == true) steps += listOf(Step.location, Step.office)
            if (policy?.requireFace == true) steps += Step.face
            steps += Step.submit
            return steps
        }

    fun state(step: Step): StepState = states[step] ?: StepState.pending

    // MARK: Run

    fun start(action: AttendanceAction) {
        if (!(stage == Stage.Idle || isTerminal)) return
        this.action = action
        reviewSent = false
        clientEventId = UUID.randomUUID().toString().uppercase()
        if (action.isBoundary) stage = Stage.Running
        begin()
    }

    /** A failed submission is simply sent again (same proof, same idempotency key);
     *  any other failure starts over with a new location fix and a new face capture. */
    fun retry() {
        val f = (stage as? Stage.Failed)?.failure ?: return
        stage = Stage.Running
        if (f.step == Step.submit) {
            scope.launch { run(Step.submit) }
        } else {
            clientEventId = UUID.randomUUID().toString().uppercase()
            begin()
        }
    }

    fun reset() {
        cancelJobs()
        stage = Stage.Idle
        action = null
        states.clear()
    }

    private fun cancelJobs() {
        locationJob?.cancel(); locationJob = null
        faceSessionJob?.cancel(); faceSessionJob = null
    }

    private val isTerminal: Boolean get() = stage is Stage.Failed

    /** Eligibility (synchronous), then the camera opens AT ONCE while the location and the verification session
     *  are requested in the background — nothing waits for the network before the employee sees the camera. */
    private fun begin() {
        val action = action ?: return
        states.clear()
        office = null
        distance = null
        fix = null
        faceVerificationId = null
        cancelJobs()
        states[Step.eligibility] = StepState.running
        if (!checkEligibility(action)) return
        states[Step.eligibility] = StepState.done
        val p = policy
        if (action.isBoundary && p?.requireLocation == true) requestLocation(p)
        if (action.isBoundary && p?.requireFace == true) {
            // Own job: a failed request must not cancel the app scope; it is reported after the capture.
            faceSessionJob = scope.async(SupervisorJob()) { faces.startVerification(action.eventKind) }
            stage = Stage.FaceCapture
            return
        }
        val next = visibleSteps.getOrNull(1) ?: return
        scope.launch { run(next) }
    }

    private fun requestLocation(p: AttendancePolicy): Deferred<LocationFix> =
        scope.async(SupervisorJob()) { location.currentFix(p.maxAccuracyM, 15.0) }.also { locationJob = it }

    /** False once the user closed the flow (breaks never show it, so they stay active). */
    private fun isActive(action: AttendanceAction): Boolean =
        this.action == action && (!action.isBoundary || stage == Stage.Running)

    private suspend fun run(first: Step) {
        val action = action ?: return
        val steps = visibleSteps
        val startIndex = steps.indexOf(first)
        if (startIndex < 0) return
        for (step in steps.drop(startIndex)) {
            states[step] = StepState.running
            val ok = when (step) {
                Step.eligibility -> checkEligibility(action)
                Step.location -> readLocation()
                Step.office -> checkOffice()
                Step.face -> {
                    begin() // reopens the camera; continues in `faceCaptured`
                    return
                }
                Step.submit -> submit(action)
            }
            if (!ok) return
            states[step] = StepState.done
        }
    }

    // MARK: Steps

    private fun fail(step: Step, code: String, message: String? = null, retry: Boolean = true, settings: Boolean = false, enrollment: Boolean = false) {
        states[step] = StepState.failed
        val review = (policy?.allowManualReview ?: false) && action?.isBoundary == true &&
            code in setOf("outside_geofence", "location_accuracy_low", "face_verification_failed", "liveness_failed",
                "camera_unavailable", "location_unavailable", "office_disabled")
        val f = Failure(step, code, message ?: APIError(code).message, retry, settings, enrollment, review)
        if (action?.isBoundary == true) {
            stage = Stage.Failed(f)
        } else {
            // Breaks run without the sheet: show the reason as a toast.
            stage = Stage.Idle
            attendance.toastError(f.message)
        }
        Haptics.error()
    }

    private fun checkEligibility(action: AttendanceAction): Boolean {
        val ctx = session.context ?: run { fail(Step.eligibility, "session_expired", retry = false); return false }
        if (!ctx.isActive) { fail(Step.eligibility, "account_inactive", retry = false); return false }
        val policy = ctx.attendancePolicy ?: run { fail(Step.eligibility, "no_attendance_policy", retry = false); return false }
        attendance.validationError(action)?.let { fail(Step.eligibility, "state", message = it, retry = false); return false }
        if (!action.isBoundary && !policy.allowBreaks) { fail(Step.eligibility, "break_not_allowed", retry = false); return false }
        if (action.isBoundary && policy.requireFace && ctx.faceEnrollment.state != FaceEnrollmentState.enrolled) {
            val s = ctx.faceEnrollment.state
            val code = if (s == FaceEnrollmentState.pending || s == FaceEnrollmentState.underReview) "face_enrollment_pending" else "face_not_enrolled"
            fail(Step.eligibility, code, retry = false, enrollment = code == "face_not_enrolled")
            return false
        }
        if (action.isBoundary && policy.requireLocation && ctx.offices.none { it.active }) {
            fail(Step.eligibility, "no_office_assigned", retry = false)
            return false
        }
        return true
    }

    private suspend fun readLocation(): Boolean {
        val policy = policy ?: return false
        try {
            val f = (locationJob ?: requestLocation(policy)).await()
            locationJob = null
            fix = f
            if (f.accuracyM > policy.maxAccuracyM) {
                fail(Step.location, "location_accuracy_low", L("flow.error.accuracy", f.accuracyM.roundToInt(), policy.maxAccuracyM.toInt()))
                return false
            }
            return true
        } catch (e: LocationError) {
            when (e.kind) {
                LocationError.Kind.permissionDenied -> fail(Step.location, "location_denied", e.message, retry = false, settings = true)
                LocationError.Kind.servicesDisabled -> fail(Step.location, "location_disabled", e.message)
                LocationError.Kind.unavailable -> fail(Step.location, "location_unavailable", e.message)
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            fail(Step.location, "location_unavailable", LocationError(LocationError.Kind.unavailable).message)
        }
        return false
    }

    private fun checkOffice(): Boolean {
        val fix = fix ?: return false
        val offices = session.context?.offices ?: return false
        Geofence.matchingOffice(fix, offices)?.let { (o, d) ->
            office = o
            distance = d
            return true
        }
        val n = Geofence.nearest(fix, offices)
        if (n != null) {
            distance = n.second
            if (!enforcesGeofence) {
                // DEMO: record against the nearest office wherever the employee is (the API build enforces the geofence).
                office = n.first
                return true
            }
            fail(Step.office, "outside_geofence", L("flow.error.outside", n.first.name, n.second.roundToInt(), n.first.radiusM.toInt()))
        } else {
            fail(Step.office, "no_office_assigned", retry = false)
        }
        return false
    }

    /** Called by the camera view with an in-memory JPEG (never saved): location → office → face → submit. */
    fun faceCaptured(jpeg: ByteArray) {
        val action = action ?: return
        val sessionJob = faceSessionJob ?: return
        stage = Stage.Running
        scope.launch {
            if (Step.location in visibleSteps) {
                states[Step.location] = StepState.running
                if (!readLocation() || !isActive(action)) return@launch
                states[Step.location] = StepState.done
                states[Step.office] = StepState.running
                if (!checkOffice()) return@launch
                states[Step.office] = StepState.done
            }
            states[Step.face] = StepState.running
            try {
                val faceSession = sessionJob.await()
                val r = faces.verify(faceSession.id, jpeg)
                if (!isActive(action)) return@launch
                val id = r.verificationId
                if (!r.isVerified || id == null) {
                    fail(Step.face, if (r.result == "liveness_failed") "liveness_failed" else "face_verification_failed")
                    return@launch
                }
                faceVerificationId = id
                states[Step.face] = StepState.done
                run(Step.submit)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (isActive(action)) failFromServer(Step.face, e)
            }
        }
    }

    /** Camera could not be used (unavailable / permission denied); "cancel" just closes the flow. */
    fun faceUnavailable(code: String) {
        if (code == "face_cancelled") { reset(); return }
        fail(Step.face, code, retry = code != "camera_unavailable", settings = code == "camera_denied")
    }

    private suspend fun submit(action: AttendanceAction): Boolean {
        val event = AttendanceEventRequest(
            type = action.eventKind,
            officeId = if (action.isBoundary) office?.id else null,
            location = if (action.isBoundary) fix else null,
            faceVerificationId = if (action.isBoundary) faceVerificationId else null,
            clientEventId = clientEventId)
        return try {
            attendance.submit(event, action)
            states[Step.submit] = StepState.done
            if (action.isBoundary && isActive(action)) {
                // Done: close the screen. The store has already announced "Ish boshlandi: HH:MM" and the timer runs.
                Haptics.success()
                reset()
            }
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            failFromServer(Step.submit, e)
            false
        }
    }

    /** Maps a server rejection to the step it belongs to. */
    private fun failFromServer(step: Step, error: Throwable) {
        when (val code = error.apiCode ?: "unknown") {
            "outside_geofence", "office_disabled" -> fail(Step.office, code)
            "location_accuracy_low", "location_required" -> fail(Step.location, code)
            "face_verification_required", "face_verification_failed", "liveness_failed", "verification_expired" -> fail(Step.face, code)
            "face_not_enrolled" -> fail(Step.face, code, retry = false, enrollment = true)
            "policy_changed" -> {
                fail(step, code)
                scope.launch { session.loadContext() }
            }
            "already_checked_in", "already_checked_out", "not_checked_in", "duplicate_event" -> {
                fail(step, code, retry = false)
                scope.launch { attendance.load(force = true) }
            }
            "session_expired", "account_suspended", "account_inactive", "company_suspended" -> fail(step, code, retry = false)
            else -> fail(step, code, error.userMessage, retry = (error as? APIError)?.isTransient ?: true)
        }
    }

    // MARK: Manual review

    suspend fun requestReview(comment: String) {
        val action = action ?: return
        val f = (stage as? Stage.Failed)?.failure ?: return
        try {
            attendance.requestReview(AttendanceReviewRequest(
                type = action.eventKind, failureCode = f.code, comment = comment.trimmed,
                officeId = office?.id, location = fix, clientEventId = UUID.randomUUID().toString().uppercase()))
            reviewSent = true
            Haptics.success()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            attendance.toastError(e.userMessage)
        }
    }
}
