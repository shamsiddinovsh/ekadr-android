package uz.ekadr.employee.feature.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.Employee

/** First sign-in: confirm contact details and emergency contact before using the app. */
@Composable
fun ProfileCompletionView() {
    val c = LocalContainer.current
    val session = c.session
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var draft by remember { mutableStateOf(session.employee) }
    LaunchedEffect(session.employee) { if (draft == null) draft = session.employee }
    var consent by remember { mutableStateOf(false) }
    var errors by remember { mutableStateOf(mapOf<String, String>()) }
    var isSaving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val jpeg = ImageProcessing.avatarJPEG(context, uri) ?: return@launch
            try { session.updateAvatar(jpeg) } catch (e: Exception) { c.toasts.error(e) }
        }
    }

    fun save() {
        val d = draft ?: return
        val e = mutableMapOf<String, String>()
        if (!d.phone.isValidUzPhone) e["phone"] = L("validation.phone")
        if (!d.email.trimmed.isValidEmail) e["email"] = L("validation.email")
        if (d.address.trimmed.isEmpty()) e["address"] = L("validation.required")
        if (d.emergencyContactName.trimmed.isEmpty()) e["emergencyName"] = L("validation.required")
        if (d.emergencyContactRelation.trimmed.isEmpty()) e["relation"] = L("validation.required")
        if (!d.emergencyContactPhone.isValidUzPhone) e["emergencyPhone"] = L("validation.phone")
        if (!consent) e["consent"] = L("completion.error.consent")
        errors = e
        if (e.isNotEmpty()) { Haptics.error(); return }
        scope.launch {
            isSaving = true
            try { session.completeProfile(d); c.toasts.success(L("completion.saved")) } catch (ex: Exception) { c.toasts.error(ex) } finally { isSaving = false }
        }
    }

    Column(Modifier.fillMaxSize().background(EKColor.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        EKTitleBar(L("completion.title"), leading = SheetAction(L("profile.logout")) { session.logout() })
        val employee = session.employee
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(EKSpacing.page),
            verticalArrangement = Arrangement.spacedBy(EKSpacing.lg),
        ) {
            if (employee == null) { LoadingView(rows = 3); return@Column }
            Row(Modifier.semantics { contentDescription = L("completion.step", 1, 2) }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(2) { i -> Box(Modifier.weight(1f).height(4.dp).background(if (i == 0) EKColor.brandBlue else EKColor.border, CircleShape)) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                Text(L("completion.heading", employee.firstName), style = EKFont.title, color = EKColor.textPrimary)
                Text(L("completion.subtitle"), style = EKFont.body, color = EKColor.textSecondary)
            }
            Row(Modifier.fillMaxWidth().ekCard(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                EmployeeAvatar(employee.initials, imageData = session.avatar, size = 72.dp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(employee.fullName, style = EKFont.headline, color = EKColor.textPrimary)
                    Text("${employee.jobTitle} · ${employee.id}", style = EKFont.footnote, color = EKColor.textSecondary)
                    Row(
                        Modifier.heightIn(min = 36.dp).clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SFIcon("camera.fill", 17.dp, EKColor.brandBlue)
                        Text(L("completion.photo"), style = EKFont.subheadlineMedium, color = EKColor.brandBlue)
                    }
                }
            }
            draft?.let { d ->
                FormCard(title = L("profile.contact")) {
                    CustomTextField(L("profile.phone"), d.phone, { draft = d.copy(phone = it) }, icon = "phone", error = errors["phone"], keyboard = KeyboardType.Phone)
                    CustomTextField(L("profile.email"), d.email, { draft = d.copy(email = it) }, icon = "envelope", error = errors["email"],
                        keyboard = KeyboardType.Email, capitalization = KeyboardCapitalization.None)
                    CustomTextField(L("profile.address"), d.address, { draft = d.copy(address = it) }, icon = "house", error = errors["address"])
                }
                FormCard(title = L("profile.emergency")) {
                    CustomTextField(L("profile.emergency.name"), d.emergencyContactName, { draft = d.copy(emergencyContactName = it) }, icon = "person",
                        error = errors["emergencyName"], capitalization = KeyboardCapitalization.Words)
                    CustomTextField(L("profile.emergency.relation"), d.emergencyContactRelation, { draft = d.copy(emergencyContactRelation = it) }, icon = "person.2", error = errors["relation"])
                    CustomTextField(L("profile.emergency.phone"), d.emergencyContactPhone, { draft = d.copy(emergencyContactPhone = it) }, icon = "phone.badge.waveform",
                        error = errors["emergencyPhone"], keyboard = KeyboardType.Phone)
                }
            }
            Box(Modifier.testTag("consent")) { CheckboxRow(consent, { consent = it }, L("completion.consent")) }
            errors["consent"]?.let {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SFIcon("exclamationmark.circle.fill", 15.dp, EKColor.error); Text(it, style = EKFont.footnote, color = EKColor.error) }
            }
            PrimaryButton(L("completion.continue"), Modifier.testTag("completionContinue"), icon = "arrow.right", isLoading = isSaving) { save() }
        }
    }
}

/** Offer to enable biometric sign-in after the first sign-in. */
@Composable
fun BiometricSetupView() {
    val session = LocalContainer.current.session
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(EKColor.background).systemBarsPadding().padding(EKSpacing.page),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(180.dp).background(EKColor.lightTeal, CircleShape), contentAlignment = Alignment.Center) {
            SFIcon(Biometrics.icon, 80.dp, EKColor.teal)
        }
        Spacer(Modifier.height(EKSpacing.xl))
        Column(Modifier.padding(horizontal = EKSpacing.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            Text(L("biometricSetup.title", Biometrics.name), style = EKFont.title, color = EKColor.textPrimary, textAlign = TextAlign.Center)
            Text(L("biometricSetup.text", Biometrics.name), style = EKFont.body, color = EKColor.textSecondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            PrimaryButton(L("biometricSetup.enable", Biometrics.name), icon = Biometrics.icon, isLoading = working) {
                working = true
                scope.launch { session.finishBiometricSetup(true); working = false }
            }
            SecondaryButton(L("biometricSetup.later"), Modifier.testTag("biometricLater"), kind = SecondaryKind.plain, tint = EKColor.textSecondary) {
                scope.launch { session.finishBiometricSetup(false) }
            }
        }
    }
}
