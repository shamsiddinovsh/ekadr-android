package uz.ekadr.employee.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.AppLanguage
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.Biometrics
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.core.util.trimmed
import uz.ekadr.employee.data.mock.MockDataSource
import uz.ekadr.employee.data.model.BadgeTone

// MARK: - Small shared pieces

@Composable
fun DemoBadge(modifier: Modifier = Modifier) {
    Text(
        "DEMO", fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp,
        color = Color(0.55f, 0.33f, 0f),
        modifier = modifier.background(Color(1f, 0.87f, 0.55f), CircleShape).padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("demoBadge").semantics { contentDescription = L("demo.badge.a11y") },
    )
}

/** Compact UZ / RU / EN switcher. */
@Composable
fun LanguageMenu() {
    val prefs = LocalContainer.current.preferences
    var open by remember { mutableStateOf(false) }
    Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 36.dp).background(EKColor.surface, CircleShape).border(1.dp, EKColor.border, CircleShape)
                .clickable { open = true }.padding(horizontal = 12.dp).testTag("languageMenu")
                .semantics { contentDescription = L("settings.language"); stateDescription = prefs.language.nativeName },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SFIcon("globe", 17.dp, EKColor.textPrimary)
            Text(prefs.language.shortCode, style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
        }
        DropdownMenu(open, { open = false }, containerColor = EKColor.surface) {
            AppLanguage.entries.forEach { lang ->
                DropdownMenuItem(
                    text = { Text(lang.nativeName, color = EKColor.textPrimary) },
                    trailingIcon = if (lang == prefs.language) ({ SFIcon("checkmark", 18.dp, EKColor.brandBlue) }) else null,
                    onClick = { open = false; prefs.language = lang },
                )
            }
        }
    }
}

/** Header block reused on recovery screens. */
@Composable
fun AuthHeader(icon: String, title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        IconTile(icon, tone = BadgeTone.info, size = 56.dp)
        Text(title, style = EKFont.title, color = EKColor.textPrimary)
        Text(subtitle, style = EKFont.body, color = EKColor.textSecondary)
    }
}

/** Inline message banner (form error / notice). */
@Composable
fun MessageBanner(text: String, icon: String, fg: Color, bg: Color, tag: String) {
    Row(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(EKRadius.sm)).padding(EKSpacing.sm).testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        SFIcon(icon, 18.dp, fg)
        Text(text, style = EKFont.subheadline, color = fg)
    }
}

@Composable
fun CheckboxRow(checked: Boolean, onChange: (Boolean) -> Unit, label: String) {
    Row(
        Modifier.heightIn(min = 44.dp).clickable(remember { MutableInteractionSource() }, null) { onChange(!checked); Haptics.selection() }
            .semantics { stateDescription = if (checked) L("a11y.done") else L("a11y.notDone") },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        SFIcon(if (checked) "checkmark.square.fill" else "square", 22.dp, if (checked) EKColor.brandBlue else EKColor.textTertiary)
        Text(label, style = EKFont.subheadline, color = EKColor.textPrimary)
    }
}

/** Password rules shared by reset and change-password screens. */
data class PasswordRules(val password: String, val confirmation: String) {
    val hasLength get() = password.length >= 8
    val hasLetter get() = password.any { it.isLetter() }
    val hasDigit get() = password.any { it.isDigit() }
    val matches get() = password.isNotEmpty() && password == confirmation
    val isStrong get() = hasLength && hasLetter && hasDigit
    val isValid get() = isStrong && matches
}

@Composable
fun PasswordRulesView(rules: PasswordRules) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            L("password.rule.length") to rules.hasLength, L("password.rule.letter") to rules.hasLetter,
            L("password.rule.digit") to rules.hasDigit, L("password.rule.match") to rules.matches,
        ).forEach { (text, ok) ->
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.semantics(mergeDescendants = true) { stateDescription = if (ok) L("a11y.done") else L("a11y.notDone") },
            ) {
                SFIcon(if (ok) "checkmark.circle.fill" else "circle", 16.dp, if (ok) EKColor.success else EKColor.textSecondary)
                Text(text, style = EKFont.footnote, color = if (ok) EKColor.success else EKColor.textSecondary)
            }
        }
    }
}

