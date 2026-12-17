package uz.ekadr.employee.feature.profile

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.ekadr.employee.BuildConfig
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*

object AppInfo {
    val version: String get() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
}

fun tenureText(e: Employee): String {
    val (years, months) = e.tenure
    if (years == 0) return LPlural("unit.month", months)
    return "${LPlural("unit.year", years)} ${LPlural("unit.month", months)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileView() {
    val c = LocalContainer.current
    val session = c.session
    val prefs = c.preferences
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmation by remember { mutableStateOf<ConfirmationConfig?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val jpeg = withContext(Dispatchers.Default) { ImageProcessing.avatarJPEG(context, uri) }
            if (jpeg == null) { c.toasts.error(L("profile.photoError")); return@launch }
            try {
                session.updateAvatar(jpeg)
                c.toasts.success(L("profile.photoUpdated"))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                c.toasts.error(e)
            }
        }
    }

    EKScreen(
        L("profile.title"), null, scrollable = false, contentPadding = PaddingValues(0.dp),
        actions = {
            Box(
                Modifier.size(44.dp).ekPressable { c.router.push(Route.Settings) }.testTag("openSettings").semantics { contentDescription = L("settings.title") },
                contentAlignment = Alignment.Center,
            ) { EKGlyphView(EKGlyph.gear, 25.dp) }
        },
    ) {
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; session.loadProfile(); refreshing = false } }, Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EKSpacing.page).padding(bottom = EKSpacing.xl + LocalBottomBarReserve.current),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val e = session.employee
                val err = session.profileState.errorMessage
                when {
                    e != null -> {
                        Column(Modifier.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            Box(
                                Modifier.ekPressable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                    .semantics { contentDescription = L("profile.changePhoto") },
                            ) {
                                EmployeeAvatar(e.initials, imageData = session.avatar, size = 120.dp)
                                Box(
                                    Modifier.align(Alignment.BottomEnd).ekShadow().size(36.dp).background(EKColor.surface, CircleShape).border(1.dp, EKColor.border, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) { EKGlyphView(EKGlyph.pen, 17.dp, EKColor.logoBlue, 1.8f) }
                            }
                            if (session.avatar != null) {
                                Text(L("profile.removePhoto"), style = EKFont.footnote, color = EKColor.textSecondary,
                                    modifier = Modifier.ekPressable { scope.launch { runCatching { session.updateAvatar(null) } } }.padding(4.dp))
                            }
                            Text(e.fullName, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary, modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center)
                            Text(e.jobTitle, fontSize = 16.sp, color = EKColor.textSecondary, textAlign = TextAlign.Center)
                            session.context?.company?.let { co ->
                                Row(Modifier.testTag("profileCompany"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SFIcon("building.2", 15.dp, EKColor.brandBlue)
                                    Text(co.displayName, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = EKColor.brandBlue)
                                }
                            }
                        }
                        Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            IdCell(L("profile.employeeId"), e.id, Modifier.weight(1f))
                            Box(Modifier.width(1.dp).height(44.dp).background(EKColor.border))
                            IdCell(L("profile.position"), e.position, Modifier.weight(1f).padding(start = 28.dp))
                        }
                    }
                    err != null -> ErrorStateView(err) { scope.launch { session.loadProfile() } }
                    else -> LoadingView(rows = 2)
                }

                val pending = c.documents.pendingCount
                val canPayroll = session.context?.can(EmployeePermission.payrollView) ?: false
                val faceState = L("face.state.${session.context?.faceEnrollment?.state?.rawValue ?: "not_enrolled"}")
                ListGroup(Modifier.padding(top = 20.dp)) {
                    row { NavigationRow(L("profile.personal"), glyph = EKGlyph.person, icon3D = EK3DKind.person) { c.router.push(Route.PersonalInfo) } }
                    row { NavigationRow(L("profile.work"), glyph = EKGlyph.briefcase, icon3D = EK3DKind.briefcase) { c.router.push(Route.WorkInfo) } }
                    row { NavigationRow(L("profile.contact"), glyph = EKGlyph.phone, icon3D = EK3DKind.phone) { c.router.push(Route.ContactInfo) } }
                    row { NavigationRow(L("profile.documents"), badge = pending, glyph = EKGlyph.document, icon3D = EK3DKind.document) { c.router.push(Route.Documents(null)) } }
                    if (canPayroll) row { NavigationRow(L("profile.payroll"), glyph = EKGlyph.wallet, icon3D = EK3DKind.wallet) { c.router.push(Route.Payroll) } }
                    row {
                        NavigationRow(L("faceSettings.title"), Modifier.testTag("profileFaceVerification"), icon = "faceid", tone = BadgeTone.neutral, value = faceState, icon3D = EK3DKind.faceid) {
                            c.router.push(Route.FaceVerification)
                        }
                    }
                    row { NavigationRow(L("settings.title"), glyph = EKGlyph.gear, icon3D = EK3DKind.gear) { c.router.push(Route.Settings) } }
                }

                Row(
                    Modifier.padding(top = 14.dp).fillMaxWidth().ekPressable(scale = 0.99f) { c.router.push(Route.HRContact) }.testTag("hrContactCard")
                        .background(EKColor.panelTint, RoundedCornerShape(16.dp)).border(1.dp, EKColor.panelBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    EK3DIcon(EK3DKind.headset, 44.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(L("profile.hr"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = EKColor.textPrimary)
                        Text(session.context?.hrContact?.phone ?: "—", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = EKColor.brandBlue)
                    }
                    SFIcon("chevron.right", 16.dp, EKColor.textPrimary)
                }

                ListGroup(Modifier.padding(top = 20.dp)) {
                    row { NavigationRow(L("profile.tasks"), glyph = EKGlyph.checklist, icon3D = EK3DKind.checklist) { c.router.push(Route.Tasks) } }
                }
                val lang = prefs.language.nativeName
                val theme = prefs.theme.title
                val bio = if (prefs.biometricEnabled) Biometrics.name else null
                ListGroup(Modifier.padding(top = 14.dp)) {
                    row { NavigationRow(L("settings.language"), value = lang, glyph = EKGlyph.globe, icon3D = EK3DKind.globe) { c.router.push(Route.Language) } }
                    row { NavigationRow(L("settings.notifications"), glyph = EKGlyph.bell, icon3D = EK3DKind.bell) { c.router.push(Route.NotificationSettings) } }
                    row { NavigationRow(L("settings.appearance"), value = theme, glyph = EKGlyph.contrast, icon3D = EK3DKind.contrast) { c.router.push(Route.Appearance) } }
                    row { NavigationRow(L("settings.security"), value = bio, glyph = EKGlyph.shield, icon3D = EK3DKind.shield) { c.router.push(Route.Security) } }
                    row { NavigationRow(L("settings.privacy"), glyph = EKGlyph.eye, icon3D = EK3DKind.eye) { c.router.push(Route.Privacy) } }
                    row { NavigationRow(L("settings.about"), glyph = EKGlyph.info, icon3D = EK3DKind.info) { c.router.push(Route.About) } }
                }
                ListGroup(Modifier.padding(top = 14.dp)) {
                    row {
                        NavigationRow(L("profile.logout"), destructive = true, glyph = EKGlyph.logout, icon3D = EK3DKind.logout) {
                            confirmation = ConfirmationConfig(L("profile.logout.confirmTitle"), L("profile.logout.confirmMessage"), L("profile.logout"), isDestructive = true) {
                                session.logout()
                            }
                        }
                    }
                }
                Text(
                    listOfNotNull("eKadr ${AppInfo.version}", session.context?.company?.displayName?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = EKFont.caption, color = EKColor.textTertiary, modifier = Modifier.padding(top = 14.dp),
                )
            }
        }
    }
    EKConfirmation(confirmation) { confirmation = null }
}

