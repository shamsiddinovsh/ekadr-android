package uz.ekadr.employee.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.data.model.AttendanceRecord
import uz.ekadr.employee.data.model.ShiftTemplate
import uz.ekadr.employee.data.model.WorkState
import uz.ekadr.employee.feature.attendance.AttendanceAction
import java.time.Instant

/** Current time, ticking every second (iOS `TimelineView(.periodic(by: 1))`). */
@Composable
fun rememberNow(periodMs: Long = 1000): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) { delay(periodMs - System.currentTimeMillis() % periodMs); now = Instant.now() }
    }
    return now
}

/** Blue hero card with live clock, current status, progress ring and the main attendance action. */
@Composable
fun AttendanceCard(
    workState: WorkState,
    record: AttendanceRecord?,
    shift: ShiftTemplate?,
    isWorkday: Boolean,
    pendingAction: AttendanceAction?,
    modifier: Modifier = Modifier,
    showsMetrics: Boolean = true,
    onBreak: (() -> Unit)? = null,
    onPrimary: () -> Unit,
) {
    val now = rememberNow()
    val worked = record?.workedMinutes(now) ?: 0
    val expected = record?.expectedMinutes ?: shift?.expectedMinutes ?: 480
    val remaining = maxOf(0, expected - worked)
    val progress = if (expected > 0) worked.toDouble() / expected else if (worked > 0) 1.0 else 0.0

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HeroCard(now, progress, workState, record, shift, isWorkday, pendingAction, onPrimary, onBreak)
        if (showsMetrics) MetricsCard(workState, record, worked, remaining)
    }
}

@Composable
private fun HeroCard(
    now: Instant, progress: Double, workState: WorkState, record: AttendanceRecord?, shift: ShiftTemplate?, isWorkday: Boolean,
    pendingAction: AttendanceAction?, onPrimary: () -> Unit, onBreak: (() -> Unit)?,
) {
    val statusColor = when (workState) {
        WorkState.notStarted -> EKColor.warning
        WorkState.working -> EKColor.success
        WorkState.onBreak -> hex(0xBFD0FF)
        WorkState.finished -> Color.White.copy(alpha = 0.6f)
    }
    val primaryTitle = when (workState) {
        WorkState.notStarted -> L("attendance.action.checkIn")
        WorkState.working, WorkState.onBreak -> L("attendance.action.checkOut")
        WorkState.finished -> L("attendance.action.finished")
    }
    val primaryIcon = when (workState) {
        WorkState.notStarted -> "play.fill"
        WorkState.working, WorkState.onBreak -> "stop.fill"
        WorkState.finished -> "checkmark"
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().ekShadow(shape = shape).background(EKColor.heroGradient, shape)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(9.dp).background(statusColor, CircleShape))
                    Text(workState.title, fontSize = 15.sp, color = Color.White.copy(alpha = 0.92f))
                }
                Text(
                    EKFormat.time(now), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    style = TextStyle(fontFeatureSettings = "tnum"), lineHeight = 40.sp,
                    modifier = Modifier.semantics { contentDescription = L("a11y.currentTime", EKFormat.time(now)) },
                )
                if (shift != null) {
                    Text(
                        if (isWorkday) L("attendance.shift", shift.timeRange) else L("schedule.kind.weekend"),
                        fontSize = 15.sp, color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
            Spacer(Modifier.width(EKSpacing.xs))
            Box(
                Modifier.size(66.dp).semantics { contentDescription = L("a11y.progress", EKFormat.percent(minOf(progress, 1.0))) },
                contentAlignment = Alignment.Center,
            ) {
                ProgressRing(progress, Modifier.fillMaxSize(), lineWidth = 8.dp, track = Color.White.copy(alpha = 0.22f), tint = Color.White)
                SFIcon("checkmark", 28.dp, Color.White.copy(alpha = if (workState == WorkState.notStarted) 0.35f else 1f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            val finished = workState == WorkState.finished
            val btnShape = RoundedCornerShape(12.dp)
            val fg = if (finished) Color.White.copy(alpha = 0.85f) else EKColor.logoBlueDeep
            Row(
                Modifier.weight(1f).heightIn(min = 46.dp)
                    .ekPressable(enabled = !finished && pendingAction == null) { Haptics.tap(); onPrimary() }
                    .background(if (finished) Color.White.copy(alpha = 0.16f) else Color.White, btnShape)
                    .testTag("attendancePrimaryAction"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pendingAction == AttendanceAction.checkIn || pendingAction == AttendanceAction.checkOut) {
                    CircularProgressIndicator(color = EKColor.logoBlueDeep, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else SFIcon(primaryIcon, 17.dp, fg)
                Spacer(Modifier.width(10.dp))
                Text(primaryTitle, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = fg)
            }
            if (onBreak != null && (workState == WorkState.working || workState == WorkState.onBreak) && record?.breakEnd == null) {
                Box(
                    Modifier.size(52.dp, 46.dp)
                        .ekPressable(enabled = pendingAction == null) { Haptics.tap(); onBreak() }
                        .background(Color.White.copy(alpha = 0.18f), btnShape)
                        .testTag("attendanceBreakAction")
                        .semantics { contentDescription = if (workState == WorkState.onBreak) L("attendance.action.endBreak") else L("attendance.action.startBreak") },
                    contentAlignment = Alignment.Center,
                ) {
                    if (pendingAction == AttendanceAction.startBreak || pendingAction == AttendanceAction.endBreak) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else SFIcon(if (workState == WorkState.onBreak) "play.circle.fill" else "cup.and.saucer.fill", 21.dp, Color.White)
                }
            }
        }
    }
}

/** "0 soat" for an empty value (as in the design), otherwise the compact duration. */
private fun hours(minutes: Int) = if (minutes == 0) L("duration.h", 0) else EKFormat.duration(minutes)

@Composable
private fun MetricsCard(workState: WorkState, record: AttendanceRecord?, worked: Int, remaining: Int) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().background(EKColor.panelTint, shape).border(1.dp, EKColor.panelBorder, shape).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Metric("clock", L("attendance.metric.workTime"), hours(worked), Modifier.weight(1f))
        Box(Modifier.width(1.dp).height(30.dp).background(EKColor.panelBorder))
        if (workState == WorkState.finished) {
            Metric("calendar", L("attendance.metric.checkOut"), record?.checkOut?.let { EKFormat.time(it) } ?: "--:--", Modifier.weight(1f))
        } else {
            Metric("calendar", L("attendance.metric.timeLeft"), hours(remaining), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Metric(icon: String, title: String, value: String, modifier: Modifier) {
    Row(
        modifier.padding(horizontal = 12.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            val k = EK3DKind.forSymbol(icon)
            if (k != null) EK3DIcon(k, 42.dp) else EKSymbol(icon, 28.dp, EKColor.logoBlue)
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            FitText(title, TextStyle(fontSize = 13.sp), EKColor.textSecondary, minScale = 0.75f)
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, maxLines = 1)
        }
    }
}
