package uz.ekadr.employee.core.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.PDFGenerator
import uz.ekadr.employee.feature.face.FullScreenCover
import uz.ekadr.employee.feature.face.coverBarsPadding
import java.io.File

/** A generated PDF to show (iOS `PreviewFile`). */
data class PreviewFile(val file: File, val title: String)

/** Full-screen PDF viewer with close and share (iOS `PDFPreviewSheet`). */
@Composable
fun PDFPreviewSheet(preview: PreviewFile, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var pages by remember(preview) { mutableStateOf<List<android.graphics.Bitmap>?>(null) }
    LaunchedEffect(preview) {
        pages = withContext(Dispatchers.IO) { runCatching { PDFGenerator.render(preview.file, 1240) }.getOrDefault(emptyList()) }
    }
    FullScreenCover(onDismiss) {
        Column(Modifier.fillMaxSize().background(EKColor.background).coverBarsPadding()) {
            EKTitleBar(
                preview.title,
                leading = SheetAction(L("common.close"), onClick = onDismiss),
                trailing = SheetAction(L("common.share")) { PDFGenerator.share(context, preview.file, preview.title) },
            )
            val list = pages
            if (list == null) LoadingView(Modifier.padding(EKSpacing.page), rows = 2)
            else LazyColumn(
                Modifier.fillMaxSize().background(EKColor.surfaceMuted).testTag("pdfPreview"),
                contentPadding = PaddingValues(EKSpacing.md),
                verticalArrangement = Arrangement.spacedBy(EKSpacing.md),
            ) {
                items(list) { bmp ->
                    Image(
                        bmp.asImageBitmap(), null,
                        Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height).shadow(4.dp, RoundedCornerShape(4.dp)),
                        contentScale = ContentScale.FillWidth,
                    )
                }
            }
        }
    }
}
