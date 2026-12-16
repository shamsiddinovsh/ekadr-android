package uz.ekadr.employee.feature.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.ekadr.employee.R
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.AppLanguage
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.auth.PasswordRules
import uz.ekadr.employee.feature.auth.PasswordRulesView
import java.time.Instant

@Composable
private fun SettingsGroup(title: String, build: ListGroupScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        Text(title.uppercase(), style = EKFont.captionMedium, color = EKColor.textSecondary, modifier = Modifier.padding(start = EKSpacing.xs))
        ListGroup(build = build)
    }
}

@Composable
fun SettingsView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val prefs = c.preferences
    var confirmation by remember { mutableStateOf<ConfirmationConfig?>(null) }
    @Suppress("UNUSED_VARIABLE") val revision = c.demoRevision // re-read the demo policy after changes
    val lang = prefs.language.nativeName
    val theme = prefs.theme.title
    EKScreen(L("settings.title"), onBack) {
        SettingsGroup(L("settings.general")) {
            row { NavigationRow(L("settings.language"), icon = "globe", tone = BadgeTone.neutral, value = lang) { c.router.push(Route.Language) } }
            row { NavigationRow(L("settings.appearance"), icon = "circle.lefthalf.filled", tone = BadgeTone.neutral, value = theme) { c.router.push(Route.Appearance) } }
            row { NavigationRow(L("settings.notifications"), icon = "bell", tone = BadgeTone.neutral) { c.router.push(Route.NotificationSettings) } }
        }
        SettingsGroup(L("settings.securityPrivacy")) {
            row { NavigationRow(L("settings.security"), icon = "lock.shield", tone = BadgeTone.neutral) { c.router.push(Route.Security) } }
            row { NavigationRow(L("settings.privacy"), icon = "hand.raised", tone = BadgeTone.neutral) { c.router.push(Route.Privacy) } }
        }
        SettingsGroup(L("settings.support")) {
            row { NavigationRow(L("profile.hr"), icon = "headset", tone = BadgeTone.neutral) { c.router.push(Route.HRContact) } }
            row { NavigationRow(L("settings.about"), icon = "info.circle", tone = BadgeTone.neutral, value = AppInfo.version) { c.router.push(Route.About) } }
        }
        val policy = c.demoPolicy
        if (policy != null) {
            val simulate = prefs.simulateNetworkErrors
            SettingsGroup(L("settings.demo")) {
                row { ToggleRow(L("settings.demo.requireLocation"), policy.requireLocation, { c.setDemoPolicy(requireLocation = it) }, subtitle = L("settings.demo.policyHint"), icon = "location", tone = BadgeTone.info) }
                row { ToggleRow(L("settings.demo.requireFace"), policy.requireFace, { c.setDemoPolicy(requireFace = it) }, subtitle = L("settings.demo.policyHint"), icon = "faceid", tone = BadgeTone.info) }
                row { ToggleRow(L("settings.demo.networkErrors"), simulate, { prefs.simulateNetworkErrors = it }, subtitle = L("settings.demo.networkErrorsHint"), icon = "wifi.exclamationmark", tone = BadgeTone.warning) }
                row {
                    NavigationRow(L("settings.demo.reset"), subtitle = L("settings.demo.resetHint"), icon = "arrow.counterclockwise", destructive = true) {
                        confirmation = ConfirmationConfig(L("settings.demo.reset"), L("settings.demo.resetConfirm"), L("settings.demo.resetAction"), isDestructive = true) {
                            c.resetDemo()
                            c.toasts.success(L("settings.demo.resetDone"))
                        }
                    }
                }
            }
        }
    }
    EKConfirmation(confirmation) { confirmation = null }
}

@Composable
fun LanguageSettingsView(onBack: () -> Unit) {
    val prefs = LocalContainer.current.preferences
    val current = prefs.language
    EKScreen(L("settings.language"), onBack, spacing = EKSpacing.md) {
        ListGroup {
            AppLanguage.entries.forEach { lang ->
                row {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).ekPressable(scale = 1f) { Haptics.selection(); prefs.language = lang }
                            .testTag("language.${lang.name}").semantics { selected = lang == current },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
                    ) {
                        Box(Modifier.size(36.dp).background(EKColor.blueSoft, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                            Text(lang.shortCode, style = EKFont.footnote.copy(fontWeight = FontWeight.Bold), color = EKColor.brandBlue)
                        }
                        Text(lang.nativeName, style = EKFont.body, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
                        if (lang == current) SFIcon("checkmark.circle.fill", 20.dp, EKColor.teal)
                    }
                }
            }
        }
        Text(L("settings.language.hint"), style = EKFont.footnote, color = EKColor.textSecondary)
    }
}

