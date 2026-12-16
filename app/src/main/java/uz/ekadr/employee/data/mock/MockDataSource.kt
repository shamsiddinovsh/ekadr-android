package uz.ekadr.employee.data.mock

import android.content.Context
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uz.ekadr.employee.BuildConfig
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.EKDate
import uz.ekadr.employee.core.util.year
import uz.ekadr.employee.data.model.Announcement
import uz.ekadr.employee.data.model.AppNotification
import uz.ekadr.employee.data.model.AttendancePolicy
import uz.ekadr.employee.data.model.AttendanceRecord
import uz.ekadr.employee.data.model.Employee
import uz.ekadr.employee.data.model.EmployeeDocument
import uz.ekadr.employee.data.model.EmployeeRequest
import uz.ekadr.employee.data.model.EmployeeTask
import uz.ekadr.employee.data.model.FaceEnrollmentInfo
import uz.ekadr.employee.data.model.Payslip
import uz.ekadr.employee.data.model.SalaryInfo
import uz.ekadr.employee.data.model.ShiftTemplate
import java.io.File
import java.security.MessageDigest
import java.time.Instant

/**
 * Everything the demo "backend" knows. Persisted as one JSON file so demo changes survive app restarts.
 * Replaced by real API calls when a backend becomes available.
 */
@Serializable
data class DemoDatabase(
    val schemaVersion: Int,
    val seededAt: EKDate,
    val employee: Employee,
    val passwordHash: String,
    val avatarJPEG: String? = null,
    val shift: ShiftTemplate,
    val attendance: List<AttendanceRecord>,
    val requests: List<EmployeeRequest>,
    val leaveEntitlement: Int,
    val salary: SalaryInfo,
    val payslips: List<Payslip>,
    val documents: List<EmployeeDocument>,
    val tasks: List<EmployeeTask>,
    val announcements: List<Announcement>,
    val notifications: List<AppNotification>,
    val requestSequence: Int,
    // V2 (optional so V1 demo files keep loading)
    /** Demo company's attendance policy — editable in Settings → Demo to try both setups. */
    val policy: AttendancePolicy? = null,
    val faceEnrollment: FaceEnrollmentInfo? = null,
    /** Demo account must change its password at next sign-in (first-login flow). */
    val mustChangePassword: Boolean? = null,
    val reviewRequests: Int? = null,
) {
    companion object { const val currentSchema = 1 }
}

/** Errors of the demo "backend" (the iOS `RepositoryError`). */
sealed class RepositoryError(private val text: () -> String) : Exception() {
    data object Network : RepositoryError({ L("error.network") })
    data object InvalidCredentials : RepositoryError({ L("error.invalidCredentials") })
    data object NotFound : RepositoryError({ L("error.notFound") })
    data object InvalidOTP : RepositoryError({ L("error.invalidOTP") })
    class Rule(val text2: String) : RepositoryError({ text2 })

    override val message: String get() = text()
}

/** Local, persisted stand-in for the eKadr backend. Only repositories talk to it. */
class MockDataSource(context: Context) {
    private val file: File = File(context.filesDir, "eKadrDemo").apply { mkdirs() }.let { File(it, "demo-db.json") }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    var db: DemoDatabase
        private set

    /** Simulated network latency in milliseconds. */
    var latency: IntRange = 250..650
    /** When true every repository call fails with a network error (Settings → Demo). */
    var simulateErrors: () -> Boolean = { false }

    companion object {
        const val demoPassword = "demo1234"
        const val demoOTP = "123456"

        fun hash(password: String): String =
            MessageDigest.getInstance("SHA-256").digest("ekadr-demo:$password".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    init {
        val stored = runCatching { json.decodeFromString(DemoDatabase.serializer(), file.readText()) }.getOrNull()
        if (stored != null && stored.schemaVersion == DemoDatabase.currentSchema) {
            db = stored
        } else {
            db = MockDataFactory.makeDatabase(Instant.now())
            save()
        }
    }

    fun mutate(change: (DemoDatabase) -> DemoDatabase) {
        db = change(db)
        save()
    }

    fun reset() {
        db = MockDataFactory.makeDatabase(Instant.now())
        save()
    }

    /** Await a realistic delay, then optionally fail — lets the UI show loading and error states. */
    suspend fun simulateNetwork() {
        val ms = if (latency.isEmpty()) 0 else latency.random()
        if (ms > 0) delay(ms.toLong())
        if (simulateErrors()) throw RepositoryError.Network
    }

    fun nextRequestID(): String {
        var id = ""
        mutate { d ->
            val seq = d.requestSequence + 1
            id = String.format(java.util.Locale.US, "SR-%d-%04d", Instant.now().year, seq)
            d.copy(requestSequence = seq)
        }
        return id
    }

    private fun save() {
        try {
            val tmp = File(file.parentFile, "demo-db.json.tmp")
            tmp.writeText(json.encodeToString(DemoDatabase.serializer(), db))
            tmp.renameTo(file)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w("eKadr", "Failed to save demo database: $e")
        }
    }
}
