package uz.ekadr.employee.app

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.ekadr.employee.BuildConfig
import uz.ekadr.employee.core.components.ToastCenter
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.config.DataSourceMode
import uz.ekadr.employee.core.location.LocationService
import uz.ekadr.employee.core.navigation.AppTab
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.navigation.Router
import uz.ekadr.employee.core.network.APIClient
import uz.ekadr.employee.core.security.SecureStore
import uz.ekadr.employee.core.security.TokenStore
import uz.ekadr.employee.data.Preferences
import uz.ekadr.employee.data.api.*
import uz.ekadr.employee.data.mock.*
import uz.ekadr.employee.data.model.AttendancePolicy
import uz.ekadr.employee.data.model.DeepLink
import uz.ekadr.employee.data.model.RequestType
import uz.ekadr.employee.data.repo.*
import uz.ekadr.employee.feature.attendance.AttendanceFlow
import uz.ekadr.employee.feature.attendance.AttendanceStore
import uz.ekadr.employee.feature.auth.SessionStore
import uz.ekadr.employee.feature.notifications.*
import uz.ekadr.employee.feature.requests.RequestsStore
import uz.ekadr.employee.feature.requests.ScheduleStore

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/**
 * Composition root: builds the repositories for the configured data source (`AppConfig.mode`)
 * and wires the stores together. `api` mode never touches the demo data source.
 *
 * `launchFlags` (debug builds only, from intent extras) mirror the iOS launch arguments used by UI tests:
 * `EKUITest`, `EKLoggedIn`, `EKDemoPolicyOffice`, `EKDemoMustChangePassword`.
 */
