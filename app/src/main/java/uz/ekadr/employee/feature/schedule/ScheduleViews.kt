package uz.ekadr.employee.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.attendance.MonthSwitcher
import uz.ekadr.employee.feature.auth.LoadState
import java.time.Instant

private enum class ScheduleMode { day, week, month }

@Composable
fun ScheduleView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val schedule = c.schedule
    val attendance = c.attendance
    var mode by remember { mutableStateOf(ScheduleMode.week) }
    var selected by remember { mutableStateOf(Instant.now().startOfDay) }
    var month by remember { mutableStateOf(Instant.now().startOfMonth) }
    var range by remember { mutableStateOf<DatePeriod?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { attendance.load(); c.requests.load() }
    LaunchedEffect(selected) { if (!selected.isSameMonth(month)) month = selected.startOfMonth }
    fun record(d: Instant) = attendance.records.firstOrNull { it.date.isSameDay(d) }

    EKScreen(
        L("schedule.title"), onBack,
        actions = {
            Text(
                L("common.today"), style = EKFont.body, color = EKColor.brandBlue,
                modifier = Modifier.ekPressable { range = null; selected = Instant.now().startOfDay; month = Instant.now().startOfMonth }.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        },
        contentPadding = PaddingValues(start = EKSpacing.page, end = EKSpacing.page, top = EKSpacing.md, bottom = EKSpacing.xl),
    ) {
        EKSegmentedControl(ScheduleMode.entries, mode, { mode = it }, { L("schedule.mode.${it.name}") })
        if (attendance.state == LoadState.Loading && schedule.shift == null) {
            LoadingView(rows = 3)
        } else when (mode) {
            ScheduleMode.day -> Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NavCircle("chevron.left", L("a11y.previousDay")) { selected = selected.addingDays(-1) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(EKFormat.weekday(selected), style = EKFont.subheadline, color = EKColor.textSecondary)
                        Text(EKFormat.longDate(selected), style = EKFont.headline, color = EKColor.textPrimary)
                    }
                    NavCircle("chevron.right", L("a11y.nextDay")) { selected = selected.addingDays(1) }
                }
                ScheduleDayCard(schedule.day(selected), record(selected))
            }
            ScheduleMode.week -> {
                val days = WorkCalendar.weekDays(selected)
                Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NavCircle("chevron.left", L("a11y.previousWeek")) { selected = selected.addingDays(-7) }
                        Text("${EKFormat.dayMonthShort(days.first())} – ${EKFormat.dayMonthShort(days.last())}", style = EKFont.headline, color = EKColor.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        NavCircle("chevron.right", L("a11y.nextWeek")) { selected = selected.addingDays(7) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        days.forEach { d ->
                            val day = schedule.day(d)
                            val isSel = d.isSameDay(selected)
                            val shape = RoundedCornerShape(EKRadius.sm)
                            val fg = if (isSel) Color.White else if (day.kind == DayKind.workday) EKColor.textPrimary else EKColor.textSecondary
                            Column(
                                Modifier.weight(1f).heightIn(min = 66.dp)
                                    .background(if (isSel) EKColor.actionBlue else EKColor.surface, shape)
                                    .border(1.dp, if (d.isToday && !isSel) EKColor.brandBlue else if (isSel) Color.Transparent else EKColor.border.copy(alpha = 0.7f), shape)
                                    .ekPressable(scale = 1f) { selected = d }
                                    .semantics(mergeDescendants = true) { contentDescription = "${EKFormat.weekday(d)}, ${EKFormat.dayMonth(d)}, ${day.kind.title}" },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            ) {
                                Text(EKFormat.weekdayShort(d), style = EKFont.caption, color = fg)
                                Text(EKFormat.dayNumber(d), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = fg)
                                Box(Modifier.size(5.dp).background(if (isSel) Color.White else day.kind.tone.accent, CircleShape))
                            }
                        }
                    }
                    DayList(days)
                }
            }
            ScheduleMode.month -> {
                val r = range
                val stats = if (r != null) {
                    val kinds = r.days.map { schedule.day(it).kind }
                    uz.ekadr.employee.feature.requests.ScheduleStore.MonthStats(
                        kinds.count { it == DayKind.workday }, kinds.count { it == DayKind.weekend }, kinds.count { it == DayKind.holiday }, kinds.count { it == DayKind.leave },
                    )
                } else schedule.monthStats(month)
                Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                    MonthSwitcher(month, { month = it }, onTitleTap = { showPicker = true })
                    if (r != null) RangeChip(r) { range = null }
                    Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                        MonthCalendarView(
                            month, selected, { selected = it; range = null },
                            tone = { schedule.day(it).kind.tone },
                            filled = { schedule.day(it).kind.let { k -> k == DayKind.leave || k == DayKind.holiday } },
                            accessibilityText = { schedule.day(it).kind.title },
                            range = r,
                        )
                        CalendarLegend(listOf(
                            L("schedule.kind.workday") to BadgeTone.teal, L("schedule.kind.weekend") to BadgeTone.neutral,
                            L("schedule.kind.holiday") to BadgeTone.warning, L("schedule.kind.leave") to BadgeTone.info,
                        ))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                        MonthStat("${stats.work}", L("schedule.stat.work"), BadgeTone.teal, Modifier.weight(1f))
                        MonthStat("${stats.rest}", L("schedule.stat.rest"), BadgeTone.neutral, Modifier.weight(1f))
                        MonthStat("${stats.holidays}", L("schedule.stat.holidays"), BadgeTone.warning, Modifier.weight(1f))
                        MonthStat("${stats.leave}", L("schedule.stat.leave"), BadgeTone.info, Modifier.weight(1f))
                    }
                    if (r != null) DayList(r.days) else ScheduleDayCard(schedule.day(selected), record(selected))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            SectionHeader(L("schedule.upcomingHolidays"))
            val list = schedule.upcomingHolidays()
            Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm)) {
                list.forEachIndexed { i, d ->
                    Row(Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                        IconTile("star.fill", tone = BadgeTone.warning, size = 36.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(d.holidayName ?: "", style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                            Text("${EKFormat.longDate(d.date)} · ${EKFormat.weekday(d.date)}", style = EKFont.caption, color = EKColor.textSecondary)
                        }
                    }
                    if (i < list.size - 1) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                }
            }
            Text(L("schedule.holidaysNote"), style = EKFont.caption, color = EKColor.textTertiary)
        }
        SecondaryButton(L("schedule.requestChange"), Modifier.testTag("requestShiftChange"), icon = "arrow.left.arrow.right", kind = SecondaryKind.tonal) {
            c.router.push(Route.RequestForm(RequestType.shiftChange, if (selected > Instant.now()) selected else WorkCalendar.nextWorkday(Instant.now())))
        }
    }
    if (showPicker) {
        DatePeriodPickerSheet(range ?: DatePeriod(selected, selected), { showPicker = false }, tone = { schedule.day(it).kind.tone }) { p ->
            selected = p.start; month = p.start.startOfMonth; range = if (p.isSingleDay) null else p
            showPicker = false
        }
    }
}

