package uz.ekadr.employee.feature.home

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.navigation.AppTab
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.core.util.minuteOfDay
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.announcements.AnnouncementCard
import uz.ekadr.employee.feature.attendance.AttendanceAction
import uz.ekadr.employee.feature.attendance.AttendanceFlow
import uz.ekadr.employee.feature.attendance.AttendanceStore
import uz.ekadr.employee.feature.auth.LoadState
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeView() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<ConfirmationConfig?>(null) }
    val attendance = c.attendance
    fun waiting(state: LoadState, hasData: Boolean) = !hasData && (state == LoadState.Idle || state == LoadState.Loading)
    val isFirstLoad = waiting(attendance.state, attendance.shift != null) || waiting(c.tasks.state, c.tasks.tasks.isNotEmpty()) ||
        waiting(c.notifications.state, c.notifications.items.isNotEmpty())

    PullToRefreshBox(
        refreshing,
        onRefresh = { scope.launch { refreshing = true; c.loadAll(true); refreshing = false } },
        modifier = Modifier.fillMaxSize().background(EKColor.background),
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = EKSpacing.page).padding(bottom = EKSpacing.xl + LocalBottomBarReserve.current),
        ) {
            Header()
            if (isFirstLoad) {
                HomeSkeleton(Modifier.padding(top = 16.dp))
            } else {
                AttendanceSection(Modifier.padding(top = 16.dp)) { confirmation = it }
                QuickActions(Modifier.padding(top = 14.dp))
                UpcomingTasks(Modifier.padding(top = 20.dp))
                RecentNotifications(Modifier.padding(top = 18.dp))
                PendingRequests(Modifier.padding(top = 18.dp))
                TodaySchedule(Modifier.padding(top = 18.dp))
                AnnouncementsSection(Modifier.padding(top = 18.dp))
            }
        }
    }
    EKConfirmation(confirmation) { confirmation = null }
}

/** Logo mark + employee name, bell and avatar. */
@Composable
private fun Header() {
    val c = LocalContainer.current
    val session = c.session
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BrandLogo(height = 30.dp, showsWordmark = false)
        FitText(
            session.employee?.fullName ?: "—", TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold), EKColor.textPrimary,
            Modifier.weight(1f), minScale = 0.7f,
        )
        IconButton(
            "bell", L("notifications.title"), Modifier.testTag("homeNotifications"), badge = c.notifications.unreadCount,
            background = Color.Transparent, iconSize = 22.dp, icon3D = EK3DKind.bell,
        ) { c.router.push(Route.Notifications) }
        val ws = c.attendance.workState
        EmployeeAvatar(
            session.employee?.initials ?: "",
            Modifier.ekPressable { c.router.select(AppTab.profile) }.semantics { contentDescription = L("tab.profile") },
            imageData = session.avatar, size = 46.dp, showsStatus = true,
            statusColor = if (ws == WorkState.working) EKColor.success else if (ws == WorkState.onBreak) EKColor.warning else EKColor.textTertiary,
        )
    }
}

@Composable
private fun AttendanceSection(modifier: Modifier, confirm: (ConfirmationConfig) -> Unit) {
    val c = LocalContainer.current
    val a = c.attendance
    val scope = rememberCoroutineScope()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val err = a.state.errorMessage
        when {
            err != null -> Box(Modifier.ekCard()) { ErrorStateView(err) { scope.launch { a.load(true) } } }
            a.shift == null -> Box(Modifier.fillMaxWidth().height(250.dp).background(EKColor.navy.copy(alpha = 0.15f), RoundedCornerShape(EKRadius.xl)))
            else -> AttendanceCard(
                a.workState, a.today, a.shift, a.isTodayWorkday, a.pendingAction,
                onBreak = { handleAttendanceBreak(a, c.attendanceFlow) },
            ) { handleAttendancePrimary(a, c.attendanceFlow, confirm) }
        }
    }
}

@Composable
private fun QuickActions(modifier: Modifier) {
    val router = LocalContainer.current.router
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickAction(L("home.quick.leave"), "beach.umbrella", Modifier.weight(1f)) { router.push(Route.Leave) }
        QuickAction(L("home.quick.schedule"), "calendar", Modifier.weight(1f)) { router.push(Route.Schedule) }
        QuickAction(L("home.quick.payroll"), "wallet.bifold", Modifier.weight(1f)) { router.push(Route.Payroll) }
        QuickAction(L("home.quick.documents"), "folder", Modifier.weight(1f)) { router.push(Route.Documents(null)) }
    }
}

