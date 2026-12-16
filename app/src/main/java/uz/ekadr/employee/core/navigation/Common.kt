package uz.ekadr.employee.core.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.EKColor
import uz.ekadr.employee.core.components.EKScreen
import uz.ekadr.employee.core.components.EmptyStateView
import uz.ekadr.employee.core.components.LoadingView
import uz.ekadr.employee.core.components.EKSpacing
import uz.ekadr.employee.core.l10n.L

/** Shown when a route points to an item that no longer exists. */
@Composable
fun MissingItemView() {
    val router = LocalContainer.current.router
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyStateView("questionmark.folder", L("error.notFound"), message = L("error.notFound.message"), actionTitle = L("common.back")) { router.pop() }
    }
}

/** Detail screen for an item looked up by id: loading → content, or "not found" once loaded. */
@Composable
fun <T> DetailScreen(title: String, item: T?, loaded: Boolean, onBack: () -> Unit, content: @Composable ColumnScope.(T) -> Unit) {
    when {
        item != null -> EKScreen(title, onBack) { content(item) }
        !loaded -> EKScreen(title, onBack) { LoadingView() }
        else -> EKScreen(title, onBack, scrollable = false) { MissingItemView() }
    }
}
