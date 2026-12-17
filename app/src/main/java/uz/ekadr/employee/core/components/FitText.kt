package uz.ekadr.employee.core.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/**
 * Text that shrinks down to [minScale] of its size before it truncates: the counterpart of
 * SwiftUI's `.minimumScaleFactor`, so short labels stay whole on narrow phones.
 * Built on `onTextLayout` (no SubcomposeLayout), so it is safe inside intrinsic-size parents.
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    minScale: Float = 0.8f,
) {
    var scale by remember(text, style, maxLines) { mutableFloatStateOf(1f) }
    var settled by remember(text, style, maxLines) { mutableStateOf(false) }
    Text(
        text,
        modifier.drawWithContent { if (settled) drawContent() },
        style = style.copy(fontSize = style.fontSize * scale),
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && scale > minScale) scale = maxOf(minScale, scale - 0.05f) else settled = true
        },
    )
}