/** Uniform brand tiles (no per-action colours). */
@Composable
private fun QuickAction(title: String, icon: String, modifier: Modifier, action: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.heightIn(min = 100.dp).ekPressable { Haptics.tap(); action() }
            .background(EKColor.panelTint, shape).border(1.dp, EKColor.panelBorder, shape).padding(vertical = 12.dp, horizontal = 4.dp)
            .testTag("quick.$icon"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) { EKSymbol3DOrFlat(icon, 52.dp) }
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = EKColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TodaySchedule(modifier: Modifier) {
    val c = LocalContainer.current
    val day = c.schedule.day(Instant.now())
    Column(modifier, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        SectionHeader(L("home.todaySchedule"), actionTitle = L("home.calendar")) { c.router.push(Route.Schedule) }
        Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            val shift = day.shift
            if (shift != null) {
                ScheduleTimeline(todayTimeline(c.attendance, shift))
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SFIcon("mappin.and.ellipse", 15.dp, EKColor.textSecondary)
                    Text(shift.location, style = EKFont.footnote, color = EKColor.textSecondary)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    val icon = if (day.kind == DayKind.holiday) "star.fill" else if (day.kind == DayKind.leave) "beach.umbrella.fill" else "sun.max.fill"
                    val k = EK3DKind.forSymbol(icon)
                    if (k != null) EK3DIcon(k, 42.dp) else IconTile(icon, tone = day.kind.tone)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(day.kind.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                        Text(day.holidayName ?: L("home.restDay"), style = EKFont.footnote, color = EKColor.textSecondary)
                    }
                }
            }
        }
    }
}

private fun todayTimeline(a: AttendanceStore, shift: ShiftTemplate): List<TimelineItem> {
    val rec = a.today
    val now = Instant.now().minuteOfDay
    val breakState = if (rec?.breakEnd != null) TimelineItem.State.done else if (rec?.workState == WorkState.onBreak) TimelineItem.State.current else TimelineItem.State.upcoming
    return listOf(
        TimelineItem(L("schedule.checkIn"), rec?.checkIn?.let { L("schedule.actual", EKFormat.time(it)) }, EKFormat.clock(shift.startMinute),
            state = if (rec?.checkIn != null) TimelineItem.State.done else if (now > shift.startMinute) TimelineItem.State.current else TimelineItem.State.upcoming),
        TimelineItem(L("schedule.break"), rec?.breakStart?.let { L("schedule.actual", EKFormat.time(it)) }, shift.breakRange, state = breakState),
        TimelineItem(L("schedule.checkOut"), rec?.checkOut?.let { L("schedule.actual", EKFormat.time(it)) } ?: L("schedule.planned"), EKFormat.clock(shift.endMinute),
            state = if (rec?.checkOut != null) TimelineItem.State.done else TimelineItem.State.upcoming),
    )
}

@Composable
private fun PendingRequests(modifier: Modifier) {
    val c = LocalContainer.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        SectionHeader(L("home.pendingRequests"), actionTitle = L("common.all")) { c.router.select(AppTab.requests) }
        when {
            c.requests.state == LoadState.Loading -> LoadingView(rows = 1)
            c.requests.active.isEmpty() -> CompactEmpty("tray", L("home.noPendingRequests"))
            else -> c.requests.active.take(2).forEach { r -> RequestCard(r) { c.router.push(Route.RequestDetail(r.id)) } }
        }
    }
}

@Composable
private fun UpcomingTasks(modifier: Modifier) {
    val c = LocalContainer.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(L("home.tasks"), actionTitle = L("common.all")) { c.router.push(Route.Tasks) }
        val open = c.tasks.open
        if (open.isEmpty()) CompactEmpty("checkmark.circle", L("tasks.empty.open"))
        else {
            val shape = RoundedCornerShape(14.dp)
            Column(Modifier.fillMaxWidth().background(EKColor.panelTint, shape).border(1.dp, EKColor.panelBorder, shape).padding(horizontal = 16.dp)) {
                open.take(2).forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 36.dp), color = EKColor.panelBorder, thickness = 0.5.dp)
                    Row(
                        Modifier.fillMaxWidth().ekPressable(scale = 0.99f) { c.router.push(Route.TaskDetail(t.id)) }.padding(vertical = 13.dp).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(9.dp).background(if (t.isOverdue) EKColor.error else EKColor.brandBlue, CircleShape))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(t.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${EKFormat.dayMonth(t.dueDate)}, ${EKFormat.time(t.dueDate)}", fontSize = 13.sp, color = if (t.isOverdue) EKColor.error else EKColor.textSecondary)
                        }
                        SFIcon("chevron.right", 18.dp, EKColor.textPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentNotifications(modifier: Modifier) {
    val c = LocalContainer.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(L("home.notifications"), actionTitle = L("common.all")) { c.router.push(Route.Notifications) }
        val items = c.notifications.items
        if (items.isEmpty()) CompactEmpty("bell.slash", L("notifications.empty.all"))
        else items.take(1).forEach { n -> NotificationCard(n, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.NotificationDetail(n.id)) }) }
    }
}

