package uz.ekadr.employee.core.network

import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.Localizer

/**
 * Error returned by the eKadr API (`{"error": {"code", "message", "fields"}}`) or produced by the client.
 * The UI shows [message] — a localized text chosen by `code`; the server `message` is for logs only
 * and is never shown.
 */
class APIError(
    val code: String,
    val status: Int? = null,
    val fields: Map<String, String> = emptyMap(),
    /** Endpoint that does not exist on the server yet (`not_implemented`). */
    val endpoint: String? = null,
) : Exception(code) {

    override val message: String
        get() {
            val key = "apierr.$code"
            return if (Localizer.has(key)) L(key) else L("apierr.unknown")
        }

    val isNotImplemented: Boolean get() = code == "not_implemented"
    /** The request may succeed if simply retried (network / server outage). */
    val isTransient: Boolean get() = code in setOf("offline", "timeout", "server_unavailable")

    override fun equals(other: Any?): Boolean =
        other is APIError && other.code == code && other.status == status && other.fields == fields && other.endpoint == endpoint

    override fun hashCode(): Int = code.hashCode()

    companion object {
        // Client-side codes
        val offline get() = APIError("offline")
        val timeout get() = APIError("timeout")
        val notConfigured get() = APIError("not_configured")
        val sessionExpired get() = APIError("session_expired", status = 401)
        val decoding get() = APIError("decoding")
        fun server(status: Int) = APIError("server_unavailable", status = status)
        fun notImplemented(endpoint: String) = APIError("not_implemented", endpoint = endpoint)
    }
}

/** Machine code of any error thrown by repositories (API or demo). */
val Throwable.apiCode: String? get() = (this as? APIError)?.code

/** User-facing text of any error (the iOS `localizedDescription`). */
val Throwable.userMessage: String get() = message ?: L("apierr.unknown")

/**
 * Codes the app has localized messages for (`apierr.<code>` in the strings files).
 * Kept in one list — the same as iOS `APIErrorCodes.all`.
 */
object APIErrorCodes {
    val all = """
    unknown offline timeout not_configured session_expired decoding server_unavailable not_implemented
    invalid_credentials account_suspended account_locked account_inactive company_suspended company_archived
    forbidden not_found validation_failed rate_limited password_too_weak password_reused invalid_code
    no_attendance_policy already_checked_in already_checked_out not_checked_in break_not_allowed not_on_break
    location_required location_accuracy_low outside_geofence office_disabled policy_changed
    face_not_enrolled face_verification_required face_verification_failed liveness_failed consent_required
    enrollment_session_expired capture_quality_low no_face multiple_faces pose_mismatch verification_expired duplicate_event
    not_employee_account company_pending_verification no_office_assigned face_enrollment_pending
    location_denied location_disabled location_unavailable camera_unavailable camera_denied face_cancelled
    """.trim().split(Regex("\\s+"))
}
