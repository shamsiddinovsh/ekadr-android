package uz.ekadr.employee.feature.attendance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.AppTab
import uz.ekadr.employee.core.navigation.MissingItemView
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.auth.DemoBadge
import uz.ekadr.employee.feature.auth.LoadState
import uz.ekadr.employee.feature.face.FaceCaptureView
import uz.ekadr.employee.feature.face.FaceEnrollmentFlowView
import uz.ekadr.employee.feature.face.FaceFlowMode
import uz.ekadr.employee.feature.face.FullScreenCover
import uz.ekadr.employee.feature.home.handleAttendanceBreak
import uz.ekadr.employee.feature.home.handleAttendancePrimary
import uz.ekadr.employee.data.repo.FacePose
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

private val panelShape = RoundedCornerShape(16.dp)
private fun Modifier.panel(radius: Dp = 16.dp) = this
    .background(EKColor.panelTint, RoundedCornerShape(radius))
    .border(1.dp, EKColor.panelBorder, RoundedCornerShape(radius))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceView() {
    val c = LocalContainer.current
    val a = c.attendance
    val scope = rememberCoroutineScope()
    var confirmation by remember { mutableStateOf<ConfirmationConfig?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { a.load() }
    EKScreen(
        L("attendance.title"), onBack = { c.router.select(AppTab.home) }, scrollable = false,
        actions = {
            Box(Modifier.size(44.dp).clickable { c.router.push(Route.Schedule) }.semantics { contentDescription = L("schedule.title") }, contentAlignment = Alignment.Center) {
                EKCalendarIcon(size = 24.dp)
            }
        },
    ) {
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; a.load(true); refreshing = false } }, Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EKSpacing.page)
                    .padding(top = 4.dp, bottom = EKSpacing.xl + LocalBottomBarReserve.current),
            ) {
                AsyncContent(a.state, { a.load(true) }, loadingRows = 5) {
                    Column {
                        Overview()
                        Counters(Modifier.padding(top = 14.dp))
                        TodayCard(Modifier.padding(top = 18.dp)) { confirmation = it }
                        Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(L("attendance.weekly"), actionTitle = L("common.all")) { c.router.push(Route.AttendanceHistory) }
                            WeekBarsView(a.displayWeekBars, Modifier.fillMaxWidth().panel().padding(horizontal = 12.dp, vertical = 14.dp))
                        }
                        RecentCard(Modifier.padding(top = 22.dp))
                        MonthCard(Modifier.padding(top = 22.dp))
                        AttendancePolicyCard(Modifier.padding(top = 22.dp))
                    }
                }
            }
        }
    }
    EKConfirmation(confirmation) { confirmation = null }
}

@Composable
private fun Overview() {
    val a = LocalContainer.current.attendance
    val s = a.monthSummary
    val now = Instant.now()
    val prev = a.summary(now.startOfMonth.addingMonths(-1), now.startOfMonth.addingDays(-1))
    val prevRate = if (prev.workdays - prev.leaveDays > 0) prev.attendanceRate else null
    Row(
        Modifier.fillMaxWidth().panel().padding(horizontal = 16.dp, vertical = 18.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            ProgressRing(s.attendanceRate, Modifier.fillMaxSize(), lineWidth = 13.dp, track = EKColor.blueSoft, gradient = EKColor.logoColors)
            Text(EKFormat.percent(s.attendanceRate), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary, maxLines = 1)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(L("attendance.monthRate", EKFormat.monthName(now)), fontSize = 16.sp, color = EKColor.textPrimary, maxLines = 2)
            Text(EKFormat.percent(s.attendanceRate), fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary)
            if (prevRate != null) {
                val delta = ((s.attendanceRate - prevRate) * 100).roundToInt()
                val color = if (delta >= 0) EKColor.success else EKColor.error
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics { contentDescription = L("attendance.trend.a11y", "${if (delta >= 0) "+" else "-"}${abs(delta)}%") },
                ) {
                    SFIcon(if (delta >= 0) "arrow.up" else "arrow.down", 16.dp, color)
                    Text("${if (delta >= 0) "+" else "−"}${abs(delta)}%", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = color)
                }
            }
        }
    }
}

