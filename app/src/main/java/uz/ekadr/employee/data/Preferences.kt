package uz.ekadr.employee.data

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import uz.ekadr.employee.core.l10n.AppLanguage
import uz.ekadr.employee.core.l10n.Localizer
import uz.ekadr.employee.data.model.NotificationPreferences
import uz.ekadr.employee.data.model.ThemePreference

/** Local user preferences (SharedPreferences). Survive restarts; cleared only by "Reset demo". */
class Preferences(private val defaults: SharedPreferences) {
    private val json = Json { ignoreUnknownKeys = true }

    private var _language by mutableStateOf(AppLanguage.entries.firstOrNull { it.name == defaults.getString("language", "") } ?: AppLanguage.uz)
    var language: AppLanguage
        get() = _language
        set(v) { Localizer.setLanguage(v); _language = v; defaults.edit().putString("language", v.name).apply() }

    private var _theme by mutableStateOf(ThemePreference.entries.firstOrNull { it.name == defaults.getString("theme", "") } ?: ThemePreference.system)
    var theme: ThemePreference
        get() = _theme
        set(v) { _theme = v; defaults.edit().putString("theme", v.name).apply() }

    private var _biometricEnabled by mutableStateOf(defaults.getBoolean("biometricEnabled", false))
    var biometricEnabled: Boolean
        get() = _biometricEnabled
        set(v) { _biometricEnabled = v; defaults.edit().putBoolean("biometricEnabled", v).apply() }

    private var _rememberSession by mutableStateOf(defaults.getBoolean("rememberSession", true))
    var rememberSession: Boolean
        get() = _rememberSession
        set(v) { _rememberSession = v; defaults.edit().putBoolean("rememberSession", v).apply() }

    private var _hasSeenOnboarding by mutableStateOf(defaults.getBoolean("hasSeenOnboarding", false))
    var hasSeenOnboarding: Boolean
        get() = _hasSeenOnboarding
        set(v) { _hasSeenOnboarding = v; defaults.edit().putBoolean("hasSeenOnboarding", v).apply() }

    private var _isLoggedIn by mutableStateOf(defaults.getBoolean("isLoggedIn", false))
    var isLoggedIn: Boolean
        get() = _isLoggedIn
        set(v) { _isLoggedIn = v; defaults.edit().putBoolean("isLoggedIn", v).apply() }

    private var _lastIdentifier by mutableStateOf(defaults.getString("lastIdentifier", "") ?: "")
    var lastIdentifier: String
        get() = _lastIdentifier
        set(v) { _lastIdentifier = v; defaults.edit().putString("lastIdentifier", v).apply() }

    private var _hideSalary by mutableStateOf(defaults.getBoolean("hideSalary", true))
    var hideSalary: Boolean
        get() = _hideSalary
        set(v) { _hideSalary = v; defaults.edit().putBoolean("hideSalary", v).apply() }

    private var _simulateNetworkErrors by mutableStateOf(defaults.getBoolean("simulateNetworkErrors", false))
    var simulateNetworkErrors: Boolean
        get() = _simulateNetworkErrors
        set(v) { _simulateNetworkErrors = v; defaults.edit().putBoolean("simulateNetworkErrors", v).apply() }

    private var _notifications by mutableStateOf(
        defaults.getString("notificationPrefs", null)?.let { runCatching { json.decodeFromString(NotificationPreferences.serializer(), it) }.getOrNull() }
            ?: NotificationPreferences()
    )
    var notifications: NotificationPreferences
        get() = _notifications
        set(v) { _notifications = v; defaults.edit().putString("notificationPrefs", json.encodeToString(NotificationPreferences.serializer(), v)).apply() }

    init {
        Localizer.setLanguage(_language)
    }

    fun resetAll() {
        val e = defaults.edit()
        listOf("language", "theme", "biometricEnabled", "rememberSession", "hasSeenOnboarding", "isLoggedIn",
            "lastIdentifier", "hideSalary", "simulateNetworkErrors", "notificationPrefs").forEach { e.remove(it) }
        e.apply()
        language = AppLanguage.uz
        theme = ThemePreference.system
        biometricEnabled = false
        rememberSession = true
        hasSeenOnboarding = false
        isLoggedIn = false
        lastIdentifier = ""
        hideSalary = true
        simulateNetworkErrors = false
        notifications = NotificationPreferences()
    }
}
