package uz.ekadr.employee.data.model

import android.net.Uri
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.EKDate
import uz.ekadr.employee.core.util.EKFormat
import java.time.Instant
import java.util.UUID

// MARK: - Payroll

@Serializable
data class SalaryInfo(
    val baseSalary: Double,
    val grade: String,
    val paymentDay: Int,
    val advanceDay: Int,
    val bankName: String,
    val cardMasked: String,
)

@Serializable
enum class PayItemCategory {
    base, allowance, bonus, overtime, tax, pension, union, advance;

    val title: String get() = L("pay.item.$name")
    val isDeduction: Boolean get() = this in setOf(tax, pension, union, advance)
}

@Serializable
data class PayItem(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val category: PayItemCategory,
    val amount: Double,
    val note: String? = null,
)

@Serializable
enum class PayslipStatus {
    paid, processing;

    val title: String get() = L("payslip.status.$name")
    val tone: BadgeTone get() = if (this == paid) BadgeTone.success else BadgeTone.warning
}

@Serializable
data class Payslip(
    val id: String,
    val period: EKDate,
    val items: List<PayItem>,
    val status: PayslipStatus,
    val paidAt: EKDate? = null,
    val workedDays: Int,
    val workingDays: Int,
    val overtimeHours: Int,
) {
    val earnings: List<PayItem> get() = items.filter { !it.category.isDeduction }
    val deductions: List<PayItem> get() = items.filter { it.category.isDeduction }
    val gross: Double get() = earnings.sumOf { it.amount }
    val totalDeductions: Double get() = deductions.sumOf { it.amount }
    val net: Double get() = gross - totalDeductions
    fun total(category: PayItemCategory): Double = items.filter { it.category == category }.sumOf { it.amount }
    val periodTitle: String get() = EKFormat.monthYear(period)
}

// MARK: - Documents

@Serializable
enum class DocumentCategory {
    contract, orders, certificates, internal, personal;

    val id: String get() = name
    val title: String get() = L("document.category.$name")
}

@Serializable
enum class DocumentStatus {
    signed, pendingSignature, active, expired, processing;

    val title: String get() = L("document.status.$name")
    val tone: BadgeTone
        get() = when (this) {
            signed, active -> BadgeTone.success
            pendingSignature -> BadgeTone.warning
            expired -> BadgeTone.neutral
            processing -> BadgeTone.info
        }
}

@Serializable
data class EmployeeDocument(
    val id: String,
    val title: String,
    val number: String,
    val category: DocumentCategory,
    val status: DocumentStatus,
    val issuedAt: EKDate,
    val validUntil: EKDate? = null,
    val issuer: String,
    val pages: Int,
    val sizeBytes: Long,
    val summary: String,
    val isNew: Boolean,
    val acknowledgedAt: EKDate? = null,
)

// MARK: - Tasks

@Serializable
enum class TaskPriority {
    low, medium, high;

    val title: String get() = L("task.priority.$name")
    val tone: BadgeTone
        get() = when (this) {
            low -> BadgeTone.neutral
            medium -> BadgeTone.warning
            high -> BadgeTone.error
        }
    val rank: Int get() = if (this == high) 0 else if (this == medium) 1 else 2
}

@Serializable
enum class TaskStatus {
    todo, inProgress, done;

    val title: String get() = L("task.status.$name")
    val tone: BadgeTone
        get() = when (this) {
            todo -> BadgeTone.neutral
            inProgress -> BadgeTone.info
            done -> BadgeTone.success
        }
}

@Serializable
data class ChecklistItem(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val title: String,
    val isDone: Boolean,
)

@Serializable
data class EmployeeTask(
    val id: String,
    val title: String,
    val details: String,
    val dueDate: EKDate,
    val priority: TaskPriority,
    val status: TaskStatus,
    val assignedBy: String,
    val createdAt: EKDate,
    val checklist: List<ChecklistItem> = emptyList(),
    val completedAt: EKDate? = null,
    /** Document the task refers to (e.g. a policy to acknowledge). */
    val relatedDocumentId: String? = null,
) {
    val isOverdue: Boolean get() = status != TaskStatus.done && dueDate < Instant.now()
    val progress: Double
        get() {
            if (checklist.isEmpty()) return if (status == TaskStatus.done) 1.0 else 0.0
            return checklist.count { it.isDone }.toDouble() / checklist.size
        }
}

// MARK: - Announcements

@Serializable
enum class AnnouncementCategory {
    news, event, policy, celebration;

    val title: String get() = L("announcement.category.$name")
    val tone: BadgeTone
        get() = when (this) {
            news -> BadgeTone.info
            event -> BadgeTone.teal
            policy -> BadgeTone.warning
            celebration -> BadgeTone.success
        }
}

