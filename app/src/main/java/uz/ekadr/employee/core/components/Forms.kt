package uz.ekadr.employee.core.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.Attachment
import uz.ekadr.employee.data.model.BadgeTone
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

/** Label + content + validation message wrapper used by every form control. */
@Composable
fun FormField(
    label: String,
    modifier: Modifier = Modifier,
    isOptional: Boolean = false,
    error: String? = null,
    hint: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary)
            if (isOptional) Text("(${L("form.optional")})", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = EKColor.textPrimary)
        }
        content()
        if (error != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SFIcon("exclamationmark.circle.fill", 15.dp, EKColor.error)
                Text(error, style = EKFont.footnote, color = EKColor.error)
            }
        } else if (hint != null) {
            Text(hint, style = EKFont.footnote, color = EKColor.textSecondary)
        }
    }
}

/** Shared field chrome. */
fun Modifier.fieldBackground(hasError: Boolean = false, isFocused: Boolean = false): Modifier {
    val shape = RoundedCornerShape(12.dp)
    return this
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .background(EKColor.surface, shape)
        .border(
            if (isFocused || hasError) 1.5.dp else 1.dp,
            if (hasError) EKColor.error else if (isFocused) EKColor.brandBlue else EKColor.border,
            shape,
        )
        .padding(horizontal = EKSpacing.md)
}

@Composable
fun CustomTextField(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    icon: String? = null,
    error: String? = null,
    hint: String? = null,
    isOptional: Boolean = false,
    isSecure: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    imeAction: ImeAction = ImeAction.Next,
    accessibilityID: String? = null,
    onSubmit: () -> Unit = {},
) {
    var revealed by remember { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = LocalFocusManager.current
    FormField(label, modifier, isOptional, error, hint) {
        Row(Modifier.fieldBackground(error != null, focused), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            if (icon != null) EKSymbol(icon, 21.dp, if (focused) EKColor.brandBlue else EKColor.textTertiary)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = EKFont.body, color = EKColor.textTertiary, maxLines = 1)
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    singleLine = true,
                    textStyle = EKFont.body.copy(color = EKColor.textPrimary),
                    cursorBrush = SolidColor(EKColor.brandBlue),
                    interactionSource = source,
                    visualTransformation = if (isSecure && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        capitalization = if (isSecure) KeyboardCapitalization.None else capitalization,
                        autoCorrectEnabled = !(isSecure || keyboard != KeyboardType.Text),
                        keyboardType = if (isSecure) KeyboardType.Password else keyboard,
                        imeAction = imeAction,
                    ),
                    keyboardActions = KeyboardActions(onAny = {
                        if (imeAction == ImeAction.Next) focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) else focus.clearFocus()
                        onSubmit()
                    }),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp).testTag(accessibilityID ?: label).semantics { contentDescription = label },
                )
            }
            if (isSecure) {
                Box(
                    Modifier.size(36.dp, 44.dp).clickable { revealed = !revealed }.testTag("togglePassword")
                        .semantics { contentDescription = if (revealed) L("a11y.hidePassword") else L("a11y.showPassword") },
                    contentAlignment = Alignment.Center,
                ) { SFIcon(if (revealed) "eye.slash" else "eye", 20.dp, EKColor.textTertiary) }
            }
        }
    }
}

@Composable
fun TextAreaField(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    limit: Int = 500,
    isOptional: Boolean = false,
    error: String? = null,
    accessibilityID: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    FormField(label, modifier, isOptional, error) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val shape = RoundedCornerShape(12.dp)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 76.dp)
                    .background(EKColor.surface, shape)
                    .border(if (focused) 1.5.dp else 1.dp, if (error != null) EKColor.error else if (focused) EKColor.brandBlue else EKColor.border, shape)
                    .padding(horizontal = EKSpacing.md, vertical = 14.dp)
            ) {
                if (text.isEmpty()) Text(placeholder, fontSize = 16.sp, color = EKColor.textTertiary)
                BasicTextField(
                    value = text,
                    onValueChange = { onTextChange(it.take(limit)) },
                    textStyle = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, color = EKColor.textPrimary),
                    cursorBrush = SolidColor(EKColor.brandBlue),
                    interactionSource = source,
                    minLines = 2, maxLines = 8,
                    modifier = Modifier.fillMaxWidth().testTag(accessibilityID ?: label).semantics { contentDescription = label },
                )
            }
            Text("${text.length}/$limit", fontSize = 14.sp, color = if (text.length >= limit) EKColor.error else EKColor.textSecondary, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

/** Down chevron used by dropdown-style fields. */
@Composable
fun FieldChevron() = SFIcon("chevron.down", 18.dp, EKColor.textSecondary)

/** Dropdown-style selector built on a menu. */
@Composable
fun <T> SelectField(
    label: String,
    options: List<T>,
    selection: T?,
    onSelect: (T) -> Unit,
    title: (T) -> String,
    modifier: Modifier = Modifier,
    icon: ((T) -> String)? = null,
    placeholder: String = L("form.select"),
    error: String? = null,
    isOptional: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    FormField(label, modifier, isOptional, error) {
        Box {
            Row(
                Modifier.fieldBackground(error != null).clickable { open = true }.testTag(label)
                    .semantics { contentDescription = label; stateDescription = selection?.let(title) ?: placeholder },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (selection != null && icon != null) EKSymbol(icon(selection), 23.dp, EKColor.logoBlue)
                Text(
                    selection?.let(title) ?: placeholder, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (selection == null) EKColor.textTertiary else EKColor.textPrimary, modifier = Modifier.weight(1f),
                )
                FieldChevron()
            }
            DropdownMenu(open, onDismissRequest = { open = false }, containerColor = EKColor.surface) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(title(option), color = EKColor.textPrimary, fontSize = 16.sp) },
                        leadingIcon = icon?.let { f -> { SFIcon(f(option), 20.dp, EKColor.textPrimary) } },
                        trailingIcon = if (option == selection) ({ SFIcon("checkmark", 18.dp, EKColor.brandBlue) }) else null,
                        onClick = { onSelect(option); Haptics.selection(); open = false },
                    )
                }
            }
        }
    }
}

