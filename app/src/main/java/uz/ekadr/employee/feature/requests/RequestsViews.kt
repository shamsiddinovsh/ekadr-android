package uz.ekadr.employee.feature.requests

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.MissingItemView
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.auth.LoadState
import java.time.Instant

private enum class ReqFilter { all, active, approved, rejected, cancelled }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestsView(onBack: (() -> Unit)? = null) {
    val c = LocalContainer.current
    val store = c.requests
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(ReqFilter.all) }
    var query by remember { mutableStateOf("") }
    var newestFirst by remember { mutableStateOf(true) }
    var sortMenu by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store.load() }

    val q = query.trimmed.lowercase()
    val filtered = store.requests.filter { r ->
        val ok = when (filter) {
            ReqFilter.all -> true
            ReqFilter.active -> r.status.isActive
            ReqFilter.approved -> r.status == RequestStatus.approved
            ReqFilter.rejected -> r.status == RequestStatus.rejected
            ReqFilter.cancelled -> r.status == RequestStatus.cancelled
        }
        ok && (q.isEmpty() || listOf(r.id, r.title, r.summary, r.reason, r.type.title).joinToString(" ").lowercase().contains(q))
    }.let { l -> if (newestFirst) l.sortedByDescending { it.createdAt } else l.sortedBy { it.createdAt } }

    EKScreen(L("requests.title"), onBack, scrollable = false, contentPadding = PaddingValues(0.dp)) {
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; store.load(true); refreshing = false } }, Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = EKSpacing.md, bottom = EKSpacing.xl + LocalBottomBarReserve.current),
                verticalArrangement = Arrangement.spacedBy(EKSpacing.lg),
            ) {
                Column(Modifier.padding(horizontal = EKSpacing.page), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    SectionHeader(L("requests.new"))
                    RequestType.entries.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            row.forEach { type ->
                                RequestTypeTile(
                                    type,
                                    Modifier.weight(1f).fillMaxHeight().testTag("requestType.${type.name}")
                                        .ekPressable { c.router.push(if (type == RequestType.leave) Route.LeaveForm else Route.RequestForm(type, null)) },
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    Row(Modifier.padding(horizontal = EKSpacing.page), verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader(L("requests.history"), Modifier.weight(1f))
                        Box {
                            Box(
                                Modifier.size(44.dp).ekPressable { sortMenu = true }.semantics { contentDescription = L("common.sort") },
                                contentAlignment = Alignment.Center,
                            ) { SFIcon("arrow.up.arrow.down", 20.dp, EKColor.brandBlue) }
                            DropdownMenu(sortMenu, { sortMenu = false }, containerColor = EKColor.surface) {
                                listOf(true to L("common.sort.newest"), false to L("common.sort.oldest")).forEach { (v, t) ->
                                    DropdownMenuItem(
                                        text = { Text(t, color = EKColor.textPrimary) },
                                        trailingIcon = if (newestFirst == v) ({ SFIcon("checkmark", 16.dp, EKColor.brandBlue) }) else null,
                                        onClick = { newestFirst = v; sortMenu = false },
                                    )
                                }
                            }
                        }
                    }
                    SearchField(query, { query = it }, Modifier.padding(horizontal = EKSpacing.page), placeholder = L("requests.search"))
                    FilterChips(ReqFilter.entries, filter, { filter = it }, { L("requests.filter.${it.name}") }, count = { if (it == ReqFilter.active) store.active.size else null })
                    Column(Modifier.padding(horizontal = EKSpacing.page)) {
                        AsyncContent(store.state, { store.load(true) }) {
                            if (filtered.isEmpty()) {
                                EmptyStateView(
                                    if (query.isEmpty()) "tray" else "magnifyingglass",
                                    if (query.isEmpty()) L("requests.empty.title") else L("common.noResults"),
                                    message = if (query.isEmpty()) L("requests.empty.message") else L("common.noResults.message"),
                                    actionTitle = if (filter != ReqFilter.all || query.isNotEmpty()) L("common.resetFilters") else null,
                                ) { filter = ReqFilter.all; query = "" }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                                    filtered.forEach { r ->
                                        RequestCard(r, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.RequestDetail(r.id)) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RequestTypeTile(type: RequestType, modifier: Modifier = Modifier) {
    Column(modifier.heightIn(min = 82.dp).ekCard(padding = EKSpacing.sm + 2.dp, radius = EKRadius.md), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm, Alignment.CenterVertically)) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            val kind = EK3DKind.forGlyph(type.glyph)
            if (kind != null) EK3DIcon(kind, 42.dp) else EKGlyphView(type.glyph, 30.dp, EKColor.logoBlue, 1.6f)
        }
        Text(type.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary, maxLines = 2)
    }
}

// MARK: - Detail

@Composable
fun RequestDetailView(id: String, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.requests
    val scope = rememberCoroutineScope()
    var confirmation by remember { mutableStateOf<ConfirmationConfig?>(null) }
    var cancelling by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store.load() }
    val r = store.request(id)
    if (r == null) {
        EKScreen(L("request.detail.title"), onBack, scrollable = false) {
            if (store.state == LoadState.Loading || store.state == LoadState.Idle) LoadingView() else MissingItemView()
        }
        return
    }
    EKScreen(L("request.detail.title"), onBack) {
        Row(Modifier.fillMaxWidth().ekCard(), horizontalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
            GlyphTile(r.type.glyph, 52.dp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(r.title, style = EKFont.title3, color = EKColor.textPrimary)
                Text(r.id, style = EKFont.footnote, color = EKColor.textSecondary)
                StatusBadge(r.status.title, Modifier.testTag("requestStatus"), tone = r.status.tone, icon = r.status.icon)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            SectionHeader(L("request.detail.status"))
            Box(Modifier.fillMaxWidth().ekCard()) { ScheduleTimeline(requestTimeline(r)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            SectionHeader(L("request.detail.info"))
            val rows = detailRows(r)
            Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
                rows.forEachIndexed { i, row ->
                    InfoRow(row.first, row.second)
                    if (i < rows.size - 1) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                }
            }
        }
        if (r.attachments.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                SectionHeader(L("request.detail.attachments"))
                r.attachments.forEach { a ->
                    Row(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm, radius = EKRadius.md).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                        IconTile(a.icon, tone = BadgeTone.info, size = 36.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(a.fileName, style = EKFont.subheadlineMedium, color = EKColor.textPrimary, maxLines = 1)
                            Text(EKFormat.fileSize(a.sizeBytes), style = EKFont.caption, color = EKColor.textSecondary)
                        }
                    }
                }
                Text(L("request.detail.attachmentsDemo"), style = EKFont.caption, color = EKColor.textTertiary)
            }
        }
        if (r.status.isActive) {
            PrimaryButton(L("request.cancel"), Modifier.testTag("cancelRequest"), icon = "xmark.circle", kind = PrimaryKind.destructive, isLoading = cancelling) {
                confirmation = ConfirmationConfig(L("request.cancel.confirmTitle"), L("request.cancel.confirmMessage", r.id), L("request.cancel"), isDestructive = true) {
                    scope.launch { cancelling = true; store.cancel(r.id); cancelling = false }
                }
            }
        } else if (r.status == RequestStatus.rejected || r.status == RequestStatus.cancelled) {
            SecondaryButton(L("request.newSimilar"), icon = "arrow.clockwise", kind = SecondaryKind.tonal) {
                c.router.push(if (r.type == RequestType.leave) Route.LeaveForm else Route.RequestForm(r.type, null))
            }
        }
        DemoNotice(L("request.demoNotice"))
    }
    EKConfirmation(confirmation) { confirmation = null }
}

fun requestTimeline(r: EmployeeRequest): List<TimelineItem> {
    val items = r.history.map { e ->
        TimelineItem(
            e.status.title, "${e.actor} · ${EKFormat.dateTime(e.date)}", e.comment,
            state = if (e.status == RequestStatus.rejected || e.status == RequestStatus.cancelled) TimelineItem.State.failed else TimelineItem.State.done,
        )
    }.toMutableList()
    if (r.status.isActive) items += TimelineItem(L("request.detail.awaitingDecision"), L("request.detail.awaitingDecisionHint"), state = TimelineItem.State.current)
    return items
}

private fun detailRows(r: EmployeeRequest): List<Pair<String, String>> {
    val rows = mutableListOf(L("request.field.type") to r.type.title)
    r.leaveType?.let { rows += L("leave.type") to it.title }
    when (r.type) {
        RequestType.timeOff -> {
            r.startDate?.let { rows += L("request.field.date") to EKFormat.longDate(it) }
            val a = r.startMinute; val b = r.endMinute
            if (a != null && b != null) rows += L("request.field.time") to "${EKFormat.clock(a)} – ${EKFormat.clock(b)}"
        }
        RequestType.shiftChange -> r.startDate?.let { rows += L("request.field.date") to EKFormat.longDate(it) }
        else -> {
            r.startDate?.let { rows += L("request.field.start") to EKFormat.longDate(it) }
            r.endDate?.let { rows += L("request.field.end") to EKFormat.longDate(it) }
        }
    }
    r.workDays?.let { rows += L("request.field.duration") to LPlural("unit.workday", it) }
    r.shiftOption?.let { rows += L("request.field.shift") to it.title }
    r.colleague?.takeIf { it.isNotEmpty() }?.let { rows += L("request.field.colleague") to it }
    r.destination?.let { rows += L("request.field.destination") to it }
    r.transport?.let { rows += L("request.field.transport") to it.title }
    r.dataField?.let { rows += L("request.field.dataField") to it.title }
    r.newValue?.let { rows += L("request.field.newValue") to it }
    r.certificateKind?.let { rows += L("request.field.certificate") to it.title }
    r.copies?.let { rows += L("request.field.copies") to "$it" }
    r.subject?.takeIf { it.isNotEmpty() && r.type != RequestType.other }?.let { rows += L("request.field.purpose") to it }
    if (r.reason.isNotEmpty()) rows += (if (r.type == RequestType.other) L("request.field.description") else L("request.field.reason")) to r.reason
    rows += L("request.field.created") to EKFormat.dateTime(r.createdAt)
    return rows
}

// MARK: - Submitted confirmation

@Composable
fun RequestSubmittedView(request: EmployeeRequest) {
    val c = LocalContainer.current
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val ring by animateFloatAsState(if (appeared) 1f else 0.6f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "ring")
    val check by animateFloatAsState(if (appeared) 1f else 0.3f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "check")
    Column(
        Modifier.fillMaxSize().background(EKColor.background).systemBarsPadding().padding(EKSpacing.page),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.lg),
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().scale(ring).background(EKColor.successSoft, CircleShape))
            Box(Modifier.scale(check)) { SFIcon("checkmark.circle.fill", 76.dp, EKColor.success) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            Text(L("request.submitted.title"), style = EKFont.title, color = EKColor.textPrimary, modifier = Modifier.testTag("requestSubmitted"))
            Text(L("request.submitted.message", request.title), style = EKFont.body, color = EKColor.textSecondary, textAlign = TextAlign.Center)
        }
        Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
            InfoRow(L("request.submitted.number"), request.id)
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("request.detail.status"), request.status.title, valueColor = EKColor.brandBlue)
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("request.field.created"), EKFormat.dateTime(request.createdAt))
        }
        DemoNotice(L("request.submitted.demo"))
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            PrimaryButton(L("request.submitted.view"), Modifier.testTag("viewSubmittedRequest"), icon = "doc.text.magnifyingglass") { c.router.replaceTop(Route.RequestDetail(request.id)) }
            SecondaryButton(L("common.close"), kind = SecondaryKind.plain) { c.router.pop() }
        }
    }
}