class AppContainer(context: Context, val config: AppConfig, launchFlags: Set<String> = emptySet()) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val defaults = context.getSharedPreferences("ek.defaults", Context.MODE_PRIVATE)
    val preferences: Preferences
    val toasts = ToastCenter(scope)
    val router = Router()
    val secure = SecureStore(context)
    val tokens: TokenStore
    val session: SessionStore
    val attendance: AttendanceStore
    val attendanceFlow: AttendanceFlow
    val requests: RequestsStore
    val schedule: ScheduleStore
    val payroll: PayrollStore
    val documents: DocumentsStore
    val tasks: TasksStore
    val announcements: AnnouncementsStore
    val notifications: NotificationsStore
    val faces: FaceRepository
    private val source: MockDataSource?
    private val api: APIClient?

    /** Deep link received before the user reached the main screen. */
    var pendingLink by mutableStateOf<DeepLink?>(null)
    /** Bumped on demo policy changes so settings re-read `demoPolicy`. */
    var demoRevision by mutableStateOf(0)

    init {
        val isUITest = BuildConfig.DEBUG && "EKUITest" in launchFlags
        if (isUITest) {
            defaults.edit().apply {
                listOf("isLoggedIn", "hasSeenOnboarding", "biometricEnabled", "simulateNetworkErrors", "lastIdentifier", "language", "theme", "hasBiometricSession")
                    .forEach { remove(it) }
            }.commit()
        }
        preferences = Preferences(defaults)
        tokens = TokenStore(secure, defaults)
        if (isUITest || !defaults.getBoolean("ek.installMarker", false)) {
            tokens.clear()
            defaults.edit().putBoolean("ek.installMarker", true).apply()
        }

        val auth: AuthRepository; val employees: EmployeeRepository; val attendanceRepo: AttendanceRepository
        val requestRepo: RequestRepository; val payrollRepo: PayrollRepository; val documentRepo: DocumentRepository
        val taskRepo: TaskRepository; val announcementRepo: AnnouncementRepository; val notificationRepo: NotificationRepository

        when (config.mode) {
            DataSourceMode.demo -> {
                val src = MockDataSource(context)
                source = src
                api = null
                if (isUITest) {
                    src.reset()
                    src.latency = 60..120
                    val wantsOffice = "EKDemoPolicyOffice" in launchFlags
                    src.mutate { it.copy(policy = if (wantsOffice) DemoTenant.defaultPolicy else DemoTenant.relaxedPolicy, mustChangePassword = "EKDemoMustChangePassword" in launchFlags) }
                }
                src.simulateErrors = { preferences.simulateNetworkErrors }
                val face = MockFaceRepository(src)
                auth = MockAuthRepository(src)
                employees = MockEmployeeRepository(src)
                attendanceRepo = MockAttendanceRepository(src, face)
                faces = face
                requestRepo = MockRequestRepository(src)
                payrollRepo = MockPayrollRepository(src)
                documentRepo = MockDocumentRepository(src)
                taskRepo = MockTaskRepository(src)
                announcementRepo = MockAnnouncementRepository(src)
                notificationRepo = MockNotificationRepository(src)
                if (BuildConfig.DEBUG && "EKLoggedIn" in launchFlags) {
                    preferences.hasSeenOnboarding = true
                    preferences.isLoggedIn = true
                    preferences.rememberSession = true
                    preferences.lastIdentifier = "EK-001245"
                    tokens.save("demo-access", "demo-refresh", 3600, persist = true)
                    src.mutate { it.copy(employee = it.employee.copy(profileCompleted = true)) }
                }
            }
            DataSourceMode.api -> {
                source = null
                val client = APIClient(config.apiBaseURL, tokens)
                api = client
                auth = APIAuthRepository(client, DeviceID.value(secure))
                employees = APIEmployeeRepository(client)
                attendanceRepo = APIAttendanceRepository(client)
                faces = APIFaceRepository(client)
                requestRepo = APIRequestRepository(client)
                payrollRepo = APIPayrollRepository(client)
                documentRepo = APIDocumentRepository(client)
                taskRepo = APITaskRepository(client)
                announcementRepo = APIAnnouncementRepository(client)
                notificationRepo = APINotificationRepository(client)
            }
        }

        notifications = NotificationsStore(notificationRepo, toasts, scope)
        session = SessionStore(auth, employees, tokens, preferences, config, scope)
        attendance = AttendanceStore(attendanceRepo, toasts) { notifications.refreshSilently() }
        attendanceFlow = AttendanceFlow(session, attendance, faces, LocationService(context), scope,
            enforcesGeofence = !config.isDemo)
        requests = RequestsStore(requestRepo, toasts) { notifications.refreshSilently() }
        schedule = ScheduleStore(attendance, requests)
        payroll = PayrollStore(payrollRepo, preferences)
        documents = DocumentsStore(documentRepo, toasts)
        tasks = TasksStore(taskRepo, toasts)
        announcements = AnnouncementsStore(announcementRepo, toasts)

        session.onSignOut = { clearUserData() }
        api?.onSessionExpired = { scope.launch { session.handleSessionExpired() } }
    }

    /** Forget everything loaded for the previous employee (logout / session expiry). */
    fun clearUserData() {
        attendance.clear()
        attendanceFlow.reset()
        requests.clear()
        payroll.clear()
        documents.clear()
        tasks.clear()
        announcements.clear()
        notifications.clear()
        router.reset()
    }

    /** Settings → Demo: switch the demo company's attendance policy (what HR would set in the Web Admin). */
    fun setDemoPolicy(requireLocation: Boolean? = null, requireFace: Boolean? = null) {
        val src = source ?: return
        src.mutate { db ->
            var p = db.policy ?: DemoTenant.defaultPolicy
            requireLocation?.let { p = p.copy(requireLocation = it) }
            requireFace?.let { p = p.copy(requireFace = it) }
            db.copy(policy = p)
        }
        demoRevision++
        scope.launch { session.loadContext() }
    }

    val demoPolicy: AttendancePolicy? get() = source?.let { it.db.policy ?: DemoTenant.defaultPolicy }

    /** Loads everything the home screen needs. */
    suspend fun loadAll(force: Boolean = false) = coroutineScope {
        listOf(
            async { attendance.load(force) }, async { requests.load(force) }, async { notifications.load(force) },
            async { tasks.load(force) }, async { announcements.load(force) }, async { documents.load(force) },
            async { payroll.load(force) },
        ).awaitAll()
        Unit
    }

    /** Settings → Demo → Reset: restores the original demo dataset and preferences. */
    fun resetDemo() {
        val src = source ?: return
        src.reset()
        preferences.resetAll()
        attendance.state = uz.ekadr.employee.feature.auth.LoadState.Idle
        requests.state = uz.ekadr.employee.feature.auth.LoadState.Idle
        payroll.state = uz.ekadr.employee.feature.auth.LoadState.Idle
        payroll.isRevealed = false
        documents.state = uz.ekadr.employee.feature.auth.LoadState.Idle
        tasks.state = uz.ekadr.employee.feature.auth.LoadState.Idle
        announcements.state = uz.ekadr.employee.feature.auth.LoadState.Idle
        notifications.state = uz.ekadr.employee.feature.auth.LoadState.Idle
        router.reset()
        demoRevision++
        session.reloadAfterReset()
    }

    fun handle(uri: Uri) {
        if (uri.scheme != "ekadr") return
        if (BuildConfig.DEBUG && uri.host == "debug") { handleDebug(uri); return }
        if (uri.host == "tab") {
            val name = uri.pathSegments.firstOrNull()
            AppTab.entries.firstOrNull { it.name == name }?.let { router.selectedTab = it }
            return
        }
        val link = DeepLink.parse(uri) ?: return
        if (session.phase == SessionStore.Phase.main) router.open(link) else pendingLink = link
    }

    fun consumePendingLink() {
        val link = pendingLink ?: return
        pendingLink = null
        router.open(link)
    }

    /** `ekadr://debug/<screen>` — opens any screen directly (debug builds, emulator inspection). */
    private fun handleDebug(uri: Uri) {
        val name = uri.pathSegments.firstOrNull() ?: ""
        val map: Map<String, Route> = mapOf(
            "history" to Route.AttendanceHistory, "schedule" to Route.Schedule, "leave" to Route.Leave, "leaveForm" to Route.LeaveForm,
            "payroll" to Route.Payroll, "documents" to Route.Documents(null), "tasks" to Route.Tasks, "announcements" to Route.Announcements,
            "notifications" to Route.Notifications, "personal" to Route.PersonalInfo, "work" to Route.WorkInfo, "contact" to Route.ContactInfo,
            "hr" to Route.HRContact, "settings" to Route.Settings, "language" to Route.Language, "notificationSettings" to Route.NotificationSettings,
            "appearance" to Route.Appearance, "security" to Route.Security, "password" to Route.ChangePassword, "privacy" to Route.Privacy,
            "about" to Route.About, "face" to Route.FaceVerification,
        )
        when {
            name == "reset" -> router.popToRoot()
            name.startsWith("tab-") -> AppTab.entries.firstOrNull { "tab-${it.name}" == name }?.let { router.select(it) }
            name.startsWith("form-") -> RequestType.entries.firstOrNull { it.name == name.removePrefix("form-") }?.let { router.push(Route.RequestForm(it)) }
            else -> map[name]?.let { router.push(it) }
        }
    }
}