@Composable
private fun Counters(modifier: Modifier) {
    val s = LocalContainer.current.attendance.monthSummary
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Counter(L("attendance.count.attended"), "${s.attended}", "checkmark.circle.fill", EKColor.success, Modifier.weight(1f))
        Box(Modifier.width(1.dp).height(40.dp).background(EKColor.panelBorder))
        Counter(L("attendance.count.absent"), "${s.absences}", "xmark.circle", EKColor.error, Modifier.weight(1f))
        Box(Modifier.width(1.dp).height(40.dp).background(EKColor.panelBorder))
        Counter(L("attendance.count.late"), "${s.lateCount}", "clock", EKColor.warning, Modifier.weight(1f))
    }
}

@Composable
private fun Counter(title: String, value: String, icon: String, color: Color, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EKSymbol(icon, 22.dp, color, 1.8f)
            Text(title, fontSize = 13.sp, color = EKColor.textPrimary, maxLines = 1)
        }
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary)
    }
}

@Composable
private fun TodayCard(modifier: Modifier, confirm: (ConfirmationConfig) -> Unit) {
    val c = LocalContainer.current
    val a = c.attendance
    Column(modifier.fillMaxWidth().panel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(L("attendance.todayWorkday"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, modifier = Modifier.semantics { heading() })
        val shift = a.shift
        if (shift != null) DayTimeline(timeline(a, shift), shift.location.split(",").firstOrNull())
        a.today?.note?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SFIcon("info.circle", 15.dp, EKColor.textSecondary); Text(it, style = EKFont.footnote, color = EKColor.textSecondary) }
        }
        if (shift != null) {
            if (a.workState == WorkState.finished) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).background(EKColor.blueSoft, RoundedCornerShape(12.dp)).testTag("attendanceFinished"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    SFIcon("checkmark.circle.fill", 17.dp, EKColor.logoBlue); Spacer(Modifier.width(6.dp))
                    Text(L("attendance.action.finished"), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = EKColor.logoBlue)
                }
            } else ActionRow(confirm)
        }
    }
}