enum class DateFieldMode { date, time }

/** Date (or time) field: shows the value in eKadr chrome; tapping opens a picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    date: Instant,
    onChange: (Instant) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedRange<Instant>? = null,
    mode: DateFieldMode = DateFieldMode.date,
    icon: String = "calendar",
    error: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    FormField(label, modifier, error = error) {
        Row(
            Modifier.fieldBackground(error != null).clickable { open = true }.semantics { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
        ) {
            EKSymbol(icon, 21.dp, EKColor.logoBlue)
            Text(
                if (mode == DateFieldMode.time) EKFormat.time(date) else EKFormat.longDate(date),
                fontSize = 16.sp, color = EKColor.textPrimary, modifier = Modifier.weight(1f),
            )
        }
    }
    if (open) {
        if (mode == DateFieldMode.time) {
            val z = date.zoned
            val state = rememberTimePickerState(z.hour, z.minute, is24Hour = true)
            AlertDialog(
                onDismissRequest = { open = false },
                containerColor = EKColor.surface,
                confirmButton = {
                    TextButton({
                        open = false
                        onChange(LocalDateTime.of(date.localDate, LocalTime.of(state.hour, state.minute)).toInstantLocal())
                    }) { Text(L("common.done"), color = EKColor.brandBlue) }
                },
                dismissButton = { TextButton({ open = false }) { Text(L("common.cancel"), color = EKColor.brandBlue) } },
                text = { TimePicker(state) },
            )
        } else {
            var draft by remember { mutableStateOf(date) }
            var month by remember { mutableStateOf(date.startOfMonth) }
            EKSheet(
                onDismiss = { open = false }, title = label,
                leading = { d -> SheetAction(L("common.cancel")) { d() } },
            ) { dismiss ->
                Column(Modifier.padding(EKSpacing.page), verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                    MonthHeader(month) { month = it }
                    MonthCalendarView(
                        month = month, selected = draft,
                        onSelect = { d -> if (range == null || (d.startOfDay >= range.start.startOfDay && d.startOfDay <= range.endInclusive.startOfDay)) draft = d.at(date.minuteOfDay) },
                        tone = { null },
                    )
                    PrimaryButton(L("common.done")) { onChange(draft); dismiss() }
                }
            }
        }
    }
}

/** Month title with previous / next arrows. */
@Composable
fun MonthHeader(month: Instant, onChange: (Instant) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(EKFormat.monthYear(month), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
        Box(Modifier.size(40.dp, 44.dp).clickable { onChange(month.addingMonths(-1).startOfMonth) }.semantics { contentDescription = L("a11y.previousMonth") }, contentAlignment = Alignment.Center) {
            SFIcon("chevron.left", 20.dp, EKColor.brandBlue)
        }
        Box(Modifier.size(40.dp, 44.dp).clickable { onChange(month.addingMonths(1).startOfMonth) }.semantics { contentDescription = L("a11y.nextMonth") }, contentAlignment = Alignment.Center) {
            SFIcon("chevron.right", 20.dp, EKColor.brandBlue)
        }
    }
}