/** Plain full-screen scrolling page with the eKadr background. */
@Composable
fun AuthPage(onBack: (() -> Unit)? = null, spacing: androidx.compose.ui.unit.Dp = EKSpacing.xl, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(EKColor.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        if (onBack != null) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp)) {
                NavIcon("arrow.left", L("common.back"), Modifier.align(Alignment.CenterStart).testTag("navBack"), onBack)
            }
            BackHandler(onBack = onBack)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(EKSpacing.page),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

// MARK: - Splash

/**
 * Animated brand splash: the outer borders of the "e" and then the "K" draw themselves, the gradient fills in,
 * a soft light sweeps across it. Session and Home data load meanwhile.
 */
@Composable
fun SplashView() {
    val c = LocalContainer.current
    val ring = remember { Animatable(0f) }
    val chevron = remember { Animatable(0f) }
    val fill = remember { Animatable(0f) }
    val shine = remember { Animatable(-1.4f) }
    val settled = remember { Animatable(0.94f) }
    LaunchedEffect(Unit) {
        delay(100)
        launch { ring.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
        launch { chevron.animateTo(1f, tween(650, 250, FastOutSlowInEasing)) }
        launch { settled.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 30f)) }
        delay(800)
        fill.animateTo(1f, tween(450))
        delay(380 - 450L.coerceAtMost(0))
        shine.animateTo(1.4f, tween(750, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        c.session.bootstrap(preload = { c.loadAll() }, minimumDuration = 2.2)
    }
    // The splash follows the device appearance (like the launch window), not the in-app theme:
    // RootView applies `systemDark` while the splash phase is shown.
    Box(
        Modifier.fillMaxSize().background(EKColor.background).semantics { contentDescription = "eKadr. ${L("common.loading")}" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(300.dp).alpha(fill.value).blur(60.dp).background(EKColor.brandBlue.copy(alpha = 0.13f), CircleShape))
        BrandMarkReveal(150.dp, ring.value, chevron.value, fill.value, shine.value, Modifier.scale(settled.value))
    }
}

// MARK: - Onboarding

/** First-launch onboarding with three pages and a language switcher. */
@Composable
fun WelcomeView() {
    val session = LocalContainer.current.session
    data class Page(val icon: String, val secondary: String, val title: String, val text: String, val tone: BadgeTone)
    val pages = listOf(
        Page("clock.badge.checkmark.fill", "location.fill", L("welcome.page1.title"), L("welcome.page1.text"), BadgeTone.teal),
        Page("doc.text.fill", "beach.umbrella.fill", L("welcome.page2.title"), L("welcome.page2.text"), BadgeTone.info),
        Page("lock.shield.fill", "creditcard.fill", L("welcome.page3.title"), L("welcome.page3.text"), BadgeTone.success),
    )
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(EKColor.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = EKSpacing.page).padding(top = EKSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
            BrandLogo(height = 26.dp)
            Spacer(Modifier.weight(1f))
            LanguageMenu()
        }
        HorizontalPager(pager, Modifier.weight(1f)) { index ->
            val p = pages[index]
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxSize().background(p.tone.background, CircleShape))
                    Box(Modifier.size(160.dp).ekShadow(shape = CircleShape).background(EKColor.surface, CircleShape), contentAlignment = Alignment.Center) {
                        SFIcon(p.icon, 72.dp, p.tone.accent)
                    }
                    Box(
                        Modifier.offset(72.dp, (-66).dp).size(54.dp).background(EKColor.brandGradient, CircleShape).border(4.dp, EKColor.surface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { SFIcon(p.secondary, 24.dp, Color.White) }
                }
                Spacer(Modifier.height(EKSpacing.xl))
                Column(Modifier.padding(horizontal = EKSpacing.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    Text(p.title, style = EKFont.display, color = EKColor.textPrimary, textAlign = TextAlign.Center)
                    Text(p.text, style = EKFont.body, color = EKColor.textSecondary, textAlign = TextAlign.Center)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = EKSpacing.lg).semantics { contentDescription = L("a11y.page", pager.currentPage + 1, pages.size) },
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            repeat(pages.size) { i ->
                val w by animateDpAsState(if (i == pager.currentPage) 22.dp else 8.dp, label = "dot")
                Box(Modifier.size(w, 8.dp).background(if (i == pager.currentPage) EKColor.brandBlue else EKColor.border, CircleShape))
            }
        }
        Column(Modifier.padding(horizontal = EKSpacing.page).padding(bottom = EKSpacing.md), verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            val last = pager.currentPage == pages.size - 1
            PrimaryButton(if (last) L("welcome.start") else L("common.next"), Modifier.testTag("welcomeNext"), icon = if (last) "arrow.right" else null) {
                if (!last) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } else session.finishOnboarding()
            }
            SecondaryButton(L("welcome.skip"), Modifier.testTag("welcomeSkip"), kind = SecondaryKind.plain, tint = EKColor.textSecondary) { session.finishOnboarding() }
        }
    }
}