/** Check-in / break / check-out for today (same actions as the Home card). */
@Composable
private fun ActionRow(confirm: (ConfirmationConfig) -> Unit) {
    val c = LocalContainer.current
    val a = c.attendance
    val busy = a.pendingAction != null
    val state = a.workState
    val shape = RoundedCornerShape(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        Row(
            Modifier.weight(1f).heightIn(min = 46.dp).ekPressable(enabled = !busy) { Haptics.tap(); handleAttendancePrimary(a, c.attendanceFlow, confirm) }
                .then(if (state == WorkState.notStarted) Modifier.background(EKColor.brandGradient, shape) else Modifier.background(EKColor.logoBlueDeep, shape))
                .testTag("attendancePrimaryAction"),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (a.pendingAction == AttendanceAction.checkIn || a.pendingAction == AttendanceAction.checkOut) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else SFIcon(if (state == WorkState.notStarted) "play.fill" else "stop.fill", 15.dp, Color.White)
            Spacer(Modifier.width(8.dp))
            Text(if (state == WorkState.notStarted) L("attendance.action.checkIn") else L("attendance.action.checkOut"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        if ((state == WorkState.working || state == WorkState.onBreak) && a.today?.breakEnd == null) {
            Box(
                Modifier.size(52.dp, 46.dp).ekPressable(enabled = !busy) { Haptics.tap(); handleAttendanceBreak(a, c.attendanceFlow) }
                    .background(EKColor.blueSoft, shape).testTag("attendanceBreakAction")
                    .semantics { contentDescription = if (state == WorkState.onBreak) L("attendance.action.endBreak") else L("attendance.action.startBreak") },
                contentAlignment = Alignment.Center,
            ) {
                if (a.pendingAction == AttendanceAction.startBreak || a.pendingAction == AttendanceAction.endBreak) CircularProgressIndicator(color = EKColor.brandBlue, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else SFIcon(if (state == WorkState.onBreak) "play.circle.fill" else "cup.and.saucer.fill", 21.dp, EKColor.brandBlue)
            }
        }
    }
}

private fun timeline(a: AttendanceStore, shift: ShiftTemplate): List<TimelineItem> {
    val r = a.today
    val ci = r?.checkIn
    val first = TimelineItem(
        L("schedule.checkIn"),
        ci?.let { t -> if (r.lateMinutes > 0) L("attendance.timeline.late", EKFormat.time(t), r.lateMinutes) else EKFormat.time(t) }
            ?: L("attendance.timeline.planned", EKFormat.clock(shift.startMinute)),
        state = if (ci != null) (if (r.lateMinutes > 0) TimelineItem.State.failed else TimelineItem.State.done) else TimelineItem.State.current,
    )
    val bs = r?.breakStart
    val breakSubtitle = if (bs != null) r.breakEnd?.let { "${EKFormat.time(bs)} – ${EKFormat.time(it)}" } ?: L("attendance.timeline.breakSince", EKFormat.time(bs)) else shift.breakRange
    var second = TimelineItem(
        L("schedule.break"), breakSubtitle,
        state = if (r?.breakEnd != null) TimelineItem.State.done else if (r?.workState == WorkState.onBreak || r?.workState == WorkState.working) TimelineItem.State.current else TimelineItem.State.upcoming,
    )
    val third = TimelineItem(
        L("schedule.checkOut"), r?.checkOut?.let { EKFormat.time(it) } ?: L("attendance.timeline.planned", EKFormat.clock(shift.endMinute)),
        state = if (r?.checkOut != null) TimelineItem.State.done else TimelineItem.State.upcoming,
    )
    // Only one "current" step at a time.
    if (first.state == TimelineItem.State.current) second = second.copy(state = TimelineItem.State.upcoming)
    return listOf(first, second, third)
}

@Composable
private fun MonthCard(modifier: Modifier) {
    val s = LocalContainer.current.attendance.monthSummary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        SectionHeader(L("attendance.monthly", EKFormat.monthName(Instant.now())))
        StatGrid(
            listOf(
                { StatisticCard(L("attendance.stat.worked"), EKFormat.duration(s.workedMinutes), "clock.fill", tone = BadgeTone.info, subtitle = L("attendance.stat.expected", EKFormat.duration(s.expectedMinutes))) },
                { StatisticCard(L("attendance.stat.late"), "${s.lateCount}", "clock.badge.exclamationmark.fill", tone = BadgeTone.warning, subtitle = L("attendance.stat.lateMinutes", s.lateMinutes)) },
                { StatisticCard(L("attendance.stat.overtime"), EKFormat.duration(s.overtimeMinutes), "bolt.fill", tone = BadgeTone.info) },
                { StatisticCard(L("attendance.stat.absent"), "${s.absences}", "calendar.badge.exclamationmark", tone = BadgeTone.error, subtitle = if (s.leaveDays > 0) L("attendance.stat.leaveDays", s.leaveDays) else null) },
            )
        )
    }
}

/** Two-column grid of equal-height cells. */
@Composable
fun StatGrid(cells: List<@Composable () -> Unit>) {
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        cells.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                row.forEach { cell -> Box(Modifier.weight(1f).fillMaxHeight()) { cell() } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecentCard(modifier: Modifier) {
    val c = LocalContainer.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(L("attendance.recent"), actionTitle = L("common.all")) { c.router.push(Route.AttendanceHistory) }
        val recent = c.attendance.records.filter { !it.date.isToday }.take(3)
        if (recent.isEmpty()) {
            Box(Modifier.ekCard()) { EmptyStateView("calendar.badge.clock", L("attendance.empty.title"), message = L("attendance.empty.message")) }
        } else {
            Column(Modifier.fillMaxWidth().panel().padding(horizontal = 14.dp, vertical = 4.dp)) {
                recent.forEachIndexed { i, r ->
                    AttendanceRow(r, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.AttendanceDetail(r.id)) }, showsDuration = false)
                    if (i < recent.size - 1) HorizontalDivider(Modifier.padding(start = 64.dp), color = EKColor.panelBorder, thickness = 0.5.dp)
                }
            }
        }
    }
}

/** Mon–Sun bars showing worked ÷ expected hours. */
@Composable
fun WeekBarsView(bars: List<AttendanceStore.DayBar>, modifier: Modifier = Modifier, barHeight: Dp = 56.dp) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        bars.forEach { bar ->
            val label = "${EKFormat.weekday(bar.date)}: ${bar.ratio?.let { EKFormat.percent(minOf(it, 1.0)) } ?: (bar.status?.title ?: L("a11y.noData"))}"
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = label },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val shape = RoundedCornerShape(5.dp)
                Box(Modifier.width(28.dp).height(barHeight), contentAlignment = Alignment.BottomCenter) {
                    val ratio = bar.ratio
                    if (ratio == null && bar.status != AttendanceStatus.absent) Box(Modifier.fillMaxSize().background(EKColor.panelBorder.copy(alpha = 0.6f), shape))
                    if (ratio != null) {
                        val full = ratio >= 0.98
                        val colors = if (bar.status == AttendanceStatus.late) listOf(EKColor.warning, EKColor.warning.copy(alpha = if (full) 0.9f else 0.45f))
                        else if (full) listOf(EKColor.logoBlueLight, EKColor.logoBlue)
                        else listOf(EKColor.logoBlueLight.copy(alpha = 0.7f), EKColor.logoBlueLight.copy(alpha = 0.35f))
                        Box(Modifier.fillMaxWidth().height(maxOf(8.dp, barHeight * minOf(1.0, ratio).toFloat())).background(Brush.verticalGradient(colors), shape))
                    } else if (bar.status == AttendanceStatus.absent) {
                        Box(Modifier.fillMaxSize().background(EKColor.errorSoft, shape))
                    }
                }
                Text(
                    EKFormat.weekdayAbbrev(bar.date), fontSize = 13.sp, maxLines = 1,
                    color = if (bar.date.isToday) EKColor.brandBlue else EKColor.textSecondary,
                    fontWeight = if (bar.date.isToday) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(bar.ratio?.let { EKFormat.percent(minOf(it, 1.0)) } ?: "–", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, maxLines = 1)
            }
        }
    }
}

