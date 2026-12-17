package uz.ekadr.employee.feature.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.Employee

/** First sign-in: confirm contact details and emergency contact before using the app (mirrors iOS `ProfileCompletionView`). */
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
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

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
        val employee = session.employee
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = EKSpacing.page).padding(top = EKSpacing.xs, bottom = EKSpacing.lg)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(EKSpacing.xl),
        ) {
            TopBar { session.logout() }
            if (employee == null) { LoadingView(rows = 3); return@Column }
            Hero(employee, session.avatar, pickPhoto)

            draft?.let { d ->
                CompletionSection(L("profile.contact"), L("completion.contact.caption"), "person.text.rectangle") {
                    CompletionFieldRow(L("profile.phone"), d.phone, { draft = d.copy(phone = it) }, "phone", errors["phone"], keyboard = KeyboardType.Phone)
                    RowDivider()
                    CompletionFieldRow(L("profile.email"), d.email, { draft = d.copy(email = it) }, "envelope", errors["email"],
                        keyboard = KeyboardType.Email, capitalization = KeyboardCapitalization.None)
                    RowDivider()
                    CompletionFieldRow(L("profile.address"), d.address, { draft = d.copy(address = it) }, "house", errors["address"], multiline = true)
                }
                CompletionSection(L("profile.emergency"), L("completion.emergency.caption"), "cross.case") {
                    CompletionFieldRow(L("profile.emergency.name"), d.emergencyContactName, { draft = d.copy(emergencyContactName = it) }, "person",
                        errors["emergencyName"], capitalization = KeyboardCapitalization.Words)
                    RowDivider()
                    CompletionFieldRow(L("profile.emergency.relation"), d.emergencyContactRelation, { draft = d.copy(emergencyContactRelation = it) },
                        "person.2", errors["relation"])
                    RowDivider()
                    CompletionFieldRow(L("profile.emergency.phone"), d.emergencyContactPhone, { draft = d.copy(emergencyContactPhone = it) },
                        "phone.badge.waveform", errors["emergencyPhone"], keyboard = KeyboardType.Phone, imeAction = ImeAction.Done)
                }
            }

            ConsentCard(consent, errors["consent"]) {
                consent = !consent
                Haptics.selection()
                if (consent) errors = errors - "consent"
            }
        }

        // Footer: the primary action stays visible above the keyboard / navigation bar.
        Column(Modifier.fillMaxWidth().background(EKColor.background)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(EKColor.border.copy(alpha = 0.6f)))
            PrimaryButton(
                L("completion.continue"),
                Modifier.padding(horizontal = EKSpacing.page).padding(top = EKSpacing.sm, bottom = EKSpacing.xs).testTag("completionContinue"),
                icon = "arrow.right", isLoading = isSaving,
            ) { save() }
        }
    }
}

@Composable
private fun TopBar(onLogout: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        BrandLogo(height = 28.dp)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.heightIn(min = 36.dp).clip(CircleShape).background(EKColor.surfaceMuted)
                .border(1.dp, EKColor.border, CircleShape)
                .clickable(onClick = onLogout).padding(horizontal = 14.dp)
                .semantics { role = Role.Button },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SFIcon("rectangle.portrait.and.arrow.right", 15.dp, EKColor.textSecondary)
            Text(L("profile.logout"), style = EKFont.subheadlineMedium, color = EKColor.textSecondary)
        }
    }
}