@Serializable
data class Announcement(
    val id: String,
    val title: String,
    val summary: String,
    val body: String,
    val publishedAt: EKDate,
    val category: AnnouncementCategory,
    val author: String,
    val isRead: Boolean,
    val eventDate: EKDate? = null,
    val location: String? = null,
    val isPinned: Boolean,
    /** Employee confirmed attendance for an event. */
    val isAttending: Boolean = false,
)

// MARK: - Notifications

@Serializable
enum class NotificationCategory {
    attendance, requests, payroll, news, tasks, system;

    val title: String get() = L("notification.category.$name")
    val tone: BadgeTone
        get() = when (this) {
            attendance -> BadgeTone.teal
            requests -> BadgeTone.info
            payroll -> BadgeTone.success
            news -> BadgeTone.warning
            tasks -> BadgeTone.info
            system -> BadgeTone.neutral
        }
}

/**
 * In-app destination a notification (or an `ekadr://` URL) points to.
 * JSON shape is the Swift-synthesized enum coding the iOS app and the API use:
 * `{"attendance":{}}`, `{"request":{"_0":"SR-2026-0149"}}`.
 */
@Serializable(with = DeepLinkSerializer::class)
sealed class DeepLink {
    data object Attendance : DeepLink()
    data object Leave : DeepLink()
    data object Schedule : DeepLink()
    data object Payroll : DeepLink()
    data object Documents : DeepLink()
    data object Tasks : DeepLink()
    data object Announcements : DeepLink()
    data class Request(val id: String) : DeepLink()
    data class PayslipLink(val id: String) : DeepLink()
    data class Document(val id: String) : DeepLink()
    data class Task(val id: String) : DeepLink()
    data class AnnouncementLink(val id: String) : DeepLink()

    internal val key: String
        get() = when (this) {
            Attendance -> "attendance"; Leave -> "leave"; Schedule -> "schedule"; Payroll -> "payroll"
            Documents -> "documents"; Tasks -> "tasks"; Announcements -> "announcements"
            is Request -> "request"; is PayslipLink -> "payslip"; is Document -> "document"
            is Task -> "task"; is AnnouncementLink -> "announcement"
        }

    internal val argument: String?
        get() = when (this) {
            is Request -> id; is PayslipLink -> id; is Document -> id; is Task -> id; is AnnouncementLink -> id
            else -> null
        }

    companion object {
        internal fun of(key: String, id: String?): DeepLink? = when (key) {
            "attendance" -> Attendance
            "leave" -> Leave
            "schedule" -> Schedule
            "payroll" -> if (id == null) Payroll else PayslipLink(id)
            "documents" -> if (id == null) Documents else Document(id)
            "tasks" -> if (id == null) Tasks else Task(id)
            "announcements" -> if (id == null) Announcements else AnnouncementLink(id)
            "request" -> id?.let { Request(it) }
            "payslip" -> id?.let { PayslipLink(it) }
            "document" -> id?.let { Document(it) }
            "task" -> id?.let { Task(it) }
            "announcement" -> id?.let { AnnouncementLink(it) }
            else -> null
        }

        /** Parses `ekadr://request/SR-0001`, `ekadr://attendance` … */
        fun parse(uri: Uri): DeepLink? {
            if (uri.scheme != "ekadr") return null
            val host = uri.host ?: ""
            val id = uri.pathSegments.firstOrNull()
            return of(host, id)
        }
    }
}

object DeepLinkSerializer : KSerializer<DeepLink> {
    override val descriptor = buildClassSerialDescriptor("DeepLink")

    override fun serialize(encoder: Encoder, value: DeepLink) {
        val json = encoder as JsonEncoder
        val inner = buildJsonObject { value.argument?.let { put("_0", JsonPrimitive(it)) } }
        json.encodeJsonElement(JsonObject(mapOf(value.key to inner)))
    }

    override fun deserialize(decoder: Decoder): DeepLink {
        val json = decoder as JsonDecoder
        val obj = json.decodeJsonElement().jsonObject
        val (key, inner) = obj.entries.first()
        val id = runCatching { inner.jsonObject["_0"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        return DeepLink.of(key, id) ?: throw IllegalArgumentException("Unknown link $key")
    }
}

@Serializable
data class AppNotification(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val title: String,
    val message: String,
    val date: EKDate,
    val category: NotificationCategory,
    val isRead: Boolean,
    val link: DeepLink? = null,
)

// MARK: - Preferences

@Serializable
enum class ThemePreference {
    system, light, dark;

    val title: String get() = L("theme.$name")
}

@Serializable
data class NotificationPreferences(
    val attendanceReminders: Boolean = true,
    val requestUpdates: Boolean = true,
    val payroll: Boolean = true,
    val news: Boolean = true,
    val tasks: Boolean = true,
    val sound: Boolean = true,
    val reminderMinutes: Int = 10,
)