// MARK: - Login + recovery

private sealed class AuthRoute {
    data object Forgot : AuthRoute()
    data class Otp(val destination: String) : AuthRoute()
    data object NewPassword : AuthRoute()
}

/** Login + password recovery flow. */
@Composable
fun AuthFlowView() {
    var path by remember { mutableStateOf(listOf<AuthRoute>()) }
    val pop: () -> Unit = { path = path.dropLast(1) }
    AnimatedContent(
        path.lastOrNull(),
        transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut()) },
        label = "auth",
    ) { route ->
        when (route) {
            null -> LoginView { path = path + AuthRoute.Forgot }
            AuthRoute.Forgot -> ForgotPasswordView(pop) { path = path + AuthRoute.Otp(it) }
            is AuthRoute.Otp -> OTPVerificationView(route.destination, pop) { path = path + AuthRoute.NewPassword }
            AuthRoute.NewPassword -> NewPasswordView(pop) { path = emptyList() }
        }
    }
}

@Composable
fun LoginView(onForgot: () -> Unit) {
    val c = LocalContainer.current
    val session = c.session
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var identifier by remember { mutableStateOf(c.preferences.lastIdentifier) }
    var password by remember { mutableStateOf("") }
    var remember by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }
    var identifierError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        focus.clearFocus()
        identifierError = if (identifier.trimmed.isEmpty()) L("login.error.identifierRequired") else null
        passwordError = if (password.isEmpty()) L("login.error.passwordRequired") else null
        if (identifierError != null || passwordError != null) { Haptics.error(); return }
        scope.launch {
            isLoading = true
            try {
                session.login(identifier, password, remember)
                Haptics.success()
            } catch (e: Exception) {
                formError = e.userMessage
                Haptics.error()
            } finally { isLoading = false }
        }
    }

    AuthPage {
        Row(Modifier.padding(top = EKSpacing.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            BrandLogo(height = 34.dp, showsTagline = true)
            Spacer(Modifier.weight(1f))
            if (AppConfig.shared.isDemo) DemoBadge()
            LanguageMenu()
        }
        session.loginNotice?.let { MessageBanner(it, "info.circle.fill", EKColor.warning, EKColor.warningSoft, "loginNotice") }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            Text(L("login.title"), style = EKFont.display, color = EKColor.textPrimary)
            Text(L("login.subtitle"), style = EKFont.body, color = EKColor.textSecondary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
            CustomTextField(
                L("login.identifier"), identifier, { identifier = it; identifierError = null; formError = null },
                placeholder = L("login.identifier.placeholder"), icon = "person.crop.circle", error = identifierError,
                keyboard = KeyboardType.Email, capitalization = KeyboardCapitalization.None, accessibilityID = "loginIdentifier",
            )
            CustomTextField(
                L("login.password"), password, { password = it; passwordError = null; formError = null },
                placeholder = "••••••••", icon = "lock", error = passwordError, isSecure = true, imeAction = ImeAction.Go,
                accessibilityID = "loginPassword", onSubmit = { submit() },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CheckboxRow(remember, { remember = it }, L("login.remember"))
                Spacer(Modifier.weight(1f))
                Text(
                    L("login.forgot"), style = EKFont.subheadlineMedium, color = EKColor.brandBlue,
                    modifier = Modifier.heightIn(min = 44.dp).clickable(onClick = onForgot).wrapContentHeight().testTag("forgotPassword"),
                )
            }
        }
        formError?.let { MessageBanner(it, "exclamationmark.triangle.fill", EKColor.error, EKColor.errorSoft, "loginError") }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            PrimaryButton(L("login.submit"), Modifier.testTag("loginSubmit"), icon = "arrow.right.circle.fill", isLoading = isLoading) { submit() }
            if (session.canUseBiometricLogin) {
                SecondaryButton(L("login.biometric", Biometrics.name), icon = Biometrics.icon, kind = SecondaryKind.outline) {
                    scope.launch { if (!session.biometricLogin()) c.toasts.error(L("biometric.failed")) }
                }
            }
        }
        DemoNotice(L("login.demoHint", "EK-001245", MockDataSource.demoPassword), Modifier.testTag("demoHint"))
    }
}

