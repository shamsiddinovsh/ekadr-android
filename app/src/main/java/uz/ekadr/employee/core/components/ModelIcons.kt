package uz.ekadr.employee.core.components

import uz.ekadr.employee.data.model.*

// SF Symbol names for model enums (same as iOS); rendered through `EKSymbol` / `SFIcon`.

val AttendanceStatus.icon: String
    get() = when (this) {
        AttendanceStatus.present -> "checkmark.circle.fill"
        AttendanceStatus.late -> "clock.badge.exclamationmark.fill"
        AttendanceStatus.absent -> "xmark.circle.fill"
        AttendanceStatus.onLeave -> "beach.umbrella.fill"
        AttendanceStatus.sick -> "cross.case.fill"
        AttendanceStatus.holiday -> "star.circle.fill"
    }

val PayItemCategory.icon: String
    get() = when (this) {
        PayItemCategory.base -> "banknote.fill"
        PayItemCategory.allowance -> "plus.circle.fill"
        PayItemCategory.bonus -> "gift.fill"
        PayItemCategory.overtime -> "clock.badge.checkmark.fill"
        PayItemCategory.tax -> "building.columns.fill"
        PayItemCategory.pension -> "shield.lefthalf.filled"
        PayItemCategory.union -> "person.3.fill"
        PayItemCategory.advance -> "arrow.uturn.backward.circle.fill"
    }

val DocumentCategory.icon: String
    get() = when (this) {
        DocumentCategory.contract -> "signature"
        DocumentCategory.orders -> "doc.plaintext.fill"
        DocumentCategory.certificates -> "checkmark.seal.fill"
        DocumentCategory.internal -> "building.2.fill"
        DocumentCategory.personal -> "person.crop.rectangle.fill"
    }

val AnnouncementCategory.icon: String
    get() = when (this) {
        AnnouncementCategory.news -> "megaphone.fill"
        AnnouncementCategory.event -> "calendar.badge.clock"
        AnnouncementCategory.policy -> "doc.text.fill"
        AnnouncementCategory.celebration -> "party.popper.fill"
    }

val NotificationCategory.icon: String
    get() = when (this) {
        NotificationCategory.attendance -> "clock.fill"
        NotificationCategory.requests -> "doc.text.fill"
        NotificationCategory.payroll -> "creditcard.fill"
        NotificationCategory.news -> "megaphone.fill"
        NotificationCategory.tasks -> "checklist"
        NotificationCategory.system -> "gearshape.fill"
    }

val ThemePreference.icon: String
    get() = when (this) {
        ThemePreference.system -> "circle.lefthalf.filled"
        ThemePreference.light -> "sun.max.fill"
        ThemePreference.dark -> "moon.fill"
    }

val RequestType.icon: String
    get() = when (this) {
        RequestType.leave -> "beach.umbrella.fill"
        RequestType.sickLeave -> "cross.case.fill"
        RequestType.timeOff -> "clock.arrow.circlepath"
        RequestType.shiftChange -> "arrow.left.arrow.right"
        RequestType.personalData -> "person.text.rectangle.fill"
        RequestType.certificate -> "doc.badge.ellipsis"
        RequestType.businessTrip -> "airplane"
        RequestType.other -> "square.and.pencil"
    }

/** Soft linear glyph (app icon family) for lists and forms. */
val RequestType.glyph: EKGlyph
    get() = when (this) {
        RequestType.leave -> EKGlyph.umbrella
        RequestType.sickLeave -> EKGlyph.medicalCase
        RequestType.timeOff -> EKGlyph.timeBack
        RequestType.shiftChange -> EKGlyph.swap
        RequestType.personalData -> EKGlyph.idCard
        RequestType.certificate -> EKGlyph.certificate
        RequestType.businessTrip -> EKGlyph.suitcase
        RequestType.other -> EKGlyph.edit
    }

val RequestStatus.icon: String
    get() = when (this) {
        RequestStatus.submitted -> "paperplane.fill"
        RequestStatus.inReview -> "hourglass"
        RequestStatus.approved -> "checkmark.seal.fill"
        RequestStatus.rejected -> "xmark.octagon.fill"
        RequestStatus.cancelled -> "slash.circle.fill"
    }

val Attachment.icon: String
    get() = when (fileName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "doc.richtext.fill"
        "jpg", "jpeg", "png", "heic" -> "photo.fill"
        "doc", "docx" -> "doc.text.fill"
        else -> "doc.fill"
    }

val LeaveType.icon: String
    get() = when (this) {
        LeaveType.annual -> "beach.umbrella.fill"
        LeaveType.unpaid -> "calendar.badge.minus"
        LeaveType.study -> "graduationcap.fill"
        LeaveType.family -> "figure.2.and.child.holdinghands"
    }