// MARK: - Form

/** Form state + validation for every non-leave request type. Editing a field clears its own validation message. */
class RequestFormModel(val type: RequestType, prefillDate: Instant?) {
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
    private fun clear(vararg keys: String) { if (keys.any { it in errors }) errors = errors - keys.toSet() }

    private val base = (prefillDate ?: if (type == RequestType.sickLeave) Instant.now() else WorkCalendar.nextWorkday(Instant.now())).startOfDay

    private var _start by mutableStateOf(base)
    var startDate: Instant get() = _start; set(v) { _start = v; clear("dates", "date") }
    private var _end by mutableStateOf(if (type == RequestType.businessTrip) WorkCalendar.addWorkdays(2, base) else base)
    var endDate: Instant get() = _end; set(v) { _end = v; clear("dates") }
    private var _st by mutableStateOf(base.at(15 * 60))
    var startTime: Instant get() = _st; set(v) { _st = v; clear("time") }
    private var _et by mutableStateOf(base.at(17 * 60))
    var endTime: Instant get() = _et; set(v) { _et = v; clear("time") }
    private var _subject by mutableStateOf(if (prefillDate != null && type == RequestType.other) L("form.other.explanationSubject", EKFormat.shortDate(base)) else "")
    var subject: String get() = _subject; set(v) { _subject = v; clear("subject") }
    private var _dest by mutableStateOf("")
    var destination: String get() = _dest; set(v) { _dest = v; clear("destination") }
    private var _field by mutableStateOf<PersonalDataField?>(null)
    var dataField: PersonalDataField? get() = _field; set(v) { _field = v; clear("field") }
    private var _value by mutableStateOf("")
    var newValue: String get() = _value; set(v) { _value = v; clear("value") }
    private var _cert by mutableStateOf(if (type == RequestType.certificate) CertificateKind.employment else null)
    var certificateKind: CertificateKind? get() = _cert; set(v) { _cert = v; clear("kind") }
    private var _copies by mutableStateOf(1)
    var copies: Int get() = _copies; set(v) { _copies = v; clear("copies") }
    private var _shift by mutableStateOf<ShiftOption?>(null)
    var shiftOption: ShiftOption? get() = _shift; set(v) { _shift = v; clear("shift") }
    var colleague by mutableStateOf("")
    private var _transport by mutableStateOf<TransportKind?>(null)
    var transport: TransportKind? get() = _transport; set(v) { _transport = v; clear("transport") }
    private var _reason by mutableStateOf("")
    var reason: String get() = _reason; set(v) { _reason = v; clear("reason") }
    var attachments by mutableStateOf<List<Attachment>>(emptyList())