/** Design-style vertical timeline for today's workday (Kirish → Tanaffus → Chiqish). */
@Composable
fun DayTimeline(items: List<TimelineItem>, location: String? = null) {
    Column {
        items.forEachIndexed { i, item ->
            Row(Modifier.height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.width(26.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        when (item.state) {
                            TimelineItem.State.done -> Box(Modifier.fillMaxSize().background(EKColor.success, CircleShape), contentAlignment = Alignment.Center) { SFIcon("checkmark", 13.dp, Color.White) }
                            TimelineItem.State.failed -> Box(Modifier.fillMaxSize().background(EKColor.warning, CircleShape), contentAlignment = Alignment.Center) { SFIcon("exclamationmark", 13.dp, Color.White) }
                            TimelineItem.State.current -> Box(Modifier.fillMaxSize().background(EKColor.surface, CircleShape), contentAlignment = Alignment.Center) { Box(Modifier.size(10.dp).background(EKColor.brandBlue, CircleShape)) }
                            TimelineItem.State.upcoming -> Box(Modifier.fillMaxSize().background(EKColor.surface, CircleShape).border(1.5.dp, EKColor.panelBorder, CircleShape))
                        }
                    }
                    if (i < items.size - 1) Box(Modifier.width(2.dp).weight(1f).background(if (item.state == TimelineItem.State.done) EKColor.success else EKColor.panelBorder))
                }
                Column(Modifier.weight(1f).padding(top = 3.dp, bottom = if (i < items.size - 1) 12.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary)
                        if (i == 0 && location != null) {
                            Spacer(Modifier.width(12.dp).weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                EKSymbol("mappin", 17.dp, EKColor.textSecondary)
                                Text(location, fontSize = 15.sp, color = EKColor.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    item.subtitle?.let { Text(it, fontSize = 15.sp, color = EKColor.textTertiary) }
                }
            }
        }
    }
}

@Composable
fun AttendanceRow(record: AttendanceRecord, modifier: Modifier = Modifier, showsDuration: Boolean = true) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.size(48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(EKFormat.dayNumber(record.date), fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary)
            Text(EKFormat.monthAbbrev(record.date), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = EKColor.textSecondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).background(record.status.tone.accent, CircleShape))
                Text(record.status.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = EKColor.textPrimary)
                if (record.lateMinutes > 0) Text("+${record.lateMinutes} ${L("unit.minShort")}", style = EKFont.caption, color = EKColor.warningText)
            }
            val ci = record.checkIn
            Text(
                if (ci == null) EKFormat.longDate(record.date) else "${EKFormat.time(ci)} – ${record.checkOut?.let { EKFormat.time(it) } ?: "…"}",
                fontSize = 15.sp, color = EKColor.textPrimary, style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        if (showsDuration && record.checkIn != null) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(EKFormat.duration(record.workedMinutes()), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary)
                if (record.overtimeMinutes() > 0) Text("+${EKFormat.duration(record.overtimeMinutes())}", style = EKFont.caption, color = EKColor.brandBlue)
            }
        }
        SFIcon("chevron.right", 18.dp, EKColor.textPrimary)
    }
}