@Composable
private fun ForgotPasswordView(onBack: () -> Unit, onSent: (String) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var identifier by remember { mutableStateOf(c.preferences.lastIdentifier) }
    var error by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    fun submit() {
        if (identifier.trimmed.isEmpty()) { error = L("login.error.identifierRequired"); return }
        scope.launch {
            isLoading = true
            try { onSent(c.session.requestPasswordReset(identifier)) } catch (e: Exception) { error = e.userMessage } finally { isLoading = false }
        }
    }
    AuthPage(onBack) {
        AuthHeader("key.fill", L("forgot.title"), L("forgot.subtitle"))
        CustomTextField(
            L("login.identifier"), identifier, { identifier = it; error = null }, placeholder = L("login.identifier.placeholder"),
            icon = "person.crop.circle", error = error, keyboard = KeyboardType.Email, capitalization = KeyboardCapitalization.None,
            imeAction = ImeAction.Send, accessibilityID = "forgotIdentifier", onSubmit = { submit() },
        )
        PrimaryButton(L("forgot.sendCode"), Modifier.testTag("forgotSubmit"), isLoading = isLoading) { submit() }
        DemoNotice(L("forgot.demoHint"))
    }
}

@Composable
private fun OTPVerificationView(destination: String, onBack: () -> Unit, onVerified: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val length = 6
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(60) }
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requester.requestFocus() }
    LaunchedEffect(Unit) { while (true) { delay(1000); if (secondsLeft > 0) secondsLeft-- } }

    fun verify() {
        if (isLoading || code.length != length) return
        scope.launch {
            isLoading = true
            try { c.session.verifyOTP(code); onVerified() } catch (e: Exception) { error = e.userMessage; Haptics.error() } finally { isLoading = false }
        }
    }

    AuthPage(onBack) {
        AuthHeader("message.badge.filled.fill", L("otp.title"), L("otp.subtitle", destination))
        Box(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) { requester.requestFocus() }) {
            BasicTextField(
                code,
                { new ->
                    val digits = new.filter { it.isDigit() }.take(length)
                    code = digits; error = null
                    if (digits.length == length) verify()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.matchParentSize().alpha(0.02f).focusRequester(requester).onFocusChanged { focused = it.isFocused }
                    .testTag("otpField").semantics { contentDescription = L("otp.title") },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                repeat(length) { i ->
                    val active = i == code.length && focused
                    val shape = RoundedCornerShape(EKRadius.sm)
                    Box(
                        Modifier.weight(1f).heightIn(min = 56.dp).background(EKColor.surface, shape)
                            .border(if (active) 1.5.dp else 1.dp, if (error != null) EKColor.error else if (active) EKColor.brandBlue else EKColor.border, shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(code.getOrNull(i)?.toString() ?: "", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary)
                    }
                }
            }
        }
        error?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SFIcon("exclamationmark.circle.fill", 15.dp, EKColor.error); Text(it, style = EKFont.footnote, color = EKColor.error)
            }
        }
        PrimaryButton(L("otp.verify"), Modifier.testTag("otpSubmit"), isLoading = isLoading, isEnabled = code.length == length) { verify() }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (secondsLeft > 0) {
                Text(L("otp.resendIn", secondsLeft), style = EKFont.subheadline.copy(fontFeatureSettings = "tnum"), color = EKColor.textSecondary)
            } else {
                Text(
                    L("otp.resend"), style = EKFont.subheadlineMedium, color = EKColor.brandBlue,
                    modifier = Modifier.heightIn(min = 44.dp).clickable { secondsLeft = 60; code = ""; c.toasts.info(L("otp.resent")) }.wrapContentHeight(),
                )
            }
        }
        DemoNotice(L("otp.demoHint", MockDataSource.demoOTP))
    }
}