    val workDays: Int get() = WorkCalendar.workdays(startDate, endDate)

    fun validate(store: RequestsStore, shift: ShiftTemplate?): Boolean {
        val e = mutableMapOf<String, String>()
        val today = Instant.now().startOfDay
        val required = L("validation.required")
        when (type) {
            RequestType.sickLeave -> {
                when {
                    startDate < today.addingDays(-30) -> e["dates"] = L("form.error.sickTooOld")
                    endDate < startDate -> e["dates"] = L("form.error.endBeforeStart")
                    WorkCalendar.calendarDays(startDate, endDate) > 30 -> e["dates"] = L("form.error.tooLong", 30)
                    else -> store.overlappingAbsence(startDate, endDate)?.let { e["dates"] = L("form.error.overlap", it.id) }
                }
                if (reason.trimmed.length < 3) e["reason"] = required
            }
            RequestType.timeOff -> {
                if (startDate < today) e["date"] = L("form.error.pastDate")
                val a = startTime.minuteOfDay; val b = endTime.minuteOfDay
                when {
                    b <= a -> e["time"] = L("form.error.timeOrder")
                    b - a > 4 * 60 -> e["time"] = L("form.error.timeOffTooLong")
                    shift != null && (a < shift.startMinute || b > shift.endMinute) -> e["time"] = L("form.error.outsideShift", shift.timeRange)
                }
                if (reason.trimmed.length < 3) e["reason"] = required
            }
            RequestType.shiftChange -> {
                if (startDate <= today) e["date"] = L("form.error.futureDate")
                else if (!WorkCalendar.isWorkday(startDate)) e["date"] = L("form.error.notWorkday")
                if (shiftOption == null) e["shift"] = required
                if (reason.trimmed.length < 3) e["reason"] = required
            }
            RequestType.personalData -> {
                if (dataField == null) e["field"] = required
                val v = newValue.trimmed
                when {
                    v.isEmpty() -> e["value"] = required
                    dataField == PersonalDataField.email && !v.isValidEmail -> e["value"] = L("validation.email")
                    dataField == PersonalDataField.phone && !v.isValidUzPhone -> e["value"] = L("validation.phone")
                    dataField == PersonalDataField.bankCard && v.digits.length != 16 -> e["value"] = L("validation.card")
                }
            }
            RequestType.certificate -> {
                if (certificateKind == null) e["kind"] = required
                if (subject.trimmed.length < 2) e["subject"] = required
                if (copies !in 1..5) e["copies"] = L("form.error.copies")
            }
            RequestType.businessTrip -> {
                if (destination.trimmed.length < 2) e["destination"] = required
                when {
                    startDate < today -> e["dates"] = L("form.error.pastDate")
                    endDate < startDate -> e["dates"] = L("form.error.endBeforeStart")
                    else -> store.overlappingAbsence(startDate, endDate)?.let { e["dates"] = L("form.error.overlap", it.id) }
                }
                if (transport == null) e["transport"] = required
                if (reason.trimmed.length < 5) e["reason"] = L("validation.minLength", 5)
            }
            RequestType.other -> {
                if (subject.trimmed.length < 3) e["subject"] = L("validation.minLength", 3)
                if (reason.trimmed.length < 10) e["reason"] = L("validation.minLength", 10)
            }
            RequestType.leave -> Unit // handled by LeaveRequestFormView
        }
        errors = e
        return e.isEmpty()
    }