@Composable
private fun IdCell(title: String, value: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = EKSpacing.xs).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 14.sp, color = EKColor.textSecondary)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = EKColor.textPrimary, maxLines = 1)
    }
}

@Composable
private fun InfoCard(rows: List<Triple<String, String, String?>>, valueColors: Map<Int, androidx.compose.ui.graphics.Color> = emptyMap()) {
    Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
        rows.forEachIndexed { i, (label, value, icon) ->
            InfoRow(label, value, icon = icon, valueColor = valueColors[i] ?: EKColor.textPrimary)
            if (i < rows.size - 1) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
        }
    }
}

@Composable
fun PersonalInfoView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val session = c.session
    val scope = rememberCoroutineScope()
    var reveal by remember { mutableStateOf(false) }
    EKScreen(L("profile.personal"), onBack) {
        val e = session.employee ?: return@EKScreen
        InfoCard(listOf(
            Triple(L("personal.fullName"), e.fullLegalName, null),
            Triple(L("personal.birthDate"), EKFormat.longDate(e.birthDate), null),
            Triple(L("personal.gender"), e.gender.title, null),
            Triple(L("personal.maritalStatus"), e.maritalStatus, null),
        ))
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader(L("personal.identity"), Modifier.weight(1f))
                NavIcon(if (reveal) "eye.slash" else "eye", if (reveal) L("common.hide") else L("common.show")) {
                    scope.launch {
                        if (reveal) { reveal = false; return@launch }
                        reveal = if (session.preferences.biometricEnabled && Biometrics.isAvailable) Biometrics.authenticate(L("biometric.reason.sensitive")) else true
                    }
                }
            }
            InfoCard(listOf(
                Triple(L("personal.passport"), if (reveal) e.passportNumber else e.passportNumber.masked(keepLast = 3, keepFirst = 2), null),
                Triple(L("personal.pinfl"), if (reveal) e.pinfl else e.pinfl.masked(keepLast = 4), null),
            ))
        }
        InfoNotice(L("personal.changeNotice"))
        SecondaryButton(L("personal.requestChange"), icon = "square.and.pencil", kind = SecondaryKind.tonal) { c.router.push(Route.RequestForm(RequestType.personalData, null)) }
    }
}

