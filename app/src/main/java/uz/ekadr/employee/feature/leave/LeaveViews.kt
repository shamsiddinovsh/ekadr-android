package uz.ekadr.employee.feature.leave

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.attendance.MonthSwitcher
import uz.ekadr.employee.feature.requests.RequestSubmittedView
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Balance summary card: available days vs. yearly entitlement. */
@Composable
fun LeaveBalanceCard(balance: LeaveBalance, modifier: Modifier = Modifier, compact: Boolean = false) {
    if (compact) {
        Row(
            modifier.fillMaxWidth().background(EKColor.lightTeal, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 18.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(48.dp).background(EKColor.surface.copy(alpha = 0.9f), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                SFIcon("calendar", 22.dp, EKColor.teal)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(L("leave.balance.remaining"), fontSize = 13.sp, color = EKColor.textPrimary)
                Text(LPlural("unit.day", balance.remaining), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary, modifier = Modifier.testTag("leaveRemaining"))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(44.dp).background(EKColor.teal.copy(alpha = 0.25f)))
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(L("leave.balance.entitlement"), fontSize = 13.sp, color = EKColor.textPrimary)
                Text(LPlural("unit.day", balance.annualEntitlement), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary)
            }
            Spacer(Modifier.weight(0.5f))
        }
        return
    }
    Column(modifier.fillMaxWidth().ekCard(background = EKColor.lightTeal).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
            IconTile("calendar", tone = BadgeTone.teal, size = 48.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(L("leave.balance.remaining"), style = EKFont.footnote, color = EKColor.textSecondary)
                Text(LPlural("unit.day", balance.remaining), style = EKFont.metricSmall, color = EKColor.textPrimary, modifier = Modifier.testTag("leaveRemaining"))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(44.dp).background(EKColor.teal.copy(alpha = 0.25f)))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(L("leave.balance.entitlement"), style = EKFont.footnote, color = EKColor.textSecondary)
                Text(LPlural("unit.day", balance.annualEntitlement), style = EKFont.headline.copy(fontWeight = FontWeight.Bold), color = EKColor.textPrimary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            Pill(L("leave.balance.used"), balance.used, EKColor.textSecondary, Modifier.weight(1f))
            Pill(L("leave.balance.pending"), balance.pending, EKColor.warningText, Modifier.weight(1f))
            Pill(L("leave.balance.available"), balance.available, EKColor.teal, Modifier.weight(1f))
        }
        Text(L("leave.balance.explainer"), style = EKFont.caption, color = EKColor.textSecondary)
    }
}