/** Start–end date selection shown as one field ("28.04.2025 – 02.05.2025"); tapping opens a calendar sheet. */
@Composable
fun DateRangeField(
    label: String,
    start: Instant,
    end: Instant,
    onChange: (Instant, Instant) -> Unit,
    modifier: Modifier = Modifier,
    minimum: Instant? = null,
    error: String? = null,
) {
    var show by remember { mutableStateOf(false) }
    FormField(label, modifier, error = error) {
        Row(
            Modifier.ekPressable(scale = 0.99f) { show = true }.fieldBackground(error != null).testTag("dateRange")
                .semantics { contentDescription = label; stateDescription = "${EKFormat.longDate(start)} – ${EKFormat.longDate(end)}" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            EKSymbol("calendar", 23.dp, EKColor.logoBlue)
            Text("${EKFormat.shortDate(start)} – ${EKFormat.shortDate(end)}", fontSize = 16.sp, color = EKColor.textPrimary, maxLines = 1, modifier = Modifier.weight(1f))
            FieldChevron()
        }
    }
    if (show) DateRangePickerSheet(label, start, end, minimum, onDismiss = { show = false }) { s, e -> onChange(s, e) }
}

/** Calendar sheet: pick the start, then the end date ("Dan" / "Gacha" tabs). */
@Composable
fun DateRangePickerSheet(
    title: String,
    start: Instant,
    end: Instant,
    minimum: Instant?,
    onDismiss: () -> Unit,
    onApply: (Instant, Instant) -> Unit,
) {
    var draftStart by remember { mutableStateOf(start) }
    var draftEnd by remember { mutableStateOf(end) }
    var editingEnd by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(start.startOfMonth) }
    EKSheet(onDismiss, title, leading = { d -> SheetAction(L("common.cancel")) { d() } }) { dismiss ->
        Column(Modifier.padding(EKSpacing.page), verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryBox(L("form.from"), draftStart, active = !editingEnd, modifier = Modifier.weight(1f)) { editingEnd = false; month = draftStart.startOfMonth }
                SFIcon("arrow.right", 14.dp, EKColor.textTertiary)
                SummaryBox(L("form.to"), draftEnd, active = editingEnd, modifier = Modifier.weight(1f)) { editingEnd = true; month = draftEnd.startOfMonth }
            }
            MonthHeader(month) { month = it }
            MonthCalendarView(
                month = month,
                selected = if (editingEnd) draftEnd else draftStart,
                onSelect = { d ->
                    val day = d.startOfDay
                    if (editingEnd) {
                        if (day >= draftStart.startOfDay) draftEnd = day
                    } else if (minimum == null || day >= minimum.startOfDay) {
                        draftStart = day
                        if (draftEnd < day) draftEnd = day
                        editingEnd = true
                    }
                },
                tone = { null },
                range = DatePeriod(draftStart, draftEnd),
            )
            PrimaryButton(L("common.done"), modifier = Modifier.testTag("dateRangeDone")) {
                onApply(draftStart, maxOf(draftEnd, draftStart))
                dismiss()
            }
        }
    }
}

/** Picks files (documents / images). Only name and size are kept: uploading requires a backend. */
@Composable
fun AttachmentPicker(
    attachments: List<Attachment>,
    onChange: (List<Attachment>) -> Unit,
    modifier: Modifier = Modifier,
    label: String = L("form.attachment"),
    maxCount: Int = 3,
    maxBytes: Long = 5L * 1024 * 1024,
    error: String? = null,
) {
    val context = LocalContext.current
    var localError by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        localError = null
        uri ?: return@rememberLauncherForActivityResult
        var name = uri.lastPathSegment ?: "file"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        if (size > maxBytes) { localError = L("form.error.fileTooLarge"); return@rememberLauncherForActivityResult }
        onChange(attachments + Attachment(fileName = name, sizeBytes = size))
    }
    FormField(label, modifier, isOptional = true, error = error ?: localError) {
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            attachments.forEach { file ->
                Row(
                    Modifier.fillMaxWidth().background(EKColor.surfaceMuted, RoundedCornerShape(EKRadius.sm)).padding(start = EKSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
                ) {
                    IconTile(file.icon, tone = BadgeTone.info, size = 36.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(file.fileName, style = EKFont.subheadlineMedium, color = EKColor.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(EKFormat.fileSize(file.sizeBytes), style = EKFont.caption, color = EKColor.textSecondary)
                    }
                    Box(
                        Modifier.size(44.dp).clickable { onChange(attachments.filter { it.id != file.id }) }
                            .semantics { contentDescription = L("form.removeFile", file.fileName) },
                        contentAlignment = Alignment.Center,
                    ) { SFIcon("xmark.circle.fill", 20.dp, EKColor.textTertiary) }
                }
            }
            if (attachments.size < maxCount) {
                val dash = EKColor.textTertiary.copy(alpha = 0.5f)
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 68.dp)
                        .ekPressable {
                            launcher.launch(arrayOf("application/pdf", "image/*", "text/plain", "application/msword",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                        }
                        .drawBehind {
                            drawRoundRect(dash, cornerRadius = CornerRadius(12.dp.toPx()),
                                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
                        }
                        .testTag("attachFile"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SFIcon("paperclip", 17.dp, EKColor.brandBlue)
                        Text(L("form.uploadFile"), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = EKColor.brandBlue)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(L("form.uploadHint"), fontSize = 12.sp, color = EKColor.textSecondary)
                }
            }
        }
    }
}

/** Grouped container for form sections. */
@Composable
fun FormCard(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
        if (title != null) Text(title, style = EKFont.headline, color = EKColor.textPrimary)
        content()
    }
}

/** Branded segmented control (Kun / Hafta / Oy …). */
@Composable
fun <T> EKSegmentedControl(options: List<T>, selection: T, onSelect: (T) -> Unit, title: (T) -> String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(EKColor.surfaceMuted, RoundedCornerShape(EKRadius.sm)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val selected = option == selection
            val shape = RoundedCornerShape(EKRadius.sm - 2.dp)
            Box(
                Modifier.weight(1f).heightIn(min = 38.dp)
                    .then(if (selected) Modifier.shadow(2.dp, shape, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f)).background(EKColor.surface, shape) else Modifier)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(option); Haptics.selection() }
                    .semantics { this.selected = selected },
                contentAlignment = Alignment.Center,
            ) {
                Text(title(option), style = EKFont.subheadlineMedium, color = if (selected) EKColor.textPrimary else EKColor.textSecondary, maxLines = 1)
            }
        }
    }
}