    fun makeDraft(): RequestDraft {
        val d = RequestDraft(type, reason = reason, attachments = attachments)
        return when (type) {
            RequestType.sickLeave, RequestType.businessTrip -> d.copy(
                startDate = startDate, endDate = endDate, workDays = workDays,
                destination = if (type == RequestType.businessTrip) destination.trimmed else null,
                transport = if (type == RequestType.businessTrip) transport else null,
            )
            RequestType.timeOff -> d.copy(startDate = startDate, endDate = startDate, startMinute = startTime.minuteOfDay, endMinute = endTime.minuteOfDay)
            RequestType.shiftChange -> d.copy(startDate = startDate, endDate = startDate, shiftOption = shiftOption, colleague = colleague.trimmed)
            RequestType.personalData -> d.copy(dataField = dataField, newValue = newValue.trimmed)
            RequestType.certificate -> d.copy(certificateKind = certificateKind, copies = copies, subject = subject.trimmed)
            RequestType.other -> d.copy(subject = subject.trimmed)
            RequestType.leave -> d
        }
    }
}

@Composable
fun RequestFormView(type: RequestType, prefillDate: Instant?, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.requests
    val scope = rememberCoroutineScope()
    val model = remember(type, prefillDate) { RequestFormModel(type, prefillDate) }
    var submitting by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf<EmployeeRequest?>(null) }
    LaunchedEffect(Unit) { store.load() }
    submitted?.let { RequestSubmittedView(it); return }

    EKScreen(type.title, onBack) {
        Row(Modifier.fillMaxWidth().ekCard(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            GlyphTile(type.glyph, 48.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(type.title, style = EKFont.headline, color = EKColor.textPrimary)
                Text(type.subtitle, style = EKFont.footnote, color = EKColor.textSecondary)
            }
        }
        RequestFields(model)
        AttachmentPicker(model.attachments, { model.attachments = it })
        if (type == RequestType.sickLeave || type == RequestType.personalData) {
            Text(L(if (type == RequestType.sickLeave) "form.sick.attachmentHint" else "form.personal.attachmentHint"), style = EKFont.footnote, color = EKColor.textSecondary)
        }
        if (model.errors.isNotEmpty()) {
            Row(Modifier.testTag("formErrors"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SFIcon("exclamationmark.triangle.fill", 16.dp, EKColor.error)
                Text(L("form.fixErrors"), style = EKFont.subheadline, color = EKColor.error)
            }
        }
        PrimaryButton(L("form.submit"), Modifier.testTag("submitRequest"), icon = "paperplane.fill", kind = PrimaryKind.teal, isLoading = submitting) {
            if (!model.validate(store, c.attendance.shift)) { Haptics.error(); return@PrimaryButton }
            scope.launch {
                submitting = true
                try {
                    submitted = store.submit(model.makeDraft())
                    Haptics.success()
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    c.toasts.error(e)
                } finally { submitting = false }
            }
        }
    }
}

@Composable
private fun RequestFields(m: RequestFormModel) {
    val today = Instant.now().startOfDay
    when (m.type) {
        RequestType.sickLeave -> {
            DateRangeField(L("form.period"), m.startDate, m.endDate, { s, e -> m.startDate = s; m.endDate = e }, minimum = today.addingDays(-30), error = m.errors["dates"])
            DurationRow(m)
            TextAreaField(L("form.sick.reason"), m.reason, { m.reason = it }, placeholder = L("form.sick.reasonPlaceholder"), limit = 300, error = m.errors["reason"], accessibilityID = "reason")
        }
        RequestType.timeOff -> {
            DateField(L("request.field.date"), m.startDate, { m.startDate = it }, range = today..Instant.now().addingDays(90), error = m.errors["date"])
            Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                DateField(L("form.from"), m.startTime, { m.startTime = it }, Modifier.weight(1f), mode = DateFieldMode.time, icon = "clock")
                DateField(L("form.to"), m.endTime, { m.endTime = it }, Modifier.weight(1f), mode = DateFieldMode.time, icon = "clock.fill")
            }
            val te = m.errors["time"]
            if (te != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SFIcon("exclamationmark.circle.fill", 15.dp, EKColor.error); Text(te, style = EKFont.footnote, color = EKColor.error) }
            } else {
                Text(L("form.timeOff.duration", EKFormat.duration(maxOf(0, m.endTime.minuteOfDay - m.startTime.minuteOfDay))), style = EKFont.footnote, color = EKColor.textSecondary)
            }
            TextAreaField(L("request.field.reason"), m.reason, { m.reason = it }, placeholder = L("form.reasonPlaceholder"), limit = 300, error = m.errors["reason"], accessibilityID = "reason")
        }
        RequestType.shiftChange -> {
            DateField(L("request.field.date"), m.startDate, { m.startDate = it }, range = today..Instant.now().addingDays(120), error = m.errors["date"])
            SelectField(L("form.shift.desired"), ShiftOption.entries, m.shiftOption, { m.shiftOption = it }, { it.title }, icon = { "sun.max" }, error = m.errors["shift"])
            CustomTextField(
                L("request.field.colleague"), m.colleague, { m.colleague = it }, placeholder = L("form.shift.colleaguePlaceholder"),
                icon = "person.2", hint = L("form.shift.colleagueHint"), isOptional = true, capitalization = KeyboardCapitalization.Words,
            )
            TextAreaField(L("request.field.reason"), m.reason, { m.reason = it }, placeholder = L("form.reasonPlaceholder"), limit = 300, error = m.errors["reason"], accessibilityID = "reason")
        }
        RequestType.personalData -> {
            SelectField(L("request.field.dataField"), PersonalDataField.entries, m.dataField, { m.dataField = it }, { it.title }, error = m.errors["field"])
            CustomTextField(
                L("request.field.newValue"), m.newValue, { m.newValue = it }, placeholder = L("form.personal.newValuePlaceholder"), icon = "pencil", error = m.errors["value"],
                keyboard = when (m.dataField) { PersonalDataField.phone, PersonalDataField.bankCard -> KeyboardType.Phone; PersonalDataField.email -> KeyboardType.Email; else -> KeyboardType.Text },
                capitalization = if (m.dataField == PersonalDataField.email) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                accessibilityID = "newValue",
            )
            TextAreaField(L("request.field.reason"), m.reason, { m.reason = it }, placeholder = L("form.reasonPlaceholder"), limit = 300, isOptional = true)
            DemoNotice(L("form.personal.notice"), demoOnly = false)
        }
        RequestType.certificate -> {
            SelectField(L("request.field.certificate"), CertificateKind.entries, m.certificateKind, { m.certificateKind = it }, { it.title }, icon = { "doc.badge.ellipsis" }, error = m.errors["kind"])
            CustomTextField(L("request.field.purpose"), m.subject, { m.subject = it }, placeholder = L("form.certificate.purposePlaceholder"), icon = "building.columns", error = m.errors["subject"], accessibilityID = "purpose")
            FormField(L("request.field.copies"), error = m.errors["copies"]) {
                Stepper(L("form.certificate.copies", m.copies), m.copies, 1..5) { m.copies = it }
            }
            TextAreaField(L("form.comment"), m.reason, { m.reason = it }, placeholder = L("form.commentPlaceholder"), limit = 300, isOptional = true)
        }
        RequestType.businessTrip -> {
            CustomTextField(
                L("request.field.destination"), m.destination, { m.destination = it }, placeholder = L("form.trip.destinationPlaceholder"),
                icon = "mappin.and.ellipse", error = m.errors["destination"], capitalization = KeyboardCapitalization.Words, accessibilityID = "destination",
            )
            DateRangeField(L("form.period"), m.startDate, m.endDate, { s, e -> m.startDate = s; m.endDate = e }, minimum = today, error = m.errors["dates"])
            DurationRow(m)
            SelectField(
                L("request.field.transport"), TransportKind.entries, m.transport, { m.transport = it }, { it.title },
                icon = { t -> mapOf("plane" to "airplane", "train" to "tram.fill", "car" to "car.fill", "bus" to "bus.fill")[t.name] ?: "car" },
                error = m.errors["transport"],
            )
            TextAreaField(L("form.trip.purpose"), m.reason, { m.reason = it }, placeholder = L("form.trip.purposePlaceholder"), limit = 500, error = m.errors["reason"], accessibilityID = "reason")
        }
        RequestType.other -> {
            CustomTextField(L("form.other.subject"), m.subject, { m.subject = it }, placeholder = L("form.other.subjectPlaceholder"), icon = "text.cursor", error = m.errors["subject"], accessibilityID = "subject")
            TextAreaField(L("request.field.description"), m.reason, { m.reason = it }, placeholder = L("form.other.descriptionPlaceholder"), limit = 1000, error = m.errors["reason"], accessibilityID = "reason")
        }
        RequestType.leave -> Unit
    }
}