@Composable
private fun Pill(title: String, value: Int, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(
        modifier.background(EKColor.surface.copy(alpha = 0.8f), RoundedCornerShape(EKRadius.xs)).padding(vertical = EKSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("$value", style = EKFont.headline.copy(fontWeight = FontWeight.Bold), color = color)
        Text(title, style = EKFont.caption, color = EKColor.textSecondary, maxLines = 2, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaveView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.requests
    val scope = rememberCoroutineScope()
    var month by remember { mutableStateOf(Instant.now().startOfMonth) }
    var selected by remember { mutableStateOf(Instant.now().startOfDay) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store.load() }

    fun leave(on: Instant): EmployeeRequest? = store.leaveRequests.firstOrNull {
        (it.status == RequestStatus.approved || it.status.isActive) && it.covers(on) && WorkCalendar.isWorkday(on)
    }
    fun tone(d: Instant): BadgeTone? {
        leave(d)?.let { return if (it.status == RequestStatus.approved) BadgeTone.success else BadgeTone.warning }
        if (PublicHoliday.holiday(d) != null) return BadgeTone.neutral
        return null
    }

    EKScreen(L("leave.title"), onBack, scrollable = false, contentPadding = PaddingValues(0.dp)) {
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; store.load(true); refreshing = false } }, Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EKSpacing.page).padding(top = EKSpacing.md, bottom = EKSpacing.xl + LocalBottomBarReserve.current)) {
                AsyncContent(store.state, { store.load(true) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.lg)) {
                        LeaveBalanceCard(store.leaveBalance)
                        PrimaryButton(L("leave.request"), Modifier.testTag("newLeaveRequest"), icon = "plus", kind = PrimaryKind.teal) { c.router.push(Route.LeaveForm) }

                        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            SectionHeader(L("leave.upcoming"))
                            if (store.upcomingLeave.isEmpty()) {
                                Box(Modifier.ekCard()) { EmptyStateView("beach.umbrella", L("leave.upcoming.empty"), message = L("leave.upcoming.emptyMessage")) }
                            } else store.upcomingLeave.forEach { r ->
                                UpcomingCard(r, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.RequestDetail(r.id)) })
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            SectionHeader(L("leave.calendar"))
                            Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                                MonthSwitcher(month, { month = it })
                                MonthCalendarView(
                                    month, selected, { selected = it }, tone = { tone(it) },
                                    filled = { tone(it) != null && PublicHoliday.holiday(it) == null },
                                    accessibilityText = { d -> leave(d)?.let { "${it.title}, ${it.status.title}" } ?: "" },
                                )
                                CalendarLegend(listOf(L("request.status.approved") to BadgeTone.success, L("leave.legend.pending") to BadgeTone.warning, L("schedule.kind.holiday") to BadgeTone.neutral))
                                leave(selected)?.let { r ->
                                    Row(
                                        Modifier.fillMaxWidth().background(EKColor.surfaceMuted, RoundedCornerShape(EKRadius.sm)).ekPressable(scale = 1f) { c.router.push(Route.RequestDetail(r.id)) }.padding(EKSpacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("${r.title} · ${r.summary}", style = EKFont.footnote, color = EKColor.textPrimary, maxLines = 2, modifier = Modifier.weight(1f))
                                        StatusBadge(r.status.title, tone = r.status.tone)
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            SectionHeader(L("leave.history"))
                            if (store.leaveRequests.isEmpty()) {
                                Box(Modifier.ekCard()) { EmptyStateView("tray", L("leave.history.empty")) }
                            } else store.leaveRequests.forEach { r ->
                                RequestCard(r, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.RequestDetail(r.id)) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpcomingCard(r: EmployeeRequest, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm + 2.dp, radius = EKRadius.md).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.md),
    ) {
        Column(Modifier.size(56.dp, 60.dp).background(EKColor.lightTeal, RoundedCornerShape(EKRadius.sm)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(r.startDate?.let { EKFormat.dayNumber(it) } ?: "–", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = EKColor.teal)
            Text(r.startDate?.let { EKFormat.monthName(it, genitive = true).take(3).uppercase() } ?: "", style = EKFont.captionMedium, color = EKColor.teal)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(r.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
            Text(r.summary, style = EKFont.footnote, color = EKColor.textSecondary, maxLines = 2)
            StatusBadge(r.status.title, tone = r.status.tone)
        }
        val s = r.startDate
        if (s != null && s > Instant.now()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${ChronoUnit.DAYS.between(Instant.now().localDate, s.localDate)}", style = EKFont.headline.copy(fontWeight = FontWeight.Bold), color = EKColor.textPrimary)
                Text(L("leave.daysLeft"), style = EKFont.caption, color = EKColor.textSecondary)
            }
        }
    }
}

@Composable
fun LeaveRequestFormView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.requests
    val scope = rememberCoroutineScope()
    val initialStart = remember { WorkCalendar.nextWorkday(Instant.now().addingDays(7)) }
    var leaveType by remember { mutableStateOf<LeaveType?>(LeaveType.annual) }
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(WorkCalendar.addWorkdays(5, initialStart)) }
    var reason by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf<List<Attachment>>(emptyList()) }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var submitting by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf<EmployeeRequest?>(null) }
    var didSuggest by rememberSaveableBool()
    var durationMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        store.load()
        if (!didSuggest) {
            didSuggest = true
            val (s, e) = store.suggestedFreeRange(5, Instant.now().addingDays(7))
            start = s; end = e
        }
    }
    submitted?.let { RequestSubmittedView(it); return }
    val workDays = WorkCalendar.workdays(start, end)
    val calendarDays = WorkCalendar.calendarDays(start, end)

    EKScreen(L("leave.form.title"), onBack, spacing = 18.dp) {
        LeaveBalanceCard(store.leaveBalance, compact = true)
        SelectField(
            L("leave.type"), LeaveType.entries, leaveType, { leaveType = it; errors = errors - "type" - "dates" }, { it.title },
            Modifier.testTag("leaveType"), icon = { it.icon }, error = errors["type"],
        )
        DateRangeField(L("leave.dates"), start, end, { s, e -> start = s; end = e; errors = errors - "dates" }, minimum = Instant.now().startOfDay, error = errors["dates"])
        FormField(L("leave.duration")) {
            Box {
                Row(
                    Modifier.fillMaxWidth().ekPressable(scale = 0.99f) { durationMenu = true }.fieldBackground().testTag("leaveDuration")
                        .semantics { contentDescription = "${L("leave.duration")}: ${LPlural("unit.workday", workDays)}, ${LPlural("unit.day", calendarDays)}" },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.width(24.dp)) { SFIcon("clock", 20.dp, EKColor.textPrimary) }
                    Text(LPlural("unit.workday", workDays), fontSize = 16.sp, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
                    FieldChevron()
                }
                DropdownMenu(durationMenu, { durationMenu = false }, Modifier.heightIn(max = 360.dp), containerColor = EKColor.surface) {
                    (1..30).forEach { n ->
                        DropdownMenuItem({ Text(LPlural("unit.workday", n), color = EKColor.textPrimary) }, { end = WorkCalendar.addWorkdays(n, start); errors = errors - "dates"; durationMenu = false })
                    }
                }
            }
        }
        TextAreaField(L("leave.reason"), reason, { reason = it; errors = errors - "reason" }, placeholder = L("leave.reasonPlaceholder"), limit = 500, error = errors["reason"], accessibilityID = "leaveReason")
        AttachmentPicker(attachments, { attachments = it }, label = L("leave.attachment"))
        PrimaryButton(L("form.submit"), Modifier.testTag("submitLeave"), kind = PrimaryKind.teal, isLoading = submitting) {
            val e = mutableMapOf<String, String>()
            val balance = store.leaveBalance
            if (leaveType == null) e["type"] = L("validation.required")
            when {
                start < Instant.now().startOfDay -> e["dates"] = L("form.error.pastDate")
                end < start -> e["dates"] = L("form.error.endBeforeStart")
                workDays == 0 -> e["dates"] = L("leave.error.noWorkdays")
                leaveType?.deductsBalance == true && workDays > balance.available -> e["dates"] = L("leave.error.insufficient", balance.available)
                else -> store.overlappingAbsence(start, end)?.let { e["dates"] = L("form.error.overlap", it.id) }
            }
            if (leaveType?.requiresReason == true && reason.trimmed.length < 5) e["reason"] = L("validation.minLength", 5)
            errors = e
            val lt = leaveType
            if (e.isNotEmpty() || lt == null) { Haptics.error(); return@PrimaryButton }
            scope.launch {
                submitting = true
                try {
                    submitted = store.submit(RequestDraft(RequestType.leave, startDate = start, endDate = end, leaveType = lt, reason = reason, attachments = attachments, workDays = workDays))
                    Haptics.success()
                } catch (ex: Exception) {
                    if (ex is kotlinx.coroutines.CancellationException) throw ex
                    c.toasts.error(ex)
                } finally { submitting = false }
            }
        }
    }
}

@Composable
private fun rememberSaveableBool(): MutableState<Boolean> = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