@Composable
fun AppearanceSettingsView(onBack: () -> Unit) {
    val prefs = LocalContainer.current.preferences
    EKScreen(L("settings.appearance"), onBack, spacing = EKSpacing.md) {
        Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            ThemePreference.entries.forEach { theme ->
                val sel = theme == prefs.theme
                val shape = RoundedCornerShape(EKRadius.lg)
                Column(
                    Modifier.weight(1f).ekPressable { Haptics.selection(); prefs.theme = theme }
                        .background(EKColor.surface, shape).border(if (sel) 2.dp else 1.dp, if (sel) EKColor.brandBlue else EKColor.border, shape)
                        .padding(vertical = EKSpacing.md).testTag("theme.${theme.name}").semantics { selected = sel },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm),
                ) {
                    ThemePreviewBox(theme)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        SFIcon(theme.icon, 14.dp, if (sel) EKColor.brandBlue else EKColor.textPrimary)
                        Text(theme.title, style = EKFont.subheadlineMedium, color = if (sel) EKColor.brandBlue else EKColor.textPrimary, maxLines = 1)
                    }
                    SFIcon(if (sel) "checkmark.circle.fill" else "circle", 20.dp, if (sel) EKColor.brandBlue else EKColor.textTertiary)
                }
            }
        }
        Text(L("settings.appearance.hint"), style = EKFont.footnote, color = EKColor.textSecondary)
    }
}

@Composable
private fun ThemePreviewBox(theme: ThemePreference) {
    val light = Triple(hex(0xF6F9FA), Color.White, hex(0x0B2033))
    val dark = Triple(hex(0x0A1118), hex(0x121C25), hex(0x0F2638))
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.size(64.dp, 96.dp).clip(shape).border(1.dp, EKColor.border, shape)) {
        if (theme == ThemePreference.system) { Mini(light, Modifier.weight(1f)); Mini(dark, Modifier.weight(1f)) }
        else Mini(if (theme == ThemePreference.dark) dark else light, Modifier.weight(1f))
    }
}

@Composable
private fun Mini(c: Triple<Color, Color, Color>, modifier: Modifier) {
    Column(modifier.fillMaxHeight().background(c.first).padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().height(26.dp).background(c.third, RoundedCornerShape(4.dp)))
        Box(Modifier.fillMaxWidth().height(14.dp).background(c.second, RoundedCornerShape(4.dp)))
        Box(Modifier.fillMaxWidth().height(14.dp).background(c.second, RoundedCornerShape(4.dp)))
    }
}

@Composable
fun NotificationSettingsView(onBack: () -> Unit) {
    val prefs = LocalContainer.current.preferences
    val n = prefs.notifications
    fun set(f: (NotificationPreferences) -> NotificationPreferences) { prefs.notifications = f(prefs.notifications) }
    EKScreen(L("settings.notifications"), onBack) {
        ListGroup {
            row { ToggleRow(L("notifSettings.attendance"), n.attendanceReminders, { v -> set { it.copy(attendanceReminders = v) } }, subtitle = L("notifSettings.attendanceHint"), icon = "clock", tone = BadgeTone.teal) }
            row { ToggleRow(L("notifSettings.requests"), n.requestUpdates, { v -> set { it.copy(requestUpdates = v) } }, icon = "doc.text", tone = BadgeTone.info) }
            row { ToggleRow(L("notifSettings.payroll"), n.payroll, { v -> set { it.copy(payroll = v) } }, icon = "creditcard", tone = BadgeTone.success) }
            row { ToggleRow(L("notifSettings.tasks"), n.tasks, { v -> set { it.copy(tasks = v) } }, icon = "checklist", tone = BadgeTone.warning) }
            row { ToggleRow(L("notifSettings.news"), n.news, { v -> set { it.copy(news = v) } }, icon = "megaphone", tone = BadgeTone.warning) }
        }
        if (n.attendanceReminders) {
            Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                Text(L("notifSettings.reminderTime"), style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                EKSegmentedControl(listOf(5, 10, 15, 30), n.reminderMinutes, { v -> set { it.copy(reminderMinutes = v) } }, { LPlural("unit.minute", it) })
            }
        }
        ListGroup {
            row { ToggleRow(L("notifSettings.sound"), n.sound, { v -> set { it.copy(sound = v) } }, icon = "speaker.wave.2", tone = BadgeTone.neutral) }
        }
        DemoNotice(L("notifSettings.demo"))
    }
}

