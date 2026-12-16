package uz.ekadr.employee.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import uz.ekadr.employee.core.components.EKAppearance
import uz.ekadr.employee.core.components.EKColor
import uz.ekadr.employee.core.components.ToastHost
import uz.ekadr.employee.data.model.ThemePreference
import uz.ekadr.employee.feature.auth.*
import uz.ekadr.employee.feature.face.FaceSetupView

/** Switches between the authentication flow and the main app; applies theme and language. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RootView(onDarkChange: (Boolean) -> Unit) {
    val c = LocalContainer.current
    val phase = c.session.phase
    val systemDark = isSystemInDarkTheme()
    val dark = when {
        phase == SessionStore.Phase.splash -> systemDark // the splash follows the device, like the launch window
        c.preferences.theme == ThemePreference.dark -> true
        c.preferences.theme == ThemePreference.light -> false
        else -> systemDark
    }
    // Set before children compose so every EKColor read in this frame uses the right palette.
    if (EKAppearance.isDark != dark) EKAppearance.isDark = dark
    LaunchedEffect(dark) { onDarkChange(dark) }

    val scheme = if (dark) darkColorScheme(primary = EKColor.brandBlue, background = EKColor.background, surface = EKColor.surface)
    else lightColorScheme(primary = EKColor.brandBlue, background = EKColor.background, surface = EKColor.surface)

    MaterialTheme(colorScheme = scheme) {
        // Rebuild every view when the language changes.
        key(c.preferences.language, c.demoRevision) {
            // Test tags double as resource ids, so UI tests / uiautomator can find them (iOS accessibilityIdentifier).
            Box(Modifier.fillMaxSize().background(EKColor.background).semantics { testTagsAsResourceId = true }) {
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = {
                        when {
                            initialState == SessionStore.Phase.splash -> fadeIn(tween(400)) togetherWith (fadeOut(tween(400)) + scaleOut(tween(400), targetScale = 1.12f))
                            targetState == SessionStore.Phase.profileCompletion -> slideInHorizontally(tween(400)) { it } togetherWith fadeOut(tween(300))
                            else -> fadeIn(tween(400)) togetherWith fadeOut(tween(400))
                        }
                    },
                    label = "phase",
                ) { p ->
                    when (p) {
                        SessionStore.Phase.splash -> SplashView()
                        SessionStore.Phase.onboarding -> WelcomeView()
                        SessionStore.Phase.login -> AuthFlowView()
                        SessionStore.Phase.passwordChange -> ForcedPasswordChangeView()
                        SessionStore.Phase.profileCompletion -> ProfileCompletionView()
                        SessionStore.Phase.faceSetup -> FaceSetupView()
                        SessionStore.Phase.contextUnavailable -> ContextUnavailableView()
                        SessionStore.Phase.biometricSetup -> BiometricSetupView()
                        SessionStore.Phase.main -> {
                            LaunchedEffect(Unit) { c.consumePendingLink() }
                            MainTabView()
                        }
                    }
                }
                ToastHost(c.toasts)
            }
        }
    }
}
