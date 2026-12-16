package uz.ekadr.employee.core.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.feature.auth.LoadState

@Composable
fun EmptyStateView(
    icon: String,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actionTitle: String? = null,
    action: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(EKSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        Box(Modifier.padding(bottom = EKSpacing.xs).size(88.dp).background(EKColor.blueSoft, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(62.dp).background(EKColor.surface, CircleShape), contentAlignment = Alignment.Center) {
                EKSymbol(icon, 30.dp, EKColor.logoBlue)
            }
        }
        Text(title, style = EKFont.headline, color = EKColor.textPrimary, textAlign = TextAlign.Center)
        message?.let { Text(it, style = EKFont.subheadline, color = EKColor.textSecondary, textAlign = TextAlign.Center) }
        if (actionTitle != null && action != null) {
            SecondaryButton(actionTitle, Modifier.widthIn(max = 260.dp).padding(top = EKSpacing.xs), kind = SecondaryKind.tonal, action = action)
        }
    }
}

/** Skeleton placeholders shown while content loads. */
@Composable
fun LoadingView(modifier: Modifier = Modifier, rows: Int = 4, message: String? = null) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(1f, 0.55f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
    Column(
        modifier.fillMaxWidth().alpha(a).testTag("loading").semantics(mergeDescendants = true) { contentDescription = L("common.loading") },
        verticalArrangement = Arrangement.spacedBy(EKSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm + 2.dp, radius = EKRadius.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                Box(Modifier.size(44.dp).background(EKColor.surfaceMuted, RoundedCornerShape(12.dp)))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.height(12.dp).width(180.dp).background(EKColor.surfaceMuted, RoundedCornerShape(4.dp)))
                    Box(Modifier.height(10.dp).width(240.dp).background(EKColor.surfaceMuted, RoundedCornerShape(4.dp)))
                }
            }
        }
        message?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary) }
    }
}

@Composable
fun ErrorStateView(message: String, modifier: Modifier = Modifier, title: String = L("error.title"), retry: () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(EKSpacing.xl).testTag("errorState"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        Box(Modifier.size(88.dp).background(EKColor.errorSoft, CircleShape), contentAlignment = Alignment.Center) {
            SFIcon("wifi.exclamationmark", 32.dp, EKColor.error)
        }
        Text(title, style = EKFont.headline, color = EKColor.textPrimary)
        Text(message, style = EKFont.subheadline, color = EKColor.textSecondary, textAlign = TextAlign.Center)
        SecondaryButton(L("common.retry"), Modifier.widthIn(max = 220.dp).padding(top = EKSpacing.xs), icon = "arrow.clockwise", kind = SecondaryKind.tonal, action = retry)
    }
}

/** Renders loading / error / content for a `LoadState`. */
@Composable
fun AsyncContent(state: LoadState, retry: suspend () -> Unit, loadingRows: Int = 4, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    when (state) {
        LoadState.Idle, LoadState.Loading -> LoadingView(rows = loadingRows)
        is LoadState.Failed -> ErrorStateView(state.message) { scope.launch { retry() } }
        LoadState.Loaded -> content()
    }
}

// MARK: - Confirmation dialog

data class ConfirmationConfig(
    val title: String,
    val message: String,
    val confirmTitle: String,
    val isDestructive: Boolean = false,
    val action: () -> Unit,
)

/** Native alert-based confirmation with eKadr wording. */
@Composable
fun EKConfirmation(config: ConfirmationConfig?, onDismiss: () -> Unit) {
    val c = config ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EKColor.surface,
        title = { Text(c.title, color = EKColor.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = { Text(c.message, color = EKColor.textSecondary, style = EKFont.subheadline) },
        confirmButton = {
            TextButton({ onDismiss(); c.action() }) {
                Text(c.confirmTitle, color = if (c.isDestructive) EKColor.error else EKColor.brandBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(L("common.cancel"), color = EKColor.brandBlue) } },
    )
}

/** Simple informational alert with one OK button. */
@Composable
fun EKAlert(title: String?, message: String?, onDismiss: () -> Unit, okTitle: String = L("common.ok")) {
    if (title == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EKColor.surface,
        title = { Text(title, color = EKColor.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = message?.let { { Text(it, color = EKColor.textSecondary, style = EKFont.subheadline) } },
        confirmButton = { TextButton(onDismiss) { Text(okTitle, color = EKColor.brandBlue, fontWeight = FontWeight.SemiBold) } },
    )
}

// MARK: - Screen scaffolding

/** Bare navigation icon used in the top bar ("←", calendar, gear…). */
@Composable
fun NavIcon(systemName: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(44.dp).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { EKSymbol(systemName, 24.dp) }
}

/** Bottom space reserved for the bottom bar (set by the tab host; 0 while the keyboard is shown). */
val LocalBottomBarReserve = compositionLocalOf { 0.dp }

/**
 * Standard screen: background, inline title bar with the "←" back arrow, scrolling content.
 * `onBack == null` → no back arrow (tab roots).
 */
@Composable
fun EKScreen(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    scrollable: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = EKSpacing.page, vertical = EKSpacing.md),
    spacing: Dp = EKSpacing.lg,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(EKColor.background).statusBarsPadding()) {
        EKTitleBarLayout(
            leading = { if (onBack != null) NavIcon("arrow.left", L("common.back"), Modifier.testTag("navBack"), onBack) },
            title = {
                Text(
                    title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            },
            trailing = { Row(verticalAlignment = Alignment.CenterVertically, content = actions) },
        )
        val reserve = LocalBottomBarReserve.current
        if (scrollable) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(contentPadding).padding(bottom = reserve),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().padding(bottom = if (bottomBar == null) reserve else 0.dp), content = content)
        }
        if (bottomBar != null) Box(Modifier.padding(bottom = reserve)) { bottomBar() }
    }
}


/**
 * Inline navigation bar: leading and trailing items at the edges, the title centred on the screen when it fits,
 * otherwise centred in the space left between them (iOS inline title behaviour).
 */
@Composable
private fun EKTitleBarLayout(leading: @Composable () -> Unit, title: @Composable () -> Unit, trailing: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(
        contents = listOf(leading, title, trailing),
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp),
    ) { (l, t, r), c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val lp = l.map { it.measure(loose) }
        val rp = r.map { it.measure(loose) }
        val lw = lp.maxOfOrNull { it.width } ?: 0
        val rw = rp.maxOfOrNull { it.width } ?: 0
        val gap = 8.dp.roundToPx()
        val side = maxOf(lw, rw, 44.dp.roundToPx())
        val symmetric = c.maxWidth - 2 * (side + gap)
        val asymmetric = c.maxWidth - lw - rw - 2 * gap
        val tp0 = t.map { it.measure(loose.copy(maxWidth = maxOf(0, asymmetric))) }
        val tw = tp0.maxOfOrNull { it.width } ?: 0
        layout(c.maxWidth, c.maxHeight) {
            lp.forEach { it.placeRelative(0, (c.maxHeight - it.height) / 2) }
            rp.forEach { it.placeRelative(c.maxWidth - it.width, (c.maxHeight - it.height) / 2) }
            tp0.forEach {
                val x = if (tw <= symmetric) (c.maxWidth - it.width) / 2 else lw + gap + (asymmetric - it.width) / 2
                it.placeRelative(x, (c.maxHeight - it.height) / 2)
            }
        }
    }
}