@Composable
fun WorkInfoView(onBack: () -> Unit) {
    val c = LocalContainer.current
    EKScreen(L("profile.work"), onBack) {
        val e = c.session.employee ?: return@EKScreen
        InfoCard(listOf(
            Triple(L("profile.employeeId"), e.id, null),
            Triple(L("work.jobTitle"), e.jobTitle, null),
            Triple(L("profile.position"), e.position, null),
            Triple(L("profile.department"), e.department, null),
            Triple(L("profile.branch"), e.branch, null),
            Triple(L("work.manager"), e.manager, null),
        ))
        val rows = mutableListOf(
            Triple(L("profile.employmentDate"), EKFormat.longDate(e.employmentDate), null as String?),
            Triple(L("profile.tenure"), tenureText(e), null),
            Triple(L("work.employmentType"), e.employmentType, null),
            Triple(L("work.workPhone"), e.workPhone, null),
        )
        c.schedule.shift?.let { s -> rows += Triple(L("schedule.shift"), "${s.name}, ${s.timeRange}", null) }
        InfoCard(rows)
        SecondaryButton(L("work.openSchedule"), icon = "calendar", kind = SecondaryKind.tonal) { c.router.push(Route.Schedule) }
    }
}

/** Contact details — editable directly by the employee. */
@Composable
fun ContactInfoView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val session = c.session
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<Employee?>(null) }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var saving by remember { mutableStateOf(false) }

    EKScreen(
        L("profile.contact"), if (editing) null else onBack,
        actions = {
            val label = if (editing) L("common.cancel") else L("common.edit")
            Box(
                Modifier.size(44.dp).then(if (!editing) Modifier.testTag("editContact") else Modifier)
                    .ekPressable { if (editing) { editing = false; errors = emptyMap() } else { draft = session.employee; editing = true } }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) { EKSymbol(if (editing) "xmark" else "pencil", 22.dp, EKColor.brandBlue) }
        },
    ) {
        val e = session.employee ?: return@EKScreen
        val d = draft
        if (editing && d != null) {
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                CustomTextField(L("profile.phone"), d.phone, { draft = d.copy(phone = it) }, icon = "phone", error = errors["phone"], keyboard = KeyboardType.Phone, accessibilityID = "contactPhone")
                CustomTextField(L("profile.email"), d.email, { draft = d.copy(email = it) }, icon = "envelope", error = errors["email"], keyboard = KeyboardType.Email, capitalization = KeyboardCapitalization.None, accessibilityID = "contactEmail")
                CustomTextField(L("profile.address"), d.address, { draft = d.copy(address = it) }, icon = "house", error = errors["address"])
                SectionHeader(L("profile.emergency"), Modifier.padding(top = EKSpacing.xs))
                CustomTextField(L("profile.emergency.name"), d.emergencyContactName, { draft = d.copy(emergencyContactName = it) }, icon = "person", error = errors["emergencyName"], capitalization = KeyboardCapitalization.Words)
                CustomTextField(L("profile.emergency.relation"), d.emergencyContactRelation, { draft = d.copy(emergencyContactRelation = it) }, icon = "person.2", error = errors["relation"])
                CustomTextField(L("profile.emergency.phone"), d.emergencyContactPhone, { draft = d.copy(emergencyContactPhone = it) }, icon = "phone.badge.waveform", error = errors["emergencyPhone"], keyboard = KeyboardType.Phone)
                PrimaryButton(L("common.save"), Modifier.padding(top = EKSpacing.xs).testTag("saveContact"), icon = "checkmark", isLoading = saving) {
                    val x = draft ?: return@PrimaryButton
                    val er = mutableMapOf<String, String>()
                    if (!x.phone.isValidUzPhone) er["phone"] = L("validation.phone")
                    if (!x.email.trimmed.isValidEmail) er["email"] = L("validation.email")
                    if (x.address.trimmed.isEmpty()) er["address"] = L("validation.required")
                    if (x.emergencyContactName.trimmed.isEmpty()) er["emergencyName"] = L("validation.required")
                    if (x.emergencyContactRelation.trimmed.isEmpty()) er["relation"] = L("validation.required")
                    if (!x.emergencyContactPhone.isValidUzPhone) er["emergencyPhone"] = L("validation.phone")
                    errors = er
                    if (er.isNotEmpty()) { Haptics.error(); return@PrimaryButton }
                    scope.launch {
                        saving = true
                        try {
                            session.updateContactInfo(x)
                            editing = false
                            c.toasts.success(L("contact.saved"))
                        } catch (ex: Exception) {
                            if (ex is kotlinx.coroutines.CancellationException) throw ex
                            c.toasts.error(ex)
                        } finally { saving = false }
                    }
                }
            }
        } else {
            InfoCard(listOf(
                Triple(L("profile.phone"), e.phone, "phone"),
                Triple(L("profile.email"), e.email, "envelope"),
                Triple(L("profile.address"), e.address, "house"),
            ))
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                SectionHeader(L("profile.emergency"))
                InfoCard(listOf(
                    Triple(L("profile.emergency.name"), e.emergencyContactName, "person"),
                    Triple(L("profile.emergency.relation"), e.emergencyContactRelation, "person.2"),
                    Triple(L("profile.emergency.phone"), e.emergencyContactPhone, "phone.badge.waveform"),
                ))
            }
        }
    }
    if (editing) androidx.activity.compose.BackHandler { editing = false; errors = emptyMap() }
}