@Composable
fun SecuritySettingsView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val prefs = c.preferences
    val scope = rememberCoroutineScope()
    val bio = prefs.biometricEnabled
    val remember = prefs.rememberSession
    val hide = prefs.hideSalary
    EKScreen(L("settings.security"), onBack) {
        ListGroup {
            row {
                ToggleRow(
                    L("security.biometric", Biometrics.name), bio,
                    { enable ->
                        scope.launch {
                            if (enable) {
                                val ok = Biometrics.authenticate(L("biometric.reason.enable"))
                                c.session.setBiometricLogin(ok)
                                if (ok) c.toasts.success(L("security.biometricOn", Biometrics.name)) else c.toasts.error(L("biometric.failed"))
                            } else {
                                c.session.setBiometricLogin(false)
                                c.toasts.info(L("security.biometricOff", Biometrics.name))
                            }
                        }
                    },
                    Modifier.testTag("biometricToggle"),
                    subtitle = if (Biometrics.isAvailable) L("security.biometricHint") else L("security.biometricUnavailable"),
                    icon = Biometrics.icon, tone = BadgeTone.teal, enabled = Biometrics.isAvailable,
                )
            }
            row { ToggleRow(L("security.remember"), remember, { c.session.setRememberSession(it) }, subtitle = L("security.rememberHint"), icon = "person.badge.key", tone = BadgeTone.info) }
            row { ToggleRow(L("security.hideSalary"), hide, { prefs.hideSalary = it }, subtitle = L("security.hideSalaryHint"), icon = "eye.slash", tone = BadgeTone.success) }
        }
        ListGroup {
            row { NavigationRow(L("security.changePassword"), icon = "key", tone = BadgeTone.neutral) { c.router.push(Route.ChangePassword) } }
        }
        DemoNotice(L("security.demo"))
    }
}

@Composable
fun ChangePasswordView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }
    var currentError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val rules = PasswordRules(password, confirmation)
    EKScreen(L("security.changePassword"), onBack, spacing = EKSpacing.md) {
        CustomTextField(
            L("security.currentPassword"), current, { current = it; currentError = null }, icon = "lock",
            error = currentError ?: if (attempted && current.isEmpty()) L("validation.required") else null, isSecure = true,
        )
        CustomTextField(
            L("newPassword.password"), password, { password = it }, icon = "lock.rotation",
            error = if (attempted && !(rules.hasLength && rules.hasLetter && rules.hasDigit)) L("newPassword.error.weak") else null, isSecure = true,
        )
        CustomTextField(
            L("newPassword.confirm"), confirmation, { confirmation = it }, icon = "lock.fill",
            error = if (attempted && !rules.matches) L("newPassword.error.mismatch") else null, isSecure = true,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        )
        PasswordRulesView(rules)
        PrimaryButton(L("common.save"), Modifier.padding(top = EKSpacing.xs), isLoading = saving) {
            attempted = true
            if (current.isEmpty() || !rules.isValid) { Haptics.error(); return@PrimaryButton }
            scope.launch {
                saving = true
                try {
                    c.session.changePassword(current, password)
                    c.toasts.success(L("security.passwordChanged"))
                    c.router.pop()
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    currentError = e.userMessage
                    Haptics.error()
                } finally { saving = false }
            }
        }
    }
}

@Composable
fun PrivacyView(onBack: () -> Unit) {
    val prefs = LocalContainer.current.preferences
    val hide = prefs.hideSalary
    EKScreen(L("settings.privacy"), onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            EK3DIcon(EK3DKind.eye, 56.dp)
            Text(L("privacy.title"), style = EKFont.title3, color = EKColor.textPrimary)
            Text(L("privacy.intro"), style = EKFont.body, color = EKColor.textSecondary)
        }
        (1..4).forEach { i ->
            Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(L("privacy.section$i.title"), style = EKFont.headline, color = EKColor.textPrimary)
                Text(L("privacy.section$i.text"), style = EKFont.subheadline, color = EKColor.textSecondary)
            }
        }
        ListGroup {
            row { ToggleRow(L("security.hideSalary"), hide, { prefs.hideSalary = it }, subtitle = L("security.hideSalaryHint"), icon = "eye.slash", tone = BadgeTone.success) }
        }
    }
}

@Composable
fun AboutView(onBack: () -> Unit) {
    val c = LocalContainer.current
    EKScreen(L("settings.about"), onBack) {
        Column(Modifier.fillMaxWidth().padding(top = EKSpacing.lg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            Image(painterResource(R.drawable.brand_mark), null, Modifier.width(96.dp))
            Text("eKadr", fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp, color = EKColor.dynamic(0x171367, 0xFFFFFF))
            Text(L("about.tagline"), style = EKFont.subheadline, color = EKColor.textSecondary, textAlign = TextAlign.Center)
            Text(L("about.version", AppInfo.version), style = EKFont.footnote, color = EKColor.textTertiary)
        }
        Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            Text(L("about.description"), style = EKFont.body, color = EKColor.textPrimary)
            DemoNotice(L("about.demoNotice"))
        }
        Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
            InfoRow(L("about.platform"), "Android · Jetpack Compose")
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("about.languages"), AppLanguage.entries.joinToString(", ") { it.nativeName })
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("about.support"), c.session.context?.hrContact?.email ?: "—")
        }
        Text("© ${Instant.now().year} eKadr", style = EKFont.caption, color = EKColor.textTertiary, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}
