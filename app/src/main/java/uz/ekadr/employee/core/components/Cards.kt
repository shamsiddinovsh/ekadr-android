package uz.ekadr.employee.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.data.model.AppNotification
import uz.ekadr.employee.data.model.BadgeTone
import uz.ekadr.employee.data.model.EmployeeRequest

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, actionTitle: String? = null, action: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = EKFont.headline, color = EKColor.textPrimary, modifier = Modifier.weight(1f).semantics { heading() })
        if (actionTitle != null && action != null) LinkButton(actionTitle, action = action)
    }
}

@Composable
fun StatisticCard(title: String, value: String, icon: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.info, subtitle: String? = null) {
    Column(
        modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm + 2.dp, radius = EKRadius.md).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        IconTile(icon, tone = tone, size = 32.dp)
        Text(value, style = EKFont.metricSmall, color = EKColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title, style = EKFont.footnote, color = EKColor.textSecondary, maxLines = 2)
        subtitle?.let { Text(it, style = EKFont.caption, color = tone.foreground) }
    }
}

/** Small coloured dot + label (status in lists). */
@Composable
fun StatusDotLabel(text: String, tone: BadgeTone, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).background(tone.accent, CircleShape))
        Text(text, style = EKFont.captionMedium, color = tone.foreground, maxLines = 1)
    }
}

@Composable
fun RequestCard(request: EmployeeRequest, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.ekPressable(scale = 0.99f) { Haptics.tap(); onClick() } else Modifier)
            .ekCard(padding = EKSpacing.sm + 2.dp, radius = EKRadius.md)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        val k = EK3DKind.forGlyph(request.type.glyph)
        if (k != null) EK3DIcon(k, 44.dp) else GlyphTile(request.type.glyph, 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(request.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(request.summary, style = EKFont.footnote, color = EKColor.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusDotLabel(request.status.title, request.status.tone)
                Text(EKFormat.relative(request.createdAt), style = EKFont.caption, color = EKColor.textTertiary, maxLines = 1)
            }
        }
        SFIcon("chevron.right", 16.dp, EKColor.textTertiary)
    }
}

@Composable
fun NotificationCard(notification: AppNotification, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .background(EKColor.panelTint, shape)
            .border(1.dp, EKColor.panelBorder, shape)
            .padding(14.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val k = EK3DKind.forSymbol(notification.category.icon)
        if (k != null) EK3DIcon(k, 44.dp) else IconTile(notification.category.icon, tone = notification.category.tone, size = 44.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    notification.title, fontSize = 16.sp, lineHeight = 21.sp,
                    fontWeight = if (notification.isRead) FontWeight.Medium else FontWeight.SemiBold,
                    color = EKColor.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (!notification.isRead) {
                    Spacer(Modifier.width(EKSpacing.xs))
                    Box(Modifier.padding(top = 6.dp).size(9.dp).background(EKColor.brandBlue, CircleShape))
                }
            }
            Text(notification.message, fontSize = 14.sp, lineHeight = 19.sp, color = EKColor.textPrimary.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(EKFormat.relative(notification.date), fontSize = 13.sp, color = EKColor.textTertiary)
        }
    }
}

// MARK: - Timeline

data class TimelineItem(
    val title: String,
    val subtitle: String? = null,
    val trailing: String? = null,
    val detail: String? = null,
    val state: State,
) {
    enum class State { done, current, upcoming, failed }
}

/** Vertical timeline (today's schedule, request status history). */
@Composable
fun ScheduleTimeline(items: List<TimelineItem>, modifier: Modifier = Modifier) {
    fun color(s: TimelineItem.State) = when (s) {
        TimelineItem.State.done -> EKColor.teal
        TimelineItem.State.current -> EKColor.brandBlue
        TimelineItem.State.upcoming -> EKColor.panelBorder
        TimelineItem.State.failed -> EKColor.error
    }
    Column(modifier) {
        items.forEachIndexed { index, item ->
            val last = index == items.size - 1
            Row(Modifier.height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(22.dp).background(if (item.state == TimelineItem.State.upcoming) EKColor.surface else color(item.state), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (item.state) {
                            TimelineItem.State.done -> SFIcon("checkmark", 12.dp, Color.White)
                            TimelineItem.State.failed -> SFIcon("xmark", 12.dp, Color.White)
                            TimelineItem.State.current -> Box(Modifier.size(8.dp).background(Color.White, CircleShape))
                            TimelineItem.State.upcoming -> Box(Modifier.size(12.dp).border(2.dp, EKColor.textTertiary.copy(alpha = 0.5f), CircleShape))
                        }
                    }
                    if (!last) {
                        Box(
                            Modifier.width(2.dp).weight(1f).heightIn(min = 26.dp)
                                .background(if (item.state == TimelineItem.State.done) EKColor.teal.copy(alpha = 0.5f) else EKColor.panelBorder)
                        )
                    }
                }
                Column(Modifier.weight(1f).padding(bottom = if (!last) EKSpacing.sm else 0.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row {
                        Text(
                            item.title, style = EKFont.subheadlineMedium, modifier = Modifier.weight(1f),
                            color = if (item.state == TimelineItem.State.upcoming) EKColor.textSecondary else EKColor.textPrimary,
                        )
                        item.trailing?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary, textAlign = TextAlign.End) }
                    }
                    item.subtitle?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary) }
                    item.detail?.let {
                        Text(
                            it, style = EKFont.footnote, color = EKColor.textPrimary,
                            modifier = Modifier.padding(top = 4.dp).fillMaxWidth().background(EKColor.surface, RoundedCornerShape(EKRadius.xs)).padding(EKSpacing.xs),
                        )
                    }
                }
            }
        }
    }
}

