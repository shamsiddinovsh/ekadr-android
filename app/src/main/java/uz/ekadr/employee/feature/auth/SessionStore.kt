package uz.ekadr.employee.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.network.APIError
import uz.ekadr.employee.core.network.apiCode
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.security.TokenStore
import uz.ekadr.employee.core.util.Biometrics
import uz.ekadr.employee.core.util.trimmed
import uz.ekadr.employee.data.Preferences
import uz.ekadr.employee.data.model.Employee
import uz.ekadr.employee.data.model.EmployeeContext
import uz.ekadr.employee.data.model.FaceEnrollmentInfo
import uz.ekadr.employee.data.repo.AuthRepository
import uz.ekadr.employee.data.repo.EmployeeRepository

/** Loading state of a store (the iOS `LoadState`). */
sealed class LoadState {
    data object Idle : LoadState()
    data object Loading : LoadState()
    data object Loaded : LoadState()
    data class Failed(val message: String) : LoadState()

    val isLoading: Boolean get() = this == Loading
    val errorMessage: String? get() = (this as? Failed)?.message
}

/** Error carrying an already localized message. */
class MessageError(override val message: String) : Exception(message)

/**
 * Authentication / app-phase state machine and the signed-in employee's context.
 *
 * After every login or session restore the app loads `GET me` (company, offices, attendance policy,
 * permissions, face enrollment) and routes: forced password change → profile completion →
 * face enrollment setup (when the policy requires it) → main.
 */