@Composable
private fun DurationRow(m: RequestFormModel) {
    Row(
        Modifier.fillMaxWidth().background(EKColor.surfaceMuted, RoundedCornerShape(EKRadius.sm)).padding(EKSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SFIcon("hourglass", 16.dp, EKColor.textSecondary); Spacer(Modifier.width(6.dp))
        Text(L("request.field.duration"), style = EKFont.subheadline, color = EKColor.textSecondary, modifier = Modifier.weight(1f))
        Text("${LPlural("unit.workday", m.workDays)} · ${LPlural("unit.day", WorkCalendar.calendarDays(m.startDate, m.endDate))}", style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
    }
}

/** iOS-style stepper: label with − / + buttons. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().fieldBackground(false), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = EKFont.body, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
        Row(Modifier.background(EKColor.surfaceMuted, RoundedCornerShape(8.dp))) {
            Box(Modifier.size(44.dp, 34.dp).ekPressable(enabled = value > range.first) { onChange(value - 1) }.semantics { contentDescription = "−" }, contentAlignment = Alignment.Center) {
                SFIcon("minus", 16.dp, if (value > range.first) EKColor.textPrimary else EKColor.textTertiary)
            }
            Box(Modifier.width(1.dp).height(34.dp).padding(vertical = 8.dp).background(EKColor.border))
            Box(Modifier.size(44.dp, 34.dp).ekPressable(enabled = value < range.last) { onChange(value + 1) }.semantics { contentDescription = "+" }, contentAlignment = Alignment.Center) {
                SFIcon("plus", 16.dp, if (value < range.last) EKColor.textPrimary else EKColor.textTertiary)
            }
        }
    }
}