/** Key–value row for detail screens. */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, icon: String? = null, valueColor: Color = EKColor.textPrimary) {
    // One line when label and value fit side by side (on narrow phones too),
    // otherwise the value moves under the label instead of wrapping mid-word.
    Layout(
        content = {
            if (icon != null) Box { EKSymbol(icon, 20.dp, EKColor.textSecondary) }
            Text(label, style = EKFont.subheadline, color = EKColor.textSecondary)
            SelectionContainer { Text(value, style = EKFont.subheadlineMedium, color = valueColor) }
        },
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
    ) { measurables, constraints ->
        val gap = EKSpacing.sm.roundToPx()
        val minSpacer = EKSpacing.md.roundToPx()
        val stackGap = 2.dp.roundToPx()
        val iconP = if (icon != null) measurables[0].measure(Constraints()) else null
        val labelM = measurables[measurables.size - 2]
        val valueM = measurables.last()
        val lead = iconP?.let { it.width + gap } ?: 0
        val labelW = labelM.maxIntrinsicWidth(Constraints.Infinity)
        val valueW = valueM.maxIntrinsicWidth(Constraints.Infinity)
        val oneLine = lead + labelW + gap * 2 + minSpacer + valueW
        val maxW = constraints.maxWidth
        if (!constraints.hasBoundedWidth || oneLine <= maxW) {
            val l = labelM.measure(Constraints(maxWidth = labelW))
            val v = valueM.measure(Constraints(maxWidth = valueW))
            val w = if (constraints.hasBoundedWidth) maxW else oneLine
            val h = maxOf(iconP?.height ?: 0, l.height, v.height).coerceAtLeast(constraints.minHeight)
            layout(w, h) {
                iconP?.place(0, (h - iconP.height) / 2)
                l.place(lead, (h - l.height) / 2)
                v.place(w - v.width, (h - v.height) / 2)
            }
        } else {
            val textW = (maxW - lead).coerceAtLeast(0)
            val l = labelM.measure(Constraints(maxWidth = textW))
            val v = valueM.measure(Constraints(maxWidth = textW))
            val h = maxOf(iconP?.height ?: 0, l.height + stackGap + v.height).coerceAtLeast(constraints.minHeight)
            layout(maxW, h) {
                iconP?.place(0, 0)
                l.place(lead, 0)
                v.place(lead, l.height + stackGap)
            }
        }
    }
}

/** Tappable navigation row with icon tile and chevron. */
@Composable
fun NavigationRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: String = "",
    tone: BadgeTone = BadgeTone.info,
    value: String? = null,
    badge: Int = 0,
    destructive: Boolean = false,
    glyph: EKGlyph? = null,
    icon3D: EK3DKind? = null,
    action: () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = EKIconSize.touch)
            .ekPressable(scale = 0.99f) { Haptics.tap(); action() }
            .padding(vertical = 6.dp)
            .testTag(title),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val auto3D = if (glyph == null) EK3DKind.forSymbol(icon) else null
        when {
            icon3D != null -> EK3DIcon(icon3D, 38.dp)
            auto3D != null -> EK3DIcon(auto3D, 38.dp)
            glyph != null -> GlyphTile(glyph, 36.dp, destructive)
            else -> IconTile(icon, tone = if (destructive) BadgeTone.error else tone, size = 36.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 16.sp, lineHeight = 21.sp, color = if (destructive) EKColor.error else EKColor.textPrimary)
            subtitle?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        value?.let { Text(it, style = EKFont.subheadline, color = EKColor.textSecondary, maxLines = 1) }
        if (badge > 0) {
            Text(
                "$badge", style = EKFont.captionMedium, color = Color.White,
                modifier = Modifier.background(EKColor.error, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        if (!destructive) SFIcon("chevron.right", 18.dp, EKColor.textSecondary)
    }
}

/** Builder for `ListGroup` rows (dividers are drawn between them). */
class ListGroupScope {
    internal val rows = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) { rows += content }
}

/** Tinted rounded group with dividers between rows. */
@Composable
fun ListGroup(modifier: Modifier = Modifier, build: ListGroupScope.() -> Unit) {
    val rows = ListGroupScope().apply(build).rows
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(EKColor.panelTint, shape)
            .border(1.dp, EKColor.panelBorder, shape)
            .padding(horizontal = EKSpacing.md, vertical = EKSpacing.xxs)
    ) {
        rows.forEachIndexed { i, row ->
            row()
            if (i < rows.size - 1) HorizontalDivider(Modifier.padding(start = 50.dp), thickness = 0.5.dp, color = EKColor.panelBorder)
        }
    }
}