class SessionStore(
    private val auth: AuthRepository,
    private val employees: EmployeeRepository,
    private val tokens: TokenStore,
    val preferences: Preferences,
    val config: AppConfig,
    private val scope: CoroutineScope,
) {
    enum class Phase {
        splash, onboarding, login, passwordChange, profileCompletion, faceSetup, biometricSetup, main,
        /** Signed in, but the employee context could not be loaded (offline / server down). */
        contextUnavailable,
    }

    var phase by mutableStateOf(Phase.splash)
    var context by mutableStateOf<EmployeeContext?>(null)
        private set
    val employee: Employee? get() = context?.employee
    var avatar by mutableStateOf<ByteArray?>(null)
        private set
    var profileState by mutableStateOf<LoadState>(LoadState.Idle)
    /** Why the user is back on the login screen (session expired, account suspended …). */
    var loginNotice by mutableStateOf<String?>(null)
    /** "Keyinroq" on the face setup screen — asked again on the next launch / attendance action. */
    var faceSetupDeferred by mutableStateOf(false)
        private set
    private var mustChangePassword = false

    /** Clears per-user data in other stores (logout / account switch). */
    var onSignOut: (() -> Unit)? = null

    init {
        tokens.biometricBackup = preferences.biometricEnabled
    }

    // MARK: Startup

    /**
     * Decides the first screen after the splash. `preload` runs before a signed-in user lands in the app
     * (so Home opens with data), and the splash stays at least `minimumDuration` seconds for its animation.
     */
    suspend fun bootstrap(preload: (suspend () -> Unit)? = null, minimumDuration: Double = 0.0) {
        val started = System.currentTimeMillis()
        val next = startPhase(preload)
        val remaining = (minimumDuration * 1000).toLong() - (System.currentTimeMillis() - started)
        if (remaining > 0) delay(remaining)
        phase = next
    }

    private suspend fun startPhase(preload: (suspend () -> Unit)?): Phase {
        avatar = employees.avatar()
        if (!preferences.hasSeenOnboarding) return Phase.onboarding
        if (!preferences.rememberSession || !tokens.restore()) {
            preferences.isLoggedIn = false
            return Phase.login
        }
        return enterApp(preload)
    }

    /** Loads the employee context and picks the next phase. */
    private suspend fun enterApp(preload: (suspend () -> Unit)? = null): Phase {
        loadContext()
        if (context == null) {
            if (tokens.hasSession && profileState.errorMessage != null && !isAccountProblem) return Phase.contextUnavailable
            return Phase.login
        }
        val next = nextPhase()
        if (next == Phase.main) preload?.invoke()
        return next
    }

    private var lastErrorCode: String? = null
    private val isAccountProblem: Boolean
        get() = (lastErrorCode ?: "") in setOf("session_expired", "account_suspended", "account_inactive", "account_locked",
            "company_suspended", "company_archived", "not_employee_account", "company_pending_verification", "forbidden")

    /** Next step for a signed-in employee with a loaded context. */
    fun nextPhase(): Phase {
        val ctx = context ?: return Phase.login
        if (mustChangePassword || ctx.mustChangePassword == true) return Phase.passwordChange
        if (!ctx.employee.profileCompleted) return Phase.profileCompletion
        if (needsFaceEnrollment && !faceSetupDeferred) return Phase.faceSetup
        return Phase.main
    }

    /** The attendance policy requires face verification and the employee is not enrolled. */
    val needsFaceEnrollment: Boolean
        get() {
            val ctx = context ?: return false
            if (ctx.attendancePolicy?.requireFace != true) return false
            return ctx.faceEnrollment.state.needsEnrollment
        }

    suspend fun retryContext() {
        phase = enterApp()
    }

    fun finishOnboarding() {
        preferences.hasSeenOnboarding = true
        phase = Phase.login
    }

    // MARK: Auth

    suspend fun login(identifier: String, password: String, remember: Boolean) {
        loginNotice = null
        val s = auth.login(identifier, password)
        // The employee app is for company employees linked to an employee record only.
        if (s.user.scope != "company" || s.user.employeeId == null) throw APIError("not_employee_account", 403)
        tokens.save(s.accessToken, s.refreshToken, s.expiresIn, persist = remember)
        mustChangePassword = s.user.mustChangePassword
        preferences.isLoggedIn = true
        preferences.rememberSession = remember
        preferences.lastIdentifier = identifier.trimmed
        faceSetupDeferred = false
        avatar = employees.avatar()
        val next = enterApp()
        if (next == Phase.login) {
            val message = profileState.errorMessage
            tokens.clear()
            preferences.isLoggedIn = false
            val code = lastErrorCode ?: "unknown"
            if (message != null && code == "unknown") throw MessageError(message)
            throw APIError(code)
        }
        phase = next
    }

    /** Quick login with biometrics: unlocks the session stored under the biometric Keystore key. */
    suspend fun biometricLogin(): Boolean {
        val cipher = tokens.biometricCipher() ?: return false
        val unlocked = Biometrics.unlock(cipher, L("biometric.reason.login")) ?: return false
        if (!tokens.restoreWithBiometrics(unlocked)) return false
        preferences.isLoggedIn = true
        phase = enterApp()
        return phase != Phase.login
    }

    val canUseBiometricLogin: Boolean
        get() = preferences.biometricEnabled && Biometrics.isAvailable && tokens.hasBiometricSession

    fun setRememberSession(remember: Boolean) {
        preferences.rememberSession = remember
        tokens.setPersist(remember)
    }

    fun setBiometricLogin(enabled: Boolean) {
        preferences.biometricEnabled = enabled
        tokens.biometricBackup = enabled
    }

    /** Ends the session: revokes the refresh token on the server, then forgets everything locally. */
    fun logout(notice: String? = null) {
        scope.launch {
            auth.logout()
            finishSignOut(notice)
        }
    }

    /** Server says the session is no longer valid (refresh failed / revoked / account blocked). */
    fun handleSessionExpired() {
        if (phase == Phase.login || phase == Phase.onboarding) return
        finishSignOut(L("apierr.session_expired"))
    }

    private fun finishSignOut(notice: String?) {
        tokens.clear()
        preferences.isLoggedIn = false
        context = null
        avatar = null
        mustChangePassword = false
        faceSetupDeferred = false
        profileState = LoadState.Idle
        loginNotice = notice
        onSignOut?.invoke()
        phase = Phase.login
    }

    suspend fun requestPasswordReset(identifier: String): String = auth.requestPasswordReset(identifier)
    suspend fun verifyOTP(code: String) = auth.verifyOTP(code)
    suspend fun resetPassword(password: String) = auth.resetPassword(password)
    suspend fun changePassword(current: String, new: String) = auth.changePassword(current, new)

    /** First-login password change (temporary password from HR). */
    suspend fun completeForcedPasswordChange(current: String, new: String) {
        auth.changePassword(current, new)
        mustChangePassword = false
        loadContext()
        phase = nextPhase()
    }

    // MARK: Context

    suspend fun loadContext() {
        profileState = LoadState.Loading
        try {
            context = employees.fetchContext()
            lastErrorCode = null
            profileState = LoadState.Loaded
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            lastErrorCode = e.apiCode
            profileState = LoadState.Failed(e.userMessage)
        }
    }

    /** Kept for V1 call sites (pull to refresh on profile screens). */
    suspend fun loadProfile() = loadContext()

    suspend fun completeProfile(updated: Employee) {
        val e = employees.completeProfile(updated)
        context = context?.copy(employee = e)
        phase = if (Biometrics.isAvailable && !preferences.biometricEnabled) Phase.biometricSetup else nextPhase()
    }

    suspend fun finishBiometricSetup(enable: Boolean) {
        if (enable) setBiometricLogin(Biometrics.authenticate(L("biometric.reason.enable")))
        phase = nextPhase()
    }

    /** Face enrollment finished (or the employee chose "Keyinroq"). */
    fun finishFaceSetup(deferred: Boolean, enrollment: FaceEnrollmentInfo? = null) {
        if (enrollment != null) context = context?.copy(faceEnrollment = enrollment)
        faceSetupDeferred = deferred
        phase = nextPhase()
    }

    fun updateFaceEnrollment(info: FaceEnrollmentInfo) {
        context = context?.copy(faceEnrollment = info)
    }

    suspend fun updateContactInfo(updated: Employee) {
        val e = employees.updateContactInfo(updated)
        context = context?.copy(employee = e)
    }

    suspend fun updateAvatar(jpeg: ByteArray?) {
        employees.updateAvatar(jpeg)
        avatar = jpeg
    }

    /** Called after "Reset demo data". */
    fun reloadAfterReset() {
        tokens.clear()
        context = null
        avatar = null
        phase = Phase.onboarding
    }
}