private enum class HistFilter { all, late, absent, overtime, leave }

@Composable
fun AttendanceHistoryView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val a = c.attendance
    var month by remember { mutableStateOf(Instant.now().startOfMonth) }
    var filter by remember { mutableStateOf(HistFilter.all) }
    LaunchedEffect(Unit) { a.load() }
    val filtered = a.records(month).filter { r ->
        when (filter) {
            HistFilter.all -> true
            HistFilter.late -> r.lateMinutes > 0
            HistFilter.absent -> r.status == AttendanceStatus.absent
            HistFilter.overtime -> r.overtimeMinutes() > 0
            HistFilter.leave -> r.status == AttendanceStatus.onLeave || r.status == AttendanceStatus.sick
        }
    }
    EKScreen(L("attendance.history.title"), onBack, contentPadding = PaddingValues(vertical = EKSpacing.md), spacing = EKSpacing.md) {
        MonthSwitcher(month, { month = it }, Modifier.padding(horizontal = EKSpacing.page), maximum = Instant.now())
        val s = a.summary(month, month.addingMonths(1).addingDays(-1))
        Row(Modifier.padding(horizontal = EKSpacing.page), horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            MiniStat(EKFormat.percent(s.attendanceRate), L("attendance.rate"), Modifier.weight(1f))
            MiniStat(EKFormat.duration(s.workedMinutes), L("attendance.stat.worked"), Modifier.weight(1f))
            MiniStat("${s.lateCount}", L("attendance.stat.late"), Modifier.weight(1f))
            MiniStat(EKFormat.duration(s.overtimeMinutes), L("attendance.stat.overtime"), Modifier.weight(1f))
        }
        FilterChips(HistFilter.entries, filter, { filter = it }, { L("attendance.filter.${it.name}") })
        Column(Modifier.padding(horizontal = EKSpacing.page)) {
            when {
                a.state == LoadState.Loading -> LoadingView()
                filtered.isEmpty() -> EmptyStateView("calendar.badge.checkmark", L("attendance.history.empty.title"), message = L("attendance.history.empty.message"))
                else -> Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm)) {
                    filtered.forEachIndexed { i, r ->
                        AttendanceRow(r, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.AttendanceDetail(r.id)) })
                        if (i < filtered.size - 1) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(value: String, title: String, modifier: Modifier) {
    Column(
        modifier.panel(EKRadius.sm).padding(vertical = EKSpacing.sm, horizontal = 2.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary, maxLines = 1)
        Text(title, style = EKFont.caption, color = EKColor.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "< Dekabr 2026 >" month navigator. */
@Composable
fun MonthSwitcher(
    month: Instant,
    onChange: (Instant) -> Unit,
    modifier: Modifier = Modifier,
    minimum: Instant? = null,
    maximum: Instant? = null,
    onTitleTap: (() -> Unit)? = null,
) {
    val prevDisabled = minimum?.let { month.addingMonths(-1) < it.startOfMonth } ?: false
    val nextDisabled = maximum?.let { month.addingMonths(1) > it } ?: false
    Row(modifier.fillMaxWidth().panel(EKRadius.md), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clickable(enabled = !prevDisabled) { onChange(month.addingMonths(-1).startOfMonth) }.semantics { contentDescription = L("a11y.previousMonth") },
            contentAlignment = Alignment.Center,
        ) { SFIcon("chevron.left", 20.dp, if (prevDisabled) EKColor.textTertiary else EKColor.brandBlue) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (onTitleTap != null) {
                Row(
                    Modifier.heightIn(min = 44.dp).clickable(onClick = onTitleTap).testTag("monthTitle"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(EKFormat.monthYear(month), style = EKFont.headline, color = EKColor.textPrimary)
                    SFIcon("chevron.down", 15.dp, EKColor.brandBlue)
                }
            } else Text(EKFormat.monthYear(month), style = EKFont.headline, color = EKColor.textPrimary)
        }
        Box(
            Modifier.size(44.dp).clickable(enabled = !nextDisabled) { onChange(month.addingMonths(1).startOfMonth) }.semantics { contentDescription = L("a11y.nextMonth") },
            contentAlignment = Alignment.Center,
        ) { SFIcon("chevron.right", 20.dp, if (nextDisabled) EKColor.textTertiary else EKColor.brandBlue) }
    }
}

@Composable
fun AttendanceDetailView(id: String, onBack: () -> Unit) {
    val c = LocalContainer.current
    val r = c.attendance.record(id)
    if (r == null) { EKScreen(L("attendance.detail.title"), onBack, scrollable = false) { MissingItemView() }; return }
    EKScreen(L("attendance.detail.title"), onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            Text(EKFormat.weekday(r.date), style = EKFont.subheadline, color = EKColor.textSecondary)
            Text(EKFormat.longDate(r.date), style = EKFont.title, color = EKColor.textPrimary)
            StatusBadge(r.status.title, tone = r.status.tone, icon = r.status.icon)
        }
        if (r.checkIn != null) {
            StatGrid(
                listOf(
                    { StatisticCard(L("attendance.stat.worked"), EKFormat.duration(r.workedMinutes()), "clock.fill", tone = BadgeTone.info, subtitle = L("attendance.stat.expected", EKFormat.duration(r.expectedMinutes))) },
                    { StatisticCard(L("attendance.stat.overtime"), EKFormat.duration(r.overtimeMinutes()), "bolt.fill", tone = BadgeTone.info) },
                    { StatisticCard(L("attendance.detail.lateBy"), LPlural("unit.minute", r.lateMinutes), "clock.badge.exclamationmark.fill", tone = if (r.lateMinutes > 0) BadgeTone.warning else BadgeTone.success) },
                    { StatisticCard(L("attendance.detail.break"), EKFormat.duration(r.breakMinutes()), "cup.and.saucer.fill", tone = BadgeTone.neutral) },
                )
            )
            Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                SectionHeader(L("attendance.detail.timeline"))
                ScheduleTimeline(
                    listOf(
                        TimelineItem(L("schedule.checkIn"), r.checkIn?.let { EKFormat.time(it) }, L("schedule.plannedShort", EKFormat.clock(r.shiftStartMinute)),
                            state = if (r.lateMinutes > 0) TimelineItem.State.failed else TimelineItem.State.done),
                        TimelineItem(L("schedule.break"), r.breakStart?.let { bs -> "${EKFormat.time(bs)} – ${r.breakEnd?.let { EKFormat.time(it) } ?: "…"}" } ?: L("attendance.detail.noBreak"),
                            state = if (r.breakEnd != null) TimelineItem.State.done else TimelineItem.State.upcoming),
                        TimelineItem(L("schedule.checkOut"), r.checkOut?.let { EKFormat.time(it) } ?: L("work.state.working"), L("schedule.plannedShort", EKFormat.clock(r.shiftEndMinute)),
                            state = if (r.checkOut != null) TimelineItem.State.done else TimelineItem.State.current),
                    )
                )
            }
        } else {
            Box(Modifier.ekCard()) { EmptyStateView(r.status.icon, r.status.title, message = L("attendance.detail.noTimes")) }
        }
        Column(Modifier.fillMaxWidth().ekCard()) {
            InfoRow(L("attendance.detail.location"), r.location, icon = "mappin.and.ellipse")
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("attendance.detail.shift"), "${EKFormat.clock(r.shiftStartMinute)} – ${EKFormat.clock(r.shiftEndMinute)}", icon = "clock")
            r.note?.let {
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("attendance.detail.note"), it, icon = "text.bubble")
            }
        }
        if (r.status == AttendanceStatus.absent || r.lateMinutes > 0) {
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                Text(L("attendance.detail.explainHint"), style = EKFont.footnote, color = EKColor.textSecondary)
                SecondaryButton(L("attendance.detail.explain"), icon = "square.and.pencil", kind = SecondaryKind.tonal) { c.router.push(Route.RequestForm(RequestType.other, r.date)) }
            }
        }
    }
}

