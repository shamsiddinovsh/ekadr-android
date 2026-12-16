package uz.ekadr.employee.feature.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.MissingItemView
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.auth.LoadState
import java.io.File
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsView(initialCategory: DocumentCategory?, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.documents
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(initialCategory) }
    var query by remember { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store.load() }
    val q = query.trimmed.lowercase()
    val filtered = store.documents.filter { d -> (category == null || d.category == category) && (q.isEmpty() || "${d.title} ${d.number} ${d.issuer}".lowercase().contains(q)) }

    EKScreen(L("documents.title"), onBack, scrollable = false, contentPadding = PaddingValues(0.dp)) {
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; store.load(true); refreshing = false } }, Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = EKSpacing.md, bottom = EKSpacing.xl + LocalBottomBarReserve.current),
                verticalArrangement = Arrangement.spacedBy(EKSpacing.md),
            ) {
                SearchField(query, { query = it }, Modifier.padding(horizontal = EKSpacing.page), placeholder = L("documents.search"))
                FilterChips(
                    listOf<DocumentCategory?>(null) + DocumentCategory.entries, category, { category = it }, { it?.title ?: L("common.all") },
                    count = { k -> if (k == null) null else store.documents.count { it.category == k && it.status == DocumentStatus.pendingSignature } },
                )
                if (store.pendingCount > 0 && category == null && query.isEmpty()) {
                    Row(
                        Modifier.padding(horizontal = EKSpacing.page).fillMaxWidth().ekCard(background = EKColor.warningSoft),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
                    ) {
                        IconTile("signature", tone = BadgeTone.warning, size = 40.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(L("documents.pending.title", store.pendingCount), style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                            Text(L("documents.pending.message"), style = EKFont.footnote, color = EKColor.textSecondary)
                        }
                    }
                }
                Column(Modifier.padding(horizontal = EKSpacing.page)) {
                    AsyncContent(store.state, { store.load(true) }) {
                        if (filtered.isEmpty()) {
                            EmptyStateView(
                                if (query.isEmpty()) "folder" else "magnifyingglass",
                                if (query.isEmpty()) L("documents.empty.title") else L("common.noResults"),
                                message = if (query.isEmpty()) L("documents.empty.message") else L("common.noResults.message"),
                                actionTitle = if (category != null || query.isNotEmpty()) L("common.resetFilters") else null,
                            ) { category = null; query = "" }
                        } else Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            filtered.forEach { d -> DocumentRow(d, Modifier.ekPressable(scale = 0.99f) { c.router.push(Route.DocumentDetail(d.id)) }) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentRow(document: EmployeeDocument, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm + 2.dp, radius = EKRadius.md).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        Box {
            IconTile(document.category.icon, tone = BadgeTone.info, size = 44.dp)
            if (document.isNew) {
                Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(10.dp).background(EKColor.brandBlue, CircleShape).border(2.dp, EKColor.surface, CircleShape))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(document.title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary, maxLines = 2)
            Text("${document.number} · ${EKFormat.shortDate(document.issuedAt)}", style = EKFont.caption, color = EKColor.textSecondary)
            StatusBadge(document.status.title, tone = document.status.tone)
        }
        SFIcon("chevron.right", 12.dp, EKColor.textTertiary)
    }
}

@Composable
fun DocumentDetailView(id: String, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.documents
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<PreviewFile?>(null) }
    var confirmation by remember { mutableStateOf<ConfirmationConfig?>(null) }
    var shareFile by remember { mutableStateOf<File?>(null) }

    fun makePDF(d: EmployeeDocument): File? = PDFGenerator.make(
        context, "eKadr-${d.id}", d.title, "${d.number} · ${EKFormat.longDate(d.issuedAt)}",
        listOf(PDFGenerator.Section(L("documents.detail.title"), listOf(
            L("documents.field.employee") to (c.session.employee?.fullLegalName ?: "—"),
            L("documents.field.category") to d.category.title,
            L("documents.field.issuer") to d.issuer,
            L("documents.field.status") to d.status.title,
        ))),
        body = d.summary + "\n\n" + L("documents.pdfPlaceholder"),
    )
    LaunchedEffect(Unit) {
        store.load()
        store.markSeen(id)
        store.document(id)?.let { shareFile = makePDF(it) }
    }
    val d = store.document(id)
    if (d == null) {
        EKScreen(L("documents.detail.title"), onBack, scrollable = false) { if (store.state != LoadState.Loaded) LoadingView() else MissingItemView() }
        return
    }
    EKScreen(L("documents.detail.title"), onBack) {
        Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.md), verticalAlignment = Alignment.Top) {
                IconHeaderTile(d.category.icon)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                    Text(d.title, style = EKFont.title3, color = EKColor.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                        StatusBadge(d.status.title, Modifier.testTag("documentStatus"), tone = d.status.tone)
                        StatusBadge(d.category.title, tone = BadgeTone.neutral)
                    }
                }
            }
            Text(d.summary, style = EKFont.body, color = EKColor.textSecondary)
        }
        Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
            InfoRow(L("documents.field.number"), d.number)
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("documents.field.issued"), EKFormat.longDate(d.issuedAt))
            d.validUntil?.let { v ->
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("documents.field.validUntil"), EKFormat.longDate(v), valueColor = if (v < Instant.now()) EKColor.error else EKColor.textPrimary)
            }
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("documents.field.issuer"), d.issuer)
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("documents.field.size"), "${LPlural("unit.page", d.pages)} · ${EKFormat.fileSize(d.sizeBytes)}")
            d.acknowledgedAt?.let { a ->
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("documents.field.acknowledged"), EKFormat.dateTime(a), valueColor = EKColor.success)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            if (d.status == DocumentStatus.pendingSignature) {
                PrimaryButton(L("documents.acknowledge"), Modifier.testTag("acknowledgeDocument"), icon = "signature", kind = PrimaryKind.teal, isLoading = store.acknowledging == d.id) {
                    confirmation = ConfirmationConfig(L("documents.acknowledge.confirmTitle"), L("documents.acknowledge.confirmMessage", d.title), L("documents.acknowledge")) {
                        scope.launch { store.acknowledge(d.id) }
                    }
                }
            }
            SecondaryButton(L("documents.preview"), Modifier.testTag("previewDocument"), icon = "doc.richtext", kind = SecondaryKind.tonal) {
                (shareFile ?: makePDF(d))?.let { preview = PreviewFile(it, d.title) }
            }
            shareFile?.let { f ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).border(1.dp, EKColor.brandBlue.copy(alpha = 0.4f), RoundedCornerShape(EKRadius.md))
                        .ekPressable { PDFGenerator.share(context, f, d.title) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    SFIcon("square.and.arrow.up", 18.dp, EKColor.brandBlue); Spacer(Modifier.width(8.dp))
                    Text(L("documents.download"), style = EKFont.headline, color = EKColor.brandBlue)
                }
            }
        }
        DemoNotice(L("documents.demoNotice"))
    }
    preview?.let { PDFPreviewSheet(it) { preview = null } }
    EKConfirmation(confirmation) { confirmation = null }
}