@Composable
fun HRContactView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val hr = c.session.context?.hrContact ?: HRContactInfo("—", "—", "—", "—", "—")
    fun open(uri: String) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) } }
    EKScreen(L("profile.hr"), onBack) {
        Column(
            Modifier.fillMaxWidth().ekCard(background = EKColor.lightTeal.copy(alpha = 0.6f)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm),
        ) {
            IconTile("headset", tone = BadgeTone.teal, size = 64.dp)
            Text(L("hr.title"), style = EKFont.title3, color = EKColor.textPrimary)
            Text(L("hr.subtitle"), style = EKFont.subheadline, color = EKColor.textSecondary, textAlign = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            ContactButton(L("hr.call"), "phone.fill", Modifier.weight(1f)) { open("tel:${hr.phone.digits}") }
            ContactButton(L("hr.email"), "envelope.fill", Modifier.weight(1f)) { open("mailto:${hr.email}") }
            ContactButton(L("hr.request"), "square.and.pencil", Modifier.weight(1f)) { c.router.push(Route.RequestForm(RequestType.other, null)) }
        }
        InfoCard(listOf(
            Triple(L("hr.phone"), hr.phone, "phone"),
            Triple(L("hr.emailLabel"), hr.email, "envelope"),
            Triple(L("hr.specialist"), hr.name, "person"),
            Triple(L("hr.office"), hr.office, "building.2"),
            Triple(L("hr.hours"), hr.hours, "clock"),
        ))
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            SectionHeader(L("hr.faq"))
            (1..3).forEach { i ->
                var open by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md, radius = EKRadius.md)) {
                    Row(Modifier.fillMaxWidth().ekPressable(scale = 1f) { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                        Text(L("hr.faq$i.q"), style = EKFont.subheadlineMedium, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
                        SFIcon(if (open) "chevron.down" else "chevron.right", 14.dp, EKColor.textSecondary)
                    }
                    AnimatedVisibility(open) {
                        Text(L("hr.faq$i.a"), style = EKFont.subheadline, color = EKColor.textSecondary, modifier = Modifier.fillMaxWidth().padding(top = EKSpacing.xs))
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactButton(title: String, icon: String, modifier: Modifier, action: () -> Unit) {
    Column(
        modifier.heightIn(min = 76.dp).ekPressable { Haptics.tap(); action() }.ekCard(padding = EKSpacing.xs, radius = EKRadius.md),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.xs, Alignment.CenterVertically),
    ) {
        SFIcon(icon, 20.dp, EKColor.teal)
        Text(title, style = EKFont.captionMedium, color = EKColor.textPrimary, maxLines = 1)
    }
}