// MARK: - Flow sheet

/** Sheet that walks through the check-in / check-out steps and shows only server-confirmed results. */
@Composable
fun AttendanceFlowSheet() {
    val c = LocalContainer.current
    val flow = c.attendanceFlow
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reviewComment by remember { mutableStateOf("") }
    var showEnrollment by remember { mutableStateOf(false) }
    val stage = flow.stage

    if (stage is AttendanceFlow.Stage.FaceCapture) {
        FullScreenCover({ flow.faceUnavailable("face_cancelled") }) {
            FaceCaptureView(
                FacePose.front, L("flow.face.title"),
                onCapture = { jpeg -> flow.faceCaptured(jpeg, stage.session) },
                onUnavailable = { flow.faceUnavailable(it) },
                onCancel = { flow.faceUnavailable("face_cancelled") },
            )
        }
        return
    }
    EKSheet(onDismiss = { if (stage != AttendanceFlow.Stage.Running) flow.reset() }) { _ ->
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(EKSpacing.page), verticalArrangement = Arrangement.spacedBy(EKSpacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (flow.action == AttendanceAction.checkOut) L("attendance.action.checkOut") else L("attendance.action.checkIn"),
                    style = EKFont.title, color = EKColor.textPrimary, modifier = Modifier.weight(1f),
                )
                if (AppConfig.shared.isDemo) DemoBadge()
            }
            Column(Modifier.fillMaxWidth().ekCard()) {
                flow.visibleSteps.forEach { step ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 9.dp).testTag("flowStep.${step.key}").semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            when (flow.state(step)) {
                                AttendanceFlow.StepState.running -> CircularProgressIndicator(color = EKColor.brandBlue, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                AttendanceFlow.StepState.done -> SFIcon("checkmark.circle.fill", 24.dp, EKColor.success)
                                AttendanceFlow.StepState.failed -> SFIcon("xmark.circle.fill", 24.dp, EKColor.error)
                                AttendanceFlow.StepState.skipped -> SFIcon("minus.circle", 24.dp, EKColor.textTertiary)
                                AttendanceFlow.StepState.pending -> SFIcon("circle", 24.dp, EKColor.textTertiary)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(step.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                            stepDetail(flow, step)?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary) }
                        }
                    }
                }
            }
            when (stage) {
                is AttendanceFlow.Stage.Failed -> {
                    val f = stage.failure
                    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                        Row(
                            Modifier.fillMaxWidth().background(EKColor.errorSoft, RoundedCornerShape(EKRadius.sm)).padding(EKSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SFIcon("exclamationmark.triangle.fill", 20.dp, EKColor.error)
                            Text(f.message, style = EKFont.body, color = EKColor.textPrimary, modifier = Modifier.testTag("flowError"))
                        }
                        if (f.opensSettings) PrimaryButton(L("common.openSettings"), icon = "gear") { PermissionBridge.openAppSettings(context) }
                        if (f.opensEnrollment) PrimaryButton(L("faceSettings.enroll"), icon = "faceid") { showEnrollment = true }
                        if (f.canRetry) PrimaryButton(L("common.retry"), Modifier.testTag("flowRetry"), icon = "arrow.counterclockwise") { flow.retry() }
                        if (f.canRequestReview) {
                            Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                                if (flow.reviewSent) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SFIcon("checkmark.circle.fill", 17.dp, EKColor.success); Text(L("flow.review.sent"), style = EKFont.subheadline, color = EKColor.success) }
                                } else {
                                    Text(L("flow.review.title"), style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                                    Text(L("flow.review.hint"), style = EKFont.footnote, color = EKColor.textSecondary)
                                    Box(Modifier.fillMaxWidth().background(EKColor.surface, RoundedCornerShape(EKRadius.sm)).border(1.dp, EKColor.border, RoundedCornerShape(EKRadius.sm)).padding(10.dp)) {
                                        if (reviewComment.isEmpty()) Text(L("flow.review.placeholder"), style = EKFont.body, color = EKColor.textTertiary)
                                        BasicTextField(reviewComment, { reviewComment = it }, textStyle = EKFont.body.copy(color = EKColor.textPrimary), minLines = 2, maxLines = 4,
                                            cursorBrush = SolidColor(EKColor.brandBlue), modifier = Modifier.fillMaxWidth())
                                    }
                                    val ok = reviewComment.trimmed.length >= 5
                                    SecondaryButton(L("flow.review.send"), Modifier.then(if (ok) Modifier else Modifier.semantics { }), icon = "paperplane", kind = SecondaryKind.tonal, tint = if (ok) EKColor.brandBlue else EKColor.textTertiary) {
                                        if (ok) scope.launch { flow.requestReview(reviewComment) }
                                    }
                                }
                            }
                        }
                        SecondaryButton(L("common.close"), Modifier.testTag("flowClose"), kind = SecondaryKind.outline) { flow.reset() }
                    }
                }
                is AttendanceFlow.Stage.Done -> {
                    val rec = stage.record
                    val time = (if (flow.action == AttendanceAction.checkOut) rec.checkOut else rec.checkIn)?.let { EKFormat.time(it) } ?: "--:--"
                    Column(Modifier.fillMaxWidth().ekCard(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                        SFIcon("checkmark.seal.fill", 58.dp, EKColor.success)
                        Text(
                            if (flow.action == AttendanceAction.checkOut) L("flow.done.checkOut", time) else L("flow.done.checkIn", time),
                            style = EKFont.title3, color = EKColor.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.testTag("flowDone"),
                        )
                        Text(L("flow.done.server"), style = EKFont.footnote, color = EKColor.textSecondary, textAlign = TextAlign.Center)
                        if (rec.status == AttendanceStatus.late) StatusBadge(L("flow.lateBy", EKFormat.duration(rec.lateMinutes)), tone = BadgeTone.warning)
                        PrimaryButton(L("common.done"), Modifier.testTag("flowFinish"), icon = "checkmark") { flow.reset() }
                    }
                }
                else -> Text(L("flow.running.hint"), style = EKFont.footnote, color = EKColor.textSecondary)
            }
        }
    }
    if (showEnrollment) FullScreenCover({ showEnrollment = false }) { FaceEnrollmentFlowView(FaceFlowMode.settings) { showEnrollment = false } }
}