@Composable
private fun DayList(days: List<Instant>) {
    val c = LocalContainer.current
    Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm)) {
        days.forEachIndexed { i, d ->
            WeekRow(c.schedule.day(d), Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.ShiftDetail(d)) })
            if (i < days.size - 1) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
        }
    }
}

@Composable
private fun WeekRow(day: ScheduleDay, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(EKFormat.weekday(day.date), style = EKFont.subheadlineMedium, color = if (day.date.isToday) EKColor.brandBlue else EKColor.textPrimary)
            Text(EKFormat.dayMonth(day.date), style = EKFont.caption, color = EKColor.textSecondary)
        }
        val shift = day.shift
        if (shift != null) Text(shift.timeRange, style = EKFont.subheadline.copy(fontWeight = FontWeight.SemiBold), color = EKColor.textPrimary)
        else StatusBadge(day.holidayName ?: day.kind.title, tone = day.kind.tone)
        SFIcon("chevron.right", 12.dp, EKColor.textTertiary)
    }
}

@Composable
private fun RangeChip(r: DatePeriod, onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(EKColor.blueSoft, RoundedCornerShape(EKRadius.md)).padding(start = EKSpacing.md, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        SFIcon("calendar", 17.dp, EKColor.logoBlue)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(L("period.selected"), style = EKFont.caption, color = EKColor.textSecondary)
            Text("${r.title} · ${LPlural("unit.day", r.days.size)}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, maxLines = 1)
        }
        Box(Modifier.size(44.dp).ekPressable(onClick = onClear).testTag("clearRange").semantics { contentDescription = L("period.clear") }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(30.dp).background(EKColor.surface, CircleShape), contentAlignment = Alignment.Center) { SFIcon("xmark", 12.dp, EKColor.textSecondary) }
        }
    }
}

