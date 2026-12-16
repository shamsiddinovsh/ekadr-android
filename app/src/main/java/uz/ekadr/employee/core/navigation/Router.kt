package uz.ekadr.employee.core.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uz.ekadr.employee.core.components.EKGlyph
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.data.model.DeepLink
import uz.ekadr.employee.data.model.DocumentCategory
import uz.ekadr.employee.data.model.RequestType
import java.time.Instant

enum class AppTab {
    home, attendance, requests, profile;

    val title: String get() = L("tab.$name")

    val glyph: EKGlyph
        get() = when (this) {
            home -> EKGlyph.home
            attendance -> EKGlyph.clock
            requests -> EKGlyph.document
            profile -> EKGlyph.person
        }
}

/** Every pushable screen in the app. */
sealed class Route {
    data object AttendanceHistory : Route()
    data class AttendanceDetail(val id: String) : Route()
    data object Schedule : Route()
    data class ShiftDetail(val date: Instant) : Route()
    data object Leave : Route()
    data object LeaveForm : Route()
    data class RequestForm(val type: RequestType, val date: Instant? = null) : Route()
    data class RequestDetail(val id: String) : Route()
    data object Payroll : Route()
    data class Payslip(val id: String) : Route()
    data class Documents(val category: DocumentCategory? = null) : Route()
    data class DocumentDetail(val id: String) : Route()
    data object Tasks : Route()
    data class TaskDetail(val id: String) : Route()
    data object Announcements : Route()
    data class AnnouncementDetail(val id: String) : Route()
    data object Notifications : Route()
    data class NotificationDetail(val id: String) : Route()
    data object PersonalInfo : Route()
    data object WorkInfo : Route()
    data object ContactInfo : Route()
    data object HRContact : Route()
    data object Settings : Route()
    data object Language : Route()
    data object NotificationSettings : Route()
    data object Appearance : Route()
    data object Security : Route()
    data object ChangePassword : Route()
    data object Privacy : Route()
    data object About : Route()
    data object FaceVerification : Route()
}

/** Per-tab navigation stacks (iOS `Router`). */
class Router {
    var selectedTab by mutableStateOf(AppTab.home)
    val paths = mutableStateMapOf<AppTab, List<Route>>()

    fun path(tab: AppTab): List<Route> = paths[tab] ?: emptyList()

    fun push(route: Route) {
        paths[selectedTab] = path(selectedTab) + route
    }

    /** Replaces the top screen (e.g. a submitted form with the request detail). */
    fun replaceTop(route: Route) {
        paths[selectedTab] = path(selectedTab).dropLast(1) + route
    }

    fun pop() {
        val p = path(selectedTab)
        if (p.isNotEmpty()) paths[selectedTab] = p.dropLast(1)
    }

    fun popToRoot(tab: AppTab? = null) {
        paths[tab ?: selectedTab] = emptyList()
    }

    fun select(tab: AppTab) {
        if (selectedTab == tab) popToRoot(tab) // re-tapping the active tab returns to its root
        else selectedTab = tab
    }

    fun reset() {
        selectedTab = AppTab.home
        paths.clear()
    }

    /** Navigates to the screen a notification or `ekadr://` URL points to. */
    fun open(link: DeepLink) {
        when (link) {
            DeepLink.Attendance -> { selectedTab = AppTab.attendance; popToRoot(AppTab.attendance) }
            DeepLink.Leave -> push(Route.Leave)
            DeepLink.Schedule -> push(Route.Schedule)
            DeepLink.Payroll -> push(Route.Payroll)
            DeepLink.Documents -> push(Route.Documents(null))
            DeepLink.Tasks -> push(Route.Tasks)
            DeepLink.Announcements -> push(Route.Announcements)
            is DeepLink.Request -> push(Route.RequestDetail(link.id))
            is DeepLink.PayslipLink -> push(Route.Payslip(link.id))
            is DeepLink.Document -> push(Route.DocumentDetail(link.id))
            is DeepLink.Task -> push(Route.TaskDetail(link.id))
            is DeepLink.AnnouncementLink -> push(Route.AnnouncementDetail(link.id))
        }
    }
}
