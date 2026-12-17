package uz.ekadr.employee.core.config

import uz.ekadr.employee.BuildConfig
import java.net.URI

/**
 * Where the app gets its data from.
 *
 * * `demo` — the on-device demo dataset (`MockDataSource`). Since 2026-12-17 the UI shows no "DEMO" label;
 *   nothing is sent to a server and no real company account is verified.
 * * `api` — the eKadr backend (`docs/api/EMPLOYEE_API.md`). No fake results: a missing endpoint is
 *   shown as "not available yet", never as success.
 */
enum class DataSourceMode { demo, api }

/**
 * Build-time environment configuration (`BuildConfig.EK_DATA_SOURCE`, `BuildConfig.EK_API_BASE_URL`).
 * No secrets live here: the app authenticates with the user's own credentials only.
 */
data class AppConfig(val mode: DataSourceMode, val apiBaseURL: String?) {
    val isDemo: Boolean get() = mode == DataSourceMode.demo

    companion object {
        /** The configuration in use (set once at launch by `EKadrApplication`). */
        var shared: AppConfig = AppConfig(DataSourceMode.demo, null)

        /** Debug-only overrides (instrumented tests / adb): `-e EKDataSource api -e EKAPIBaseURL https://…`. */
        fun load(overrideMode: String? = null, overrideURL: String? = null): AppConfig {
            var modeRaw = BuildConfig.EK_DATA_SOURCE.trim()
            var urlRaw = BuildConfig.EK_API_BASE_URL.trim()
            if (BuildConfig.DEBUG) {
                overrideMode?.let { modeRaw = it }
                overrideURL?.let { urlRaw = it }
            }
            val mode = DataSourceMode.entries.firstOrNull { it.name == modeRaw.lowercase() } ?: DataSourceMode.demo
            return AppConfig(mode, validatedURL(urlRaw))
        }

        /** Only HTTPS is accepted (plain HTTP only for a local server in debug builds; 10.0.2.2 = emulator host). */
        fun validatedURL(raw: String): String? {
            if (raw.isEmpty()) return null
            val uri = runCatching { URI(raw) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase() ?: return null
            val host = uri.host ?: return null
            val localHTTP = BuildConfig.DEBUG && scheme == "http" && host in setOf("localhost", "127.0.0.1", "10.0.2.2")
            if (scheme != "https" && !localHTTP) return null
            return if (raw.endsWith("/")) raw else "$raw/"
        }
    }
}
