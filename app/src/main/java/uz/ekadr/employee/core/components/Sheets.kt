package uz.ekadr.employee.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** A text toolbar action ("Bekor qilish", "Tozalash"). */
data class SheetAction(val title: String, val enabled: Boolean = true, val bold: Boolean = false, val onClick: () -> Unit)

/** Toolbar row: leading action, centered title, trailing action — like an inline iOS navigation bar. */
@Composable
fun EKTitleBar(title: String, leading: SheetAction? = null, trailing: SheetAction? = null) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = EKSpacing.xs)) {
        leading?.let { ToolbarText(it, Modifier.align(Alignment.CenterStart)) }
        Text(
            title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = EKColor.textPrimary, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp),
        )
        trailing?.let { ToolbarText(it, Modifier.align(Alignment.CenterEnd)) }
    }
}

@Composable
private fun ToolbarText(a: SheetAction, modifier: Modifier) {
    Text(
        a.title, fontSize = 17.sp, fontWeight = if (a.bold) FontWeight.SemiBold else FontWeight.Normal,
        color = if (a.enabled) EKColor.brandBlue else EKColor.textTertiary,
        modifier = modifier.clickable(enabled = a.enabled, onClick = a.onClick).padding(horizontal = EKSpacing.sm, vertical = EKSpacing.sm),
    )
}

/** Full-height modal sheet with an inline title bar (iOS `.sheet` + `NavigationStack`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EKSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    leading: ((dismiss: () -> Unit) -> SheetAction)? = null,
    trailing: ((dismiss: () -> Unit) -> SheetAction)? = null,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dismiss: () -> Unit = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = EKColor.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = null,
        contentWindowInsets = { WindowInsets.statusBars },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 5.dp).background(EKColor.border, RoundedCornerShape(3.dp)))
            }
            if (title != null) EKTitleBar(title, leading?.invoke(dismiss), trailing?.invoke(dismiss))
            content(dismiss)
        }
    }
}