@Composable
private fun NewPasswordView(onBack: () -> Unit, onDone: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }
    val rules = PasswordRules(password, confirmation)
    fun save() {
        attempted = true
        if (!rules.isValid) { Haptics.error(); return }
        scope.launch {
            isLoading = true
            try {
                c.session.resetPassword(password)
                c.toasts.success(L("newPassword.success"), L("newPassword.successMessage"))
                onDone()
            } catch (e: Exception) { c.toasts.error(e) } finally { isLoading = false }
        }
    }
    AuthPage(onBack, EKSpacing.lg) {
        AuthHeader("lock.rotation", L("newPassword.title"), L("newPassword.subtitle"))
        CustomTextField(L("newPassword.password"), password, { password = it }, icon = "lock",
            error = if (attempted && !rules.isStrong) L("newPassword.error.weak") else null, isSecure = true, accessibilityID = "newPassword")
        CustomTextField(L("newPassword.confirm"), confirmation, { confirmation = it }, icon = "lock.fill",
            error = if (attempted && !rules.matches) L("newPassword.error.mismatch") else null, isSecure = true, imeAction = ImeAction.Done, accessibilityID = "confirmPassword")
        PasswordRulesView(rules)
        PrimaryButton(L("newPassword.save"), Modifier.testTag("newPasswordSubmit"), isLoading = isLoading) { save() }
    }
}

// MARK: - Session gates

/** First sign-in with a temporary password from HR: a new password is required before anything else. */
@Composable
fun ForcedPasswordChangeView() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var attempted by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    val rules = PasswordRules(password, confirmation)
    fun save() {
        attempted = true; formError = null
        if (current.isEmpty() || !rules.isValid) { Haptics.error(); return }
        if (current == password) { formError = L("apierr.password_reused"); return }
        scope.launch {
            isLoading = true
            try {
                c.session.completeForcedPasswordChange(current, password)
                c.toasts.success(L("newPassword.success"))
            } catch (e: Exception) { formError = e.userMessage; Haptics.error() } finally { isLoading = false }
        }
    }
    AuthPage(spacing = EKSpacing.lg) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandLogo(height = 30.dp, showsWordmark = false)
            Spacer(Modifier.weight(1f))
            if (AppConfig.shared.isDemo) DemoBadge()
        }
        AuthHeader("key.horizontal", L("firstLogin.title"), L("firstLogin.subtitle"))
        CustomTextField(L("firstLogin.current"), current, { current = it }, icon = "lock",
            error = if (attempted && current.isEmpty()) L("login.error.passwordRequired") else null, isSecure = true, accessibilityID = "firstLoginCurrent")
        CustomTextField(L("newPassword.password"), password, { password = it }, icon = "lock.rotation",
            error = if (attempted && !rules.isStrong) L("newPassword.error.weak") else null, isSecure = true, accessibilityID = "firstLoginNew")
        CustomTextField(L("newPassword.confirm"), confirmation, { confirmation = it }, icon = "lock.fill",
            error = if (attempted && !rules.matches) L("newPassword.error.mismatch") else null, isSecure = true, imeAction = ImeAction.Done, accessibilityID = "firstLoginConfirm")
        PasswordRulesView(rules)
        formError?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SFIcon("exclamationmark.triangle.fill", 17.dp, EKColor.error); Text(it, style = EKFont.subheadline, color = EKColor.error) }
        }
        PrimaryButton(L("newPassword.save"), Modifier.testTag("firstLoginSave"), isLoading = isLoading) { save() }
        Text(
            L("profile.logout"), style = EKFont.subheadlineMedium, color = EKColor.textSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { c.session.logout() }.wrapContentHeight(),
        )
    }
}

/** Signed in, but `GET me` failed (offline, server down). The session is kept; nothing is guessed. */
@Composable
fun ContextUnavailableView() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var retrying by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(EKColor.background).systemBarsPadding().padding(EKSpacing.page),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(EKSpacing.md, Alignment.CenterVertically),
    ) {
        BrandLogo(height = 34.dp, showsTagline = true)
        SFIcon("wifi.exclamationmark", 48.dp, EKColor.warning, Modifier.padding(top = EKSpacing.lg))
        Text(L("context.unavailable.title"), style = EKFont.title3, color = EKColor.textPrimary)
        Text(
            c.session.profileState.errorMessage ?: L("apierr.unknown"), style = EKFont.body, color = EKColor.textSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.testTag("contextError"),
        )
        PrimaryButton(L("common.retry"), icon = "arrow.counterclockwise", isLoading = retrying) {
            scope.launch { retrying = true; c.session.retryContext(); retrying = false }
        }
        Text(
            L("profile.logout"), style = EKFont.subheadlineMedium, color = EKColor.textSecondary,
            modifier = Modifier.heightIn(min = 44.dp).clickable { c.session.logout() }.wrapContentHeight(),
        )
    }
}
