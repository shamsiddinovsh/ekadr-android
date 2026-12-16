package uz.ekadr.employee.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.navigation.AppTab
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.navigation.RouteView
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.feature.attendance.AttendanceFlowSheet
import uz.ekadr.employee.feature.attendance.AttendanceView
import uz.ekadr.employee.feature.home.HomeView
import uz.ekadr.employee.feature.profile.ProfileView
import uz.ekadr.employee.feature.requests.RequestsView

/** Bottom bar height (iOS `MainTabView.barHeight`). */
val BottomBarHeight = 62.dp

/** Root of the signed-in experience: four per-tab navigation stacks and the custom bottom bar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainTabView() {
    val c = LocalContainer.current
    val router = c.router
    val tab = router.selectedTab
    val path = router.path(tab)
    val keyboardVisible = WindowInsets.isImeVisible
    val navBottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val saveable = rememberSaveableStateHolder()

    LaunchedEffect(Unit) { c.loadAll() }

    // System back: pop the tab's stack, then return to Home, then leave the app.
    BackHandler(enabled = path.isNotEmpty() || tab != AppTab.home) {
        if (path.isNotEmpty()) router.pop() else router.select(AppTab.home)
    }

    Box(Modifier.fillMaxSize().background(EKColor.background)) {
        CompositionLocalProvider(LocalBottomBarReserve provides if (keyboardVisible) 0.dp else BottomBarHeight + navBottom) {
            Box(Modifier.fillMaxSize().imePadding()) {
                // Each (tab, depth, route) keeps its own saved state (scroll positions, form input).
                AnimatedContent(
                    targetState = Triple(tab, path.size, path.lastOrNull()),
                    transitionSpec = {
                        when {
                            targetState.first != initialState.first -> fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                            targetState.second > initialState.second ->
                                (slideInHorizontally(tween(280)) { it / 3 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(280)) { -it / 6 } + fadeOut(tween(200)))
                            targetState.second < initialState.second ->
                                (slideInHorizontally(tween(280)) { -it / 6 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(280)) { it / 3 } + fadeOut(tween(200)))
                            else -> fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                        }
                    },
                    label = "nav",
                ) { (t, depth, route) ->
                    saveable.SaveableStateProvider("$t/$depth/${route ?: "root"}") {
                        if (route == null) TabRoot(t) else RouteView(route) { router.pop() }
                    }
                }
            }
        }
        AnimatedVisibility(
            !keyboardVisible, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            CustomBottomNavigation(tab) { router.select(it) }
        }
    }
    if (c.attendanceFlow.isPresented) AttendanceFlowSheet()
}

@Composable
private fun TabRoot(tab: AppTab) {
    when (tab) {
        AppTab.home -> HomeView()
        AppTab.attendance -> AttendanceView()
        AppTab.requests -> RequestsView()
        AppTab.profile -> ProfileView()
    }
}

@Composable
fun CustomBottomNavigation(current: AppTab, onSelect: (AppTab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(EKColor.surface)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(EKColor.border))
        Row(Modifier.fillMaxWidth().height(BottomBarHeight).padding(top = 8.dp).padding(horizontal = EKSpacing.xs), verticalAlignment = Alignment.Top) {
            AppTab.entries.forEach { tab ->
                val isSel = tab == current
                val color = if (isSel) EKColor.brandBlue else EKColor.textSecondary
                Column(
                    Modifier.weight(1f).heightIn(min = 50.dp)
                        .ekPressable(scale = 1f) { if (!isSel) Haptics.selection(); onSelect(tab) }
                        .testTag("tab.${tab.name}")
                        .semantics(mergeDescendants = true) { contentDescription = tab.title; selected = isSel; role = Role.Tab },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(Modifier.size(48.dp, 28.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.animation.AnimatedVisibility(
                            isSel,
                            enter = scaleIn(spring(0.75f, Spring.StiffnessMediumLow), initialScale = 0.6f) + fadeIn(),
                            exit = scaleOut(targetScale = 0.6f) + fadeOut(),
                        ) { Box(Modifier.fillMaxSize().background(EKColor.blueSoft, RoundedCornerShape(10.dp))) }
                        EKGlyphView(tab.glyph, 23.dp, color, if (isSel) 1.8f else 1.6f)
                    }
                    Text(tab.title, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium, color = color, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}
