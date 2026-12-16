package uz.ekadr.employee.core.navigation

import androidx.compose.runtime.Composable
import uz.ekadr.employee.data.model.RequestType
import uz.ekadr.employee.feature.announcements.*
import uz.ekadr.employee.feature.attendance.AttendanceDetailView
import uz.ekadr.employee.feature.attendance.AttendanceHistoryView
import uz.ekadr.employee.feature.documents.DocumentDetailView
import uz.ekadr.employee.feature.documents.DocumentsView
import uz.ekadr.employee.feature.face.FaceVerificationSettingsView
import uz.ekadr.employee.feature.leave.LeaveRequestFormView
import uz.ekadr.employee.feature.leave.LeaveView
import uz.ekadr.employee.feature.payroll.PayrollView
import uz.ekadr.employee.feature.payroll.PayslipDetailView
import uz.ekadr.employee.feature.profile.*
import uz.ekadr.employee.feature.requests.RequestDetailView
import uz.ekadr.employee.feature.requests.RequestFormView
import uz.ekadr.employee.feature.schedule.ScheduleView
import uz.ekadr.employee.feature.schedule.ShiftDetailView
import uz.ekadr.employee.feature.tasks.TaskDetailView
import uz.ekadr.employee.feature.tasks.TasksView

/** Maps a `Route` to its screen. Single place for all push navigation. */
@Composable
fun RouteView(route: Route, onBack: () -> Unit) {
    when (route) {
        Route.AttendanceHistory -> AttendanceHistoryView(onBack)
        is Route.AttendanceDetail -> AttendanceDetailView(route.id, onBack)
        Route.Schedule -> ScheduleView(onBack)
        is Route.ShiftDetail -> ShiftDetailView(route.date, onBack)
        Route.Leave -> LeaveView(onBack)
        Route.LeaveForm -> LeaveRequestFormView(onBack)
        // Leave always uses the dedicated form.
        is Route.RequestForm -> if (route.type == RequestType.leave) LeaveRequestFormView(onBack) else RequestFormView(route.type, route.date, onBack)
        is Route.RequestDetail -> RequestDetailView(route.id, onBack)
        Route.Payroll -> PayrollView(onBack)
        is Route.Payslip -> PayslipDetailView(route.id, onBack)
        is Route.Documents -> DocumentsView(route.category, onBack)
        is Route.DocumentDetail -> DocumentDetailView(route.id, onBack)
        Route.Tasks -> TasksView(onBack)
        is Route.TaskDetail -> TaskDetailView(route.id, onBack)
        Route.Announcements -> AnnouncementsView(onBack)
        is Route.AnnouncementDetail -> AnnouncementDetailView(route.id, onBack)
        Route.Notifications -> NotificationsView(onBack)
        is Route.NotificationDetail -> NotificationDetailView(route.id, onBack)
        Route.PersonalInfo -> PersonalInfoView(onBack)
        Route.WorkInfo -> WorkInfoView(onBack)
        Route.ContactInfo -> ContactInfoView(onBack)
        Route.HRContact -> HRContactView(onBack)
        Route.Settings -> SettingsView(onBack)
        Route.Language -> LanguageSettingsView(onBack)
        Route.NotificationSettings -> NotificationSettingsView(onBack)
        Route.Appearance -> AppearanceSettingsView(onBack)
        Route.Security -> SecuritySettingsView(onBack)
        Route.ChangePassword -> ChangePasswordView(onBack)
        Route.Privacy -> PrivacyView(onBack)
        Route.About -> AboutView(onBack)
        Route.FaceVerification -> FaceVerificationSettingsView(onBack)
    }
}