private fun stepDetail(flow: AttendanceFlow, step: AttendanceFlow.Step): String? = when (step) {
    AttendanceFlow.Step.location -> flow.fix?.let { L("flow.location.accuracy", it.accuracyM.roundToInt()) } ?: L("flow.location.hint")
    AttendanceFlow.Step.office -> flow.office?.let { L("flow.office.match", it.name, (flow.distance ?: 0.0).roundToInt()) }
    AttendanceFlow.Step.face -> if (flow.state(AttendanceFlow.Step.face) == AttendanceFlow.StepState.done) L("flow.face.verified") else null
    AttendanceFlow.Step.submit -> if (flow.state(AttendanceFlow.Step.submit) == AttendanceFlow.StepState.running) L("flow.submit.waiting") else null
    AttendanceFlow.Step.eligibility -> null
}

/** Where and how attendance is recorded — from the company's policy and offices (`GET me`). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AttendancePolicyCard(modifier: Modifier = Modifier) {
    val ctx = LocalContainer.current.session.context ?: return
    Column(modifier.fillMaxWidth().ekCard().testTag("attendancePolicyCard"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            SFIcon("location.circle.fill", 18.dp, EKColor.textPrimary)
            Text(L("policy.title"), style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
        }
        val p = ctx.attendancePolicy
        if (p != null) {
            Text(p.name, style = EKFont.footnote, color = EKColor.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (p.requireLocation) StatusBadge(L("policy.location"), tone = BadgeTone.info, icon = "location")
                if (p.requireFace) StatusBadge(L("policy.face"), tone = BadgeTone.info, icon = "faceid")
                if (!p.requireLocation && !p.requireFace) StatusBadge(L("policy.none"), tone = BadgeTone.neutral)
            }
        } else Text(L("apierr.no_attendance_policy"), style = EKFont.footnote, color = EKColor.warning)
        ctx.offices.filter { it.active }.forEach { o ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(20.dp)) { SFIcon("building.2", 18.dp, EKColor.brandBlue) }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(o.name, style = EKFont.subheadline, color = EKColor.textPrimary)
                    Text(L("policy.office.radius", o.address, o.radiusM.toInt()), style = EKFont.footnote, color = EKColor.textSecondary)
                }
            }
        }
        Text(L("policy.privacy"), style = EKFont.caption, color = EKColor.textTertiary)
    }
}
