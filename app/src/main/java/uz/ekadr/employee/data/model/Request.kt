package uz.ekadr.employee.data.model

import kotlinx.serialization.Serializable
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.util.EKDate
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.isSameDay
import uz.ekadr.employee.core.util.startOfDay
import java.time.Instant
import java.util.UUID

@Serializable
enum class RequestType {
    leave, sickLeave, timeOff, shiftChange, personalData, certificate, businessTrip, other;

    val id: String get() = name
    val title: String get() = L("request.type.$name")
    val subtitle: String get() = L("request.type.$name.hint")

    val tone: BadgeTone
        get() = when (this) {
            leave, businessTrip -> BadgeTone.teal
            sickLeave -> BadgeTone.error
            timeOff, shiftChange -> BadgeTone.warning
            personalData, certificate -> BadgeTone.info
            other -> BadgeTone.neutral
        }
}

@Serializable
enum class RequestStatus {
    submitted, inReview, approved, rejected, cancelled;

    val title: String get() = L("request.status.$name")

    val tone: BadgeTone
        get() = when (this) {
            submitted -> BadgeTone.info
            inReview -> BadgeTone.warning
            approved -> BadgeTone.success
            rejected -> BadgeTone.error
            cancelled -> BadgeTone.neutral
        }

    /** Request still awaiting a decision (can be cancelled by the employee). */
    val isActive: Boolean get() = this == submitted || this == inReview
}

@Serializable
data class RequestEvent(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val status: RequestStatus,
    val date: EKDate,
    val actor: String,
    val comment: String? = null,
)

@Serializable
data class Attachment(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val fileName: String,
    val sizeBytes: Long,
) {
    val extension: String get() = fileName.substringAfterLast('.', "").lowercase()
}

@Serializable
enum class LeaveType {
    annual, unpaid, study, family;

    val id: String get() = name
    val title: String get() = L("leave.type.$name")
    /** Only annual leave is deducted from the yearly balance. */
    val deductsBalance: Boolean get() = this == annual
    val requiresReason: Boolean get() = this != annual
}

@Serializable
enum class PersonalDataField {
    lastName, phone, email, address, passport, maritalStatus, bankCard;

    val title: String get() = L("personalField.$name")
}

@Serializable
enum class CertificateKind {
    employment, salary, workbook, visa;

    val title: String get() = L("certificate.$name")
}

@Serializable
enum class ShiftOption {
    morning, day, evening;

    val title: String get() = L("shift.option.$name")
}

@Serializable
enum class TransportKind {
    plane, train, car, bus;

    val title: String get() = L("transport.$name")
}

@Serializable
data class EmployeeRequest(
    val id: String,
    val type: RequestType,
    val createdAt: EKDate,
    val status: RequestStatus,
    val history: List<RequestEvent> = emptyList(),
    val startDate: EKDate? = null,
    val endDate: EKDate? = null,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val leaveType: LeaveType? = null,
    val subject: String? = null,
    val destination: String? = null,
    val dataField: PersonalDataField? = null,
    val newValue: String? = null,
    val certificateKind: CertificateKind? = null,
    val copies: Int? = null,
    val shiftOption: ShiftOption? = null,
    val colleague: String? = null,
    val transport: TransportKind? = null,
    val reason: String = "",
    val attachments: List<Attachment> = emptyList(),
    /** Working days covered (leave, sick leave, business trip). */
    val workDays: Int? = null,
) {
    val title: String
        get() = when (type) {
            RequestType.leave -> leaveType?.title ?: type.title
            RequestType.other -> if (!subject.isNullOrEmpty()) subject else type.title
            else -> type.title
        }

    /** One-line summary shown in lists. */
    val summary: String
        get() = when (type) {
            RequestType.leave, RequestType.sickLeave, RequestType.businessTrip -> {
                val s = startDate
                val e = endDate
                if (s == null || e == null) reason
                else {
                    val range = if (s.isSameDay(e)) EKFormat.shortDate(s) else "${EKFormat.shortDate(s)} – ${EKFormat.shortDate(e)}"
                    workDays?.let { "$range · ${LPlural("unit.workday", it)}" } ?: range
                }
            }
            RequestType.timeOff -> startDate?.let { s ->
                val t = listOfNotNull(startMinute, endMinute).joinToString(" – ") { EKFormat.clock(it) }
                "${EKFormat.shortDate(s)} · $t"
            } ?: reason
            RequestType.shiftChange -> startDate?.let { "${EKFormat.shortDate(it)} · ${shiftOption?.title ?: ""}" } ?: reason
            RequestType.personalData -> dataField?.title ?: reason
            RequestType.certificate -> certificateKind?.title ?: reason
            RequestType.other -> reason
        }

    val lastUpdate: Instant get() = history.lastOrNull()?.date ?: createdAt

    fun covers(date: Instant): Boolean {
        val s = startDate ?: return false
        val e = endDate ?: return false
        return date.startOfDay >= s.startOfDay && date.startOfDay <= e.startOfDay
    }
}

/** Values entered in a request form before submission. */
@Serializable
data class RequestDraft(
    val type: RequestType,
    val startDate: EKDate? = null,
    val endDate: EKDate? = null,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val leaveType: LeaveType? = null,
    val subject: String? = null,
    val destination: String? = null,
    val dataField: PersonalDataField? = null,
    val newValue: String? = null,
    val certificateKind: CertificateKind? = null,
    val copies: Int? = null,
    val shiftOption: ShiftOption? = null,
    val colleague: String? = null,
    val transport: TransportKind? = null,
    val reason: String = "",
    val attachments: List<Attachment> = emptyList(),
    val workDays: Int? = null,
)

data class LeaveBalance(
    /** Total yearly entitlement. */
    val annualEntitlement: Int,
    /** Approved annual-leave working days in the current year. */
    val used: Int,
    /** Annual-leave working days in requests awaiting a decision. */
    val pending: Int,
) {
    /** Remaining after approved leave (what HR shows as "qoldiq"). */
    val remaining: Int get() = maxOf(0, annualEntitlement - used)
    /** What can still be requested now (remaining minus pending requests). */
    val available: Int get() = maxOf(0, remaining - pending)
}
