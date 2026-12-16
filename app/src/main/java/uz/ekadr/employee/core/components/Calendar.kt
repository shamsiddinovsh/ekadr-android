package uz.ekadr.employee.core.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.BadgeTone
import java.time.Instant

/** One day (start == end) or a from–to range of days. */
class DatePeriod(start: Instant, end: Instant) {
    val start: Instant
    val end: Instant

    init {
        val a = start.startOfDay; val b = end.startOfDay
        this.start = minOf(a, b); this.end = maxOf(a, b)
    }

    val isSingleDay: Boolean get() = start.isSameDay(end)
    fun contains(date: Instant): Boolean { val d = date.startOfDay; return d >= start && d <= end }

    val days: List<Instant>
        get() {
            val out = mutableListOf<Instant>()
            var d = start
            while (d <= end) { out += d; d = d.addingDays(1) }
            return out
        }

    /** "14-dekabr 2026" or "14.12.2026 – 20.12.2026". */
    val title: String get() = if (isSingleDay) EKFormat.longDate(start) else "${EKFormat.shortDate(start)} – ${EKFormat.shortDate(end)}"

    override fun equals(other: Any?) = other is DatePeriod && other.start == start && other.end == end
    override fun hashCode() = start.hashCode() * 31 + end.hashCode()
}

@Composable
private fun WeekdayHeader(spacing: Dp) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
        WorkCalendar.weekDays(now()).forEach { d ->
            Text(
                EKFormat.weekdayShort(d), style = EKFont.captionMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                color = if (d.isWeekend) EKColor.textTertiary else EKColor.textSecondary,
            )
        }
    }
}

@Composable
private fun DayGrid(month: Instant, spacing: Dp, cell: @Composable RowScope.(Instant) -> Unit) {
    val grid = WorkCalendar.monthGrid(month)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        grid.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                week.forEach { d -> if (d != null) cell(d) else Spacer(Modifier.weight(1f).height(44.dp)) }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f).height(44.dp)) }
            }
        }
    }
}

/** Month grid calendar (Monday-first) with per-day tone markers and selection. */
@Composable
fun MonthCalendarView(
    month: Instant,
    selected: Instant,
    onSelect: (Instant) -> Unit,
    tone: (Instant) -> BadgeTone?,
    modifier: Modifier = Modifier,
    filled: (Instant) -> Boolean = { false },
    accessibilityText: (Instant) -> String = { "" },
    range: DatePeriod? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        WeekdayHeader(4.dp)
        DayGrid(month, 4.dp) { date ->
            val isSelected = range?.let { date.isSameDay(it.start) || date.isSameDay(it.end) } ?: date.isSameDay(selected)
            val inRange = !isSelected && (range?.contains(date) ?: false)
            val t = tone(date)
            val isFilled = filled(date)
            val shape = RoundedCornerShape(12.dp)
            val bg = when {
                isSelected -> Modifier.background(EKColor.actionBlue, shape)
                inRange -> Modifier.background(EKColor.blueSoft, shape)
                isFilled -> Modifier.background(t?.background ?: EKColor.surfaceMuted, shape)
                date.isToday -> Modifier.border(1.5.dp, EKColor.brandBlue, shape)
                else -> Modifier
            }
            val fg = when {
                isSelected -> Color.White
                inRange -> EKColor.logoBlue
                isFilled -> t?.foreground ?: EKColor.textPrimary
                date.isWeekend -> EKColor.textTertiary
                else -> EKColor.textPrimary
            }
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .then(bg)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(date); Haptics.selection() }
                    .semantics { contentDescription = "${EKFormat.longDate(date)}. ${accessibilityText(date)}"; this.selected = isSelected || inRange },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    EKFormat.dayNumber(date), color = fg, fontSize = 15.sp,
                    fontWeight = if (date.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                )
                Spacer(Modifier.height(3.dp))
                Box(Modifier.size(5.dp).background(if (isSelected) Color.White else (t?.accent ?: Color.Transparent), CircleShape))
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarLegend(items: List<Pair<String, BadgeTone>>, modifier: Modifier = Modifier) {
    FlowRow(modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm), verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        items.forEach { (title, tone) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).background(tone.accent, CircleShape))
                Text(title, style = EKFont.caption, color = EKColor.textSecondary)
            }
        }
    }
}