@Composable
private fun AnnouncementsSection(modifier: Modifier) {
    val c = LocalContainer.current
    val events = c.announcements.upcomingEvents
    val rest = c.announcements.items.filter { a -> events.none { it.id == a.id } }
    val list = (events + rest).take(4)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        SectionHeader(L("home.announcements"), actionTitle = L("common.all")) { c.router.push(Route.Announcements) }
        Row(
            Modifier.fillMaxWidth().layoutBleed(EKSpacing.page).horizontalScroll(rememberScrollState()).padding(horizontal = EKSpacing.page, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
        ) {
            list.forEach { a ->
                AnnouncementCard(a, Modifier.width(270.dp).height(IntrinsicSize.Min).ekPressable(scale = 0.99f) { c.router.push(Route.AnnouncementDetail(a.id)) }, compact = true)
            }
        }
    }
}

/** Extends a child horizontally past its parent's padding (SwiftUI negative padding). */
fun Modifier.layoutBleed(h: Dp): Modifier = this.layout { measurable, constraints ->
    val extra = (h * 2).roundToPx()
    val p = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra, minWidth = constraints.minWidth + extra))
    layout(constraints.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

@Composable
private fun CompactEmpty(icon: String, text: String) {
    Row(Modifier.fillMaxWidth().ekCard(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        EKSymbol(icon, 20.dp, EKColor.textTertiary)
        Text(text, style = EKFont.subheadline, color = EKColor.textSecondary)
    }
}

// MARK: - Shared attendance action handling (Home + Attendance)

fun handleAttendancePrimary(store: AttendanceStore, flow: AttendanceFlow, confirm: (ConfirmationConfig) -> Unit) {
    when (store.workState) {
        WorkState.notStarted -> flow.start(AttendanceAction.checkIn)
        WorkState.working, WorkState.onBreak -> {
            val shift = store.shift
            if (store.isEarlyCheckout && shift != null) {
                confirm(ConfirmationConfig(L("attendance.confirm.early.title"), L("attendance.confirm.early.message", EKFormat.clock(shift.endMinute)),
                    L("attendance.action.checkOut"), isDestructive = true) { flow.start(AttendanceAction.checkOut) })
            } else {
                confirm(ConfirmationConfig(L("attendance.confirm.checkout.title"), L("attendance.confirm.checkout.message"),
                    L("attendance.action.checkOut")) { flow.start(AttendanceAction.checkOut) })
            }
        }
        WorkState.finished -> {}
    }
}

/** Breaks are recorded without location / face checks (policy `allow_breaks`); the server still validates. */
fun handleAttendanceBreak(store: AttendanceStore, flow: AttendanceFlow) {
    flow.start(if (store.workState == WorkState.onBreak) AttendanceAction.endBreak else AttendanceAction.startBreak)
}

// MARK: - Skeleton

/** Loading placeholder that mirrors Home's layout (attendance card, metrics, quick actions, tasks, notification). */
@Composable
private fun HomeSkeleton(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "sk")
    val fade by t.animateFloat(1f, 0.45f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "f")
    @Composable fun bar(w: Int, h: Int, color: Color = EKColor.surfaceMuted) =
        Box(Modifier.size(w.dp, h.dp).alpha(fade).background(color, RoundedCornerShape((h / 2.5f).dp)))
    val light = Color.White.copy(alpha = 0.14f)
    val panel = RoundedCornerShape(14.dp)
    Column(modifier.testTag("loading").semantics(mergeDescendants = true) { contentDescription = L("common.loading") }) {
        Column(
            Modifier.fillMaxWidth().background(EKColor.heroGradient, RoundedCornerShape(16.dp)).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) { bar(110, 12, light); bar(118, 32, light); bar(160, 12, light) }
                Box(Modifier.size(66.dp).alpha(fade).border(8.dp, Color.White.copy(alpha = 0.12f), CircleShape))
            }
            Box(Modifier.fillMaxWidth().height(46.dp).alpha(fade).background(light, RoundedCornerShape(12.dp)))
        }
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(64.dp).alpha(fade).background(EKColor.surfaceMuted, panel))
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) { Box(Modifier.weight(1f).height(100.dp).alpha(fade).background(EKColor.surfaceMuted, RoundedCornerShape(16.dp))) }
        }
        Row(Modifier.padding(top = 26.dp).fillMaxWidth()) { bar(140, 16); Spacer(Modifier.weight(1f)); bar(70, 12) }
        Column(Modifier.padding(top = 14.dp).fillMaxWidth().background(EKColor.panelTint, panel).border(1.dp, EKColor.panelBorder, panel).padding(horizontal = 16.dp)) {
            repeat(2) { i ->
                if (i > 0) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                Row(Modifier.padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(9.dp).alpha(fade).background(EKColor.surfaceMuted, CircleShape))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { bar(190, 14); bar(110, 10) }
                }
            }
        }
        Row(Modifier.padding(top = 26.dp).fillMaxWidth()) { bar(140, 16); Spacer(Modifier.weight(1f)); bar(70, 12) }
        Row(
            Modifier.padding(top = 14.dp).fillMaxWidth().background(EKColor.panelTint, panel).border(1.dp, EKColor.panelBorder, panel).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(44.dp).alpha(fade).background(EKColor.surfaceMuted, RoundedCornerShape(12.dp)))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { bar(150, 14); bar(210, 12); bar(80, 10) }
        }
    }
}