/** Horizontally scrolling filter chips. */
@Composable
fun <T> FilterChips(
    options: List<T>,
    selection: T,
    onSelect: (T) -> Unit,
    title: (T) -> String,
    modifier: Modifier = Modifier,
    count: ((T) -> Int?)? = null,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = EKSpacing.page, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        options.forEach { option ->
            val selected = option == selection
            Row(
                Modifier.heightIn(min = 38.dp)
                    .background(if (selected) EKColor.navy else EKColor.surface, CircleShape)
                    .border(1.dp, if (selected) Color.Transparent else EKColor.border, CircleShape)
                    .clickable { onSelect(option); Haptics.selection() }
                    .padding(horizontal = 14.dp)
                    .semantics { this.selected = selected },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val fg = if (selected) Color.White else EKColor.textPrimary
                Text(title(option), style = EKFont.subheadlineMedium, color = fg)
                val c = count?.invoke(option)
                if (c != null && c > 0) {
                    Text(
                        "$c", style = EKFont.captionMedium, color = fg,
                        modifier = Modifier.background(if (selected) Color.White.copy(alpha = 0.25f) else EKColor.surfaceMuted, CircleShape).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SearchField(text: String, onTextChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = L("common.search")) {
    val shape = RoundedCornerShape(EKRadius.sm)
    val focus = LocalFocusManager.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 46.dp).background(EKColor.surface, shape).border(1.dp, EKColor.border, shape).padding(start = EKSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        SFIcon("magnifyingglass", 19.dp, EKColor.textTertiary)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(placeholder, style = EKFont.body, color = EKColor.textTertiary, maxLines = 1)
            BasicTextField(
                text, onTextChange, singleLine = true,
                textStyle = EKFont.body.copy(color = EKColor.textPrimary),
                cursorBrush = SolidColor(EKColor.brandBlue),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().testTag("searchField"),
            )
        }
        if (text.isNotEmpty()) {
            Box(Modifier.size(32.dp, 44.dp).clickable { onTextChange("") }.semantics { contentDescription = L("common.clear") }, contentAlignment = Alignment.Center) {
                SFIcon("xmark.circle.fill", 18.dp, EKColor.textTertiary)
            }
        } else Spacer(Modifier.width(EKSpacing.xs))
    }
}

/** Branded switch. */
@Composable
fun EKSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    Switch(
        checked, onCheckedChange, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White, checkedTrackColor = EKColor.teal, checkedBorderColor = EKColor.teal,
            uncheckedThumbColor = Color.White, uncheckedTrackColor = EKColor.border, uncheckedBorderColor = EKColor.border,
        ),
    )
}

/** Toggle row used in settings lists. */
@Composable
fun ToggleRow(
    title: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: String? = null,
    tone: BadgeTone = BadgeTone.info,
    enabled: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!isOn) }.padding(vertical = 6.dp).testTag(title),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        if (icon != null) {
            val k = EK3DKind.forSymbol(icon)
            if (k != null) EK3DIcon(k, 36.dp) else IconTile(icon, tone = tone, size = 34.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = EKFont.body, color = EKColor.textPrimary)
            subtitle?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary) }
        }
        EKSwitch(isOn, { onChange(it) }, enabled)
    }
}