@Composable
private fun MonthStat(value: String, title: String, tone: BadgeTone, modifier: Modifier) {
    Column(
        modifier.background(tone.background, RoundedCornerShape(EKRadius.sm)).padding(vertical = EKSpacing.sm).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tone.foreground)
        Text(title, style = EKFont.caption, color = EKColor.textSecondary, maxLines = 1)
    }
}

@Composable
private fun NavCircle(icon: String, label: String, action: () -> Unit) {
    Box(
        Modifier.size(44.dp).background(EKColor.surface, CircleShape).border(1.dp, EKColor.border, CircleShape).ekPressable(onClick = action).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { SFIcon(icon, 15.dp, EKColor.brandBlue) }
}

/** Details of one schedule day: kind, shift times, break, location and actual attendance. */
@Composable
fun ScheduleDayCard(day: ScheduleDay, record: AttendanceRecord?) {
    Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(EKFormat.weekday(day.date), style = EKFont.headline, color = EKColor.textPrimary)
                Text(EKFormat.longDate(day.date), style = EKFont.footnote, color = EKColor.textSecondary)
            }
            StatusBadge(day.kind.title, tone = day.kind.tone)
        }
        val shift = day.shift
        if (shift != null) {
            Column {
                InfoRow(L("schedule.shift"), shift.name, icon = "sun.max")
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("schedule.hours"), shift.timeRange, icon = "clock")
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("schedule.break"), shift.breakRange, icon = "cup.and.saucer")
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("schedule.duration"), EKFormat.duration(shift.expectedMinutes), icon = "hourglass")
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("schedule.location"), shift.location, icon = "mappin.and.ellipse")
            }
            val ci = record?.checkIn
            if (record != null && ci != null) {
                Row(
                    Modifier.fillMaxWidth().background(record.status.tone.background, RoundedCornerShape(EKRadius.sm)).padding(EKSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
                ) {
                    SFIcon(record.status.icon, 17.dp, record.status.tone.accent)
                    Text(L("schedule.actualRange", EKFormat.time(ci), record.checkOut?.let { EKFormat.time(it) } ?: "…"), style = EKFont.footnote, color = EKColor.textPrimary)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                IconTile(
                    when (day.kind) { DayKind.holiday -> "star.fill"; DayKind.leave -> "beach.umbrella.fill"; else -> "moon.zzz.fill" },
                    tone = day.kind.tone,
                )
                Text(day.holidayName ?: L("schedule.noWork"), style = EKFont.subheadline, color = EKColor.textSecondary)
            }
        }
    }
}

@Composable
fun ShiftDetailView(date: Instant, onBack: () -> Unit) {
    val c = LocalContainer.current
    val day = c.schedule.day(date)
    val record = c.attendance.records.firstOrNull { it.date.isSameDay(date) }
    EKScreen(L("schedule.shiftDetail"), onBack) {
        ScheduleDayCard(day, record)
        day.leaveRequestId?.let { id ->
            SecondaryButton(L("schedule.openLeaveRequest"), icon = "doc.text", kind = SecondaryKind.tonal) { c.router.push(Route.RequestDetail(id)) }
        }
        if (day.kind == DayKind.workday) {
            if (date.startOfDay > Instant.now().startOfDay) {
                Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    SectionHeader(L("schedule.actions"))
                    NavigationRow(L("request.type.shiftChange"), subtitle = L("request.type.shiftChange.hint"), icon = "arrow.left.arrow.right", tone = BadgeTone.warning) {
                        c.router.push(Route.RequestForm(RequestType.shiftChange, date))
                    }
                    NavigationRow(L("request.type.timeOff"), subtitle = L("request.type.timeOff.hint"), icon = "clock.arrow.circlepath", tone = BadgeTone.warning) {
                        c.router.push(Route.RequestForm(RequestType.timeOff, date))
                    }
                }
            } else if (record != null) {
                SecondaryButton(L("schedule.openAttendance"), icon = "clock", kind = SecondaryKind.tonal) { c.router.push(Route.AttendanceDetail(record.id)) }
            }
        }
    }
}
