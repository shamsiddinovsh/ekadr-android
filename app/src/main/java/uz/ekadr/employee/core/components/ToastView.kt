package uz.ekadr.employee.core.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uz.ekadr.employee.core.l10n.L

@Composable
fun ToastView(toast: ToastMessage, onDismiss: () -> Unit) {
    val tint = when (toast.style) {
        ToastMessage.Style.success -> EKColor.success
        ToastMessage.Style.error -> EKColor.error
        ToastMessage.Style.info -> EKColor.brandBlue
        ToastMessage.Style.warning -> EKColor.warning
    }
    val icon = when (toast.style) {
        ToastMessage.Style.success -> "checkmark.circle.fill"
        ToastMessage.Style.error -> "exclamationmark.octagon.fill"
        ToastMessage.Style.info -> "info.circle.fill"
        ToastMessage.Style.warning -> "exclamationmark.triangle.fill"
    }
    val shape = RoundedCornerShape(EKRadius.md)
    Row(
        Modifier
            .padding(horizontal = EKSpacing.md)
            .fillMaxWidth()
            .ekShadow(shape = shape)
            .background(EKColor.surface, shape)
            .border(1.dp, tint.copy(alpha = 0.35f), shape)
            .padding(start = EKSpacing.md, end = EKSpacing.xs, top = EKSpacing.sm, bottom = EKSpacing.sm)
            .testTag("toast")
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        SFIcon(icon, 22.dp, tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(toast.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
            toast.message?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary) }
        }
        Box(
            Modifier.size(28.dp).clickable(onClick = onDismiss).semantics { contentDescription = L("common.close") },
            contentAlignment = Alignment.Center,
        ) { SFIcon("xmark", 13.dp, EKColor.textTertiary) }
    }
}

/** Top overlay presenting the current toast (iOS `ToastOverlay`). Place it last in a full-screen Box. */
@Composable
fun BoxScope.ToastHost(center: ToastCenter) {
    val current = center.current
    var last by remember { mutableStateOf<ToastMessage?>(null) }
    if (current != null) last = current
    AnimatedVisibility(
        visible = current != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = EKSpacing.xs),
    ) {
        last?.let { t ->
            Box(Modifier.pointerInput(t.id) {
                detectVerticalDragGestures { _, drag -> if (drag < -10) center.dismiss() }
            }) { ToastView(t) { center.dismiss() } }
        }
    }
}