@Composable
internal fun SummaryBox(title: String, date: Instant?, active: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .background(if (active) EKColor.blueSoft else EKColor.surface, shape)
            .border(if (active) 1.5.dp else 1.dp, if (active) EKColor.brandBlue else EKColor.border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { selected = active },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = EKFont.caption, color = EKColor.textSecondary)
        Text(
            date?.let { EKFormat.shortDate(it) } ?: "—", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            color = if (date == null) EKColor.textTertiary else EKColor.textPrimary,
        )
    }
}

/**
 * Calendar sheet: tap one day for a single date, tap a second (later) day for a from–to range.
 * The month title opens a month / year chooser.
 */
@Composable
fun DatePeriodPickerSheet(
    initial: DatePeriod?,
    onDismiss: () -> Unit,
    tone: (Instant) -> BadgeTone? = { null },
    onApply: (DatePeriod) -> Unit,
) {
    var start by remember { mutableStateOf(initial?.start) }
    var end by remember { mutableStateOf(initial?.let { if (it.isSingleDay) null else it.end }) }
    var month by remember { mutableStateOf((initial?.start ?: now()).startOfMonth) }
    var choosingMonth by remember { mutableStateOf(false) }

    EKSheet(
        onDismiss = onDismiss,
        title = L("period.title"),
        leading = { d -> SheetAction(L("common.cancel")) { d() } },
        trailing = { _ -> SheetAction(L("common.clear"), enabled = start != null) { start = null; end = null } },
    ) { dismiss ->
        Column(Modifier.fillMaxWidth().padding(EKSpacing.page), verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryBox(L("form.from"), start, active = start == null, modifier = Modifier.weight(1f))
                SFIcon("arrow.right", 14.dp, EKColor.textTertiary)
                SummaryBox(L("form.to"), end, active = start != null && end == null, modifier = Modifier.weight(1f))
            }
            val shape = RoundedCornerShape(EKRadius.lg)
            Column(
                Modifier.fillMaxWidth().background(EKColor.surface, shape).border(1.dp, EKColor.border.copy(alpha = 0.7f), shape).padding(EKSpacing.md),
                verticalArrangement = Arrangement.spacedBy(EKSpacing.sm),
            ) {
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val rot by animateFloatAsState(if (choosingMonth) 90f else 0f, label = "chev")
                    Row(
                        Modifier.heightIn(min = 44.dp).clickable { choosingMonth = !choosingMonth }.testTag("periodMonthYear"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(if (choosingMonth) "${month.year}" else EKFormat.monthYear(month), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary)
                        SFIcon("chevron.right", 15.dp, EKColor.brandBlue, Modifier.rotate(rot))
                    }
                    Spacer(Modifier.weight(1f))
                    ArrowButton("chevron.left", if (choosingMonth) L("a11y.previousYear") else L("a11y.previousMonth")) {
                        month = month.addingMonths(if (choosingMonth) -12 else -1).startOfMonth
                    }
                    ArrowButton("chevron.right", if (choosingMonth) L("a11y.nextYear") else L("a11y.nextMonth")) {
                        month = month.addingMonths(if (choosingMonth) 12 else 1).startOfMonth
                    }
                }
                AnimatedContent(choosingMonth, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "chooser") { choosing ->
                    if (choosing) {
                        MonthChooser(month) { month = it; choosingMonth = false }
                    } else {
                        Column(
                            Modifier.pointerInput(Unit) {
                                var total = 0f
                                detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                                    if (kotlin.math.abs(total) > 60) month = month.addingMonths(if (total < 0) 1 else -1).startOfMonth
                                }) { _, dx -> total += dx }
                            },
                            verticalArrangement = Arrangement.spacedBy(EKSpacing.xs),
                        ) {
                            WeekdayHeader(0.dp)
                            DayGrid(month, 0.dp) { date ->
                                val isStart = start?.let { date.isSameDay(it) } ?: false
                                val isEnd = end?.let { date.isSameDay(it) } ?: false
                                val period = start?.let { DatePeriod(it, end ?: it) }
                                val inRange = end != null && (period?.contains(date) ?: false)
                                val isEdge = isStart || isEnd
                                Box(
                                    Modifier.weight(1f).heightIn(min = 44.dp)
                                        .clickable {
                                            Haptics.selection()
                                            val s = start
                                            if (s != null && end == null && date.startOfDay > s.startOfDay) end = date.startOfDay
                                            else { start = date.startOfDay; end = null }
                                        }
                                        .semantics { contentDescription = EKFormat.longDate(date); selected = isEdge || inRange },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (inRange) {
                                        Row(Modifier.fillMaxWidth().height(40.dp)) {
                                            Box(Modifier.weight(1f).fillMaxHeight().background(if (isStart) Color.Transparent else EKColor.blueSoft))
                                            Box(Modifier.weight(1f).fillMaxHeight().background(if (isEnd) Color.Transparent else EKColor.blueSoft))
                                        }
                                    }
                                    if (isEdge) {
                                        Box(Modifier.size(42.dp).shadow(4.dp, RoundedCornerShape(12.dp), spotColor = EKColor.logoBlue.copy(alpha = 0.3f)).background(EKColor.brandGradient, RoundedCornerShape(12.dp)))
                                    } else if (date.isToday) {
                                        Box(Modifier.size(42.dp).border(1.5.dp, EKColor.brandBlue, RoundedCornerShape(12.dp)))
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            EKFormat.dayNumber(date), fontSize = 15.sp,
                                            fontWeight = if (isEdge || date.isToday) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                isEdge -> Color.White
                                                inRange -> EKColor.logoBlue
                                                date.isWeekend -> EKColor.textTertiary
                                                else -> EKColor.textPrimary
                                            },
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Box(Modifier.size(4.dp).background(if (isEdge) Color.White.copy(alpha = 0.9f) else (tone(date)?.accent ?: Color.Transparent), CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(L("period.hint"), style = EKFont.footnote, color = EKColor.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            PrimaryButton(L("common.done"), isEnabled = start != null, modifier = Modifier.testTag("periodDone")) {
                val s = start ?: return@PrimaryButton
                onApply(DatePeriod(s, end ?: s))
                dismiss()
            }
        }
    }
}

@Composable
private fun ArrowButton(icon: String, label: String, action: () -> Unit) {
    Box(Modifier.size(40.dp, 44.dp).clickable(onClick = action).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        SFIcon(icon, 20.dp, EKColor.brandBlue)
    }
}

@Composable
private fun MonthChooser(month: Instant, onPick: (Instant) -> Unit) {
    var shown by remember { mutableStateOf(month) }
    LaunchedEffect(month) { shown = month }
    val year = shown.year
    val current = shown.month
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        val nowYear = now().year
        val years = ((nowYear - 10)..(nowYear + 5)).toList()
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = (years.indexOf(year) - 2).coerceAtLeast(0))
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
            items(years) { y ->
                val sel = y == year
                Text(
                    "$y", fontSize = 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (sel) EKColor.brandBlue else EKColor.textSecondary,
                    modifier = Modifier
                        .height(36.dp)
                        .background(if (sel) EKColor.blueSoft else Color.Transparent, CircleShape)
                        .border(if (sel) 1.2.dp else 1.dp, if (sel) EKColor.brandBlue else EKColor.border, CircleShape)
                        .clickable { Haptics.selection(); shown = dateOf(y, current, 1) }
                        .padding(horizontal = 14.dp)
                        .wrapContentHeight(),
                )
            }
        }
        (1..12).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { m ->
                    val date = dateOf(year, m, 1)
                    val sel = m == current
                    val isNow = date.isSameMonth(now())
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier.weight(1f).heightIn(min = 46.dp)
                            .then(if (sel) Modifier.background(EKColor.brandGradient, shape) else Modifier.background(EKColor.surfaceMuted, shape))
                            .then(if (isNow && !sel) Modifier.border(1.2.dp, EKColor.brandBlue, shape) else Modifier)
                            .clickable { Haptics.selection(); onPick(date) }
                            .semantics { selected = sel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            EKFormat.monthName(date).replaceFirstChar { it.titlecase(uz.ekadr.employee.core.l10n.Localizer.language.locale) },
                            fontSize = 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                            color = if (sel) Color.White else if (isNow) EKColor.brandBlue else EKColor.textPrimary,
                        )
                    }
                }
            }
        }
    }
}