@Composable
private fun Hero(employee: Employee, avatar: ByteArray?, onPickPhoto: () -> Unit) {
    val shape = RoundedCornerShape(EKRadius.xl)
    Box(Modifier.fillMaxWidth().ekShadow(shape = shape).clip(shape).background(EKColor.heroGradient)) {
        // Soft decorative circles, as on iOS.
        Box(Modifier.align(Alignment.TopEnd).offset(x = 60.dp, y = (-70).dp).size(180.dp).background(Color.White.copy(alpha = 0.08f), CircleShape))
        Box(Modifier.align(Alignment.TopEnd).offset(x = (-40).dp, y = 40.dp).size(110.dp).background(Color.White.copy(alpha = 0.06f), CircleShape))

        Column(Modifier.fillMaxWidth().padding(EKSpacing.lg), verticalArrangement = Arrangement.spacedBy(EKSpacing.lg)) {
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                Row(
                    Modifier.clearAndSetSemantics { contentDescription = L("completion.step", 1, 2) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
                ) {
                    Text(
                        L("completion.stepShort", 1, 2), style = EKFont.captionMedium, color = Color.White,
                        modifier = Modifier.background(Color.White.copy(alpha = 0.18f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(22.dp, 4.dp).background(Color.White, CircleShape))
                        Box(Modifier.size(22.dp, 4.dp).background(Color.White.copy(alpha = 0.3f), CircleShape))
                    }
                }
                Text(L("completion.heading", employee.firstName), style = EKFont.title, color = Color.White,
                    modifier = Modifier.padding(top = EKSpacing.xxs).semantics { heading() })
                Text(L("completion.subtitle"), style = EKFont.subheadline, color = Color.White.copy(alpha = 0.82f))
            }

            Row(
                Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(EKRadius.md)).padding(EKSpacing.sm),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.md),
            ) {
                Box(
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onPickPhoto)
                        .semantics(mergeDescendants = true) { contentDescription = L("completion.photo"); role = Role.Button },
                ) {
                    EmployeeAvatar(employee.initials, Modifier.border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape), imageData = avatar, size = 64.dp)
                    Box(
                        Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(24.dp).background(Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { SFIcon("camera.fill", 13.dp, EKColor.logoBlue) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(employee.fullName, style = EKFont.headline, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(employee.jobTitle, style = EKFont.footnote, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        employee.id, style = EKFont.captionMedium.copy(fontFamily = FontFamily.Monospace), color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(top = 2.dp).background(Color.White.copy(alpha = 0.15f), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletionSection(title: String, caption: String, icon: String, rows: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
        ) {
            Box(Modifier.size(34.dp).background(EKColor.blueSoft, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                EKSymbol(icon, 18.dp, EKColor.brandBlue)
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = EKFont.headline, color = EKColor.textPrimary)
                Text(caption, style = EKFont.caption, color = EKColor.textSecondary)
            }
        }
        val shape = RoundedCornerShape(EKRadius.lg)
        Column(Modifier.fillMaxWidth().clip(shape).background(EKColor.surface).border(1.dp, EKColor.border, shape), content = rows)
    }
}

@Composable
private fun RowDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 62.dp).height(1.dp).background(EKColor.border))
}

/** Compact grouped-form row: icon tile, small label and the value field stacked, error under it. */
@Composable
private fun CompletionFieldRow(
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    icon: String,
    error: String?,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    imeAction: ImeAction = ImeAction.Next,
    multiline: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val accent by animateColorAsState(
        when { error != null -> EKColor.error; focused -> EKColor.brandBlue; else -> EKColor.textSecondary }, label = "accent",
    )
    val tileBg by animateColorAsState(if (focused) EKColor.blueSoft else EKColor.surfaceMuted, label = "tile")

    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { requester.requestFocus() }
            .padding(horizontal = EKSpacing.sm, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        Box(Modifier.size(38.dp).background(tileBg, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            EKSymbol(icon, 19.dp, accent)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = EKFont.captionMedium, color = accent)
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                singleLine = !multiline,
                maxLines = if (multiline) 3 else 1,
                textStyle = EKFont.bodyMedium.copy(color = EKColor.textPrimary),
                cursorBrush = SolidColor(EKColor.brandBlue),
                interactionSource = source,
                keyboardOptions = KeyboardOptions(
                    capitalization = capitalization,
                    autoCorrectEnabled = keyboard == KeyboardType.Text,
                    keyboardType = keyboard,
                    imeAction = imeAction,
                ),
                keyboardActions = KeyboardActions(onAny = {
                    if (imeAction == ImeAction.Next) focus.moveFocus(FocusDirection.Down) else focus.clearFocus()
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(requester).testTag(label).semantics { contentDescription = label },
            )
            AnimatedVisibility(error != null, enter = fadeIn(), exit = fadeOut()) {
                Text(error ?: "", style = EKFont.caption, color = EKColor.error)
            }
        }
        when {
            error != null -> SFIcon("exclamationmark.circle.fill", 17.dp, EKColor.error)
            text.isNotEmpty() && !focused -> SFIcon("checkmark.circle.fill", 17.dp, EKColor.success.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun ConsentCard(checked: Boolean, error: String?, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(EKRadius.lg)
    val borderColor = when { error != null -> EKColor.error; checked -> EKColor.brandBlue.copy(alpha = 0.5f); else -> EKColor.border }
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        Row(
            Modifier.fillMaxWidth().clip(shape)
                .background(if (checked) EKColor.blueSoft.copy(alpha = 0.6f) else EKColor.surface)
                .border(1.dp, borderColor, shape)
                .clickable(onClick = onToggle)
                .semantics(mergeDescendants = true) { role = Role.Checkbox; selected = checked }
                .testTag("consent")
                .padding(EKSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
        ) {
            SFIcon(
                if (checked) "checkmark.circle.fill" else "circle", 24.dp,
                when { checked -> EKColor.brandBlue; error != null -> EKColor.error; else -> EKColor.textTertiary },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(L("completion.consent"), style = EKFont.subheadline, color = EKColor.textPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SFIcon("lock.shield", 12.dp, EKColor.textSecondary)
                    Text(L("completion.consent.note"), style = EKFont.caption, color = EKColor.textSecondary)
                }
            }
        }
        if (error != null) {
            Row(Modifier.padding(start = EKSpacing.xxs), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SFIcon("exclamationmark.circle.fill", 15.dp, EKColor.error)
                Text(error, style = EKFont.footnote, color = EKColor.error)
            }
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
