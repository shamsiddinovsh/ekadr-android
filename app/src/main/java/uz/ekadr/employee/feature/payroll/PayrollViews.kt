package uz.ekadr.employee.feature.payroll

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.l10n.LPlural
import uz.ekadr.employee.core.navigation.MissingItemView
import uz.ekadr.employee.core.navigation.Route
import uz.ekadr.employee.core.util.*
import uz.ekadr.employee.data.model.*
import uz.ekadr.employee.feature.attendance.StatGrid
import uz.ekadr.employee.feature.auth.LoadState
import java.io.File
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayrollView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.payroll
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store.load() }
    EKScreen(
        L("payroll.title"), onBack, scrollable = false, contentPadding = PaddingValues(0.dp),
        actions = {
            NavIcon(if (store.isRevealed) "eye.slash" else "eye", if (store.isRevealed) L("payroll.hide") else L("payroll.show"), Modifier.testTag("toggleSalary")) {
                scope.launch { store.toggleReveal() }
            }
        },
    ) {
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; store.load(true); refreshing = false } }, Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EKSpacing.page).padding(top = EKSpacing.md, bottom = EKSpacing.xl + LocalBottomBarReserve.current)) {
                AsyncContent(store.state, { store.load(true) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.lg)) {
                        Overview()
                        store.latestPaid?.let { p ->
                            Row(
                                Modifier.fillMaxWidth().ekPressable(scale = 0.99f) { c.router.push(Route.Payslip(p.id)) }.ekCard(),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.md),
                            ) {
                                IconTile("arrow.down.circle.fill", tone = BadgeTone.success, size = 48.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(L("payroll.latestPayment"), style = EKFont.footnote, color = EKColor.textSecondary)
                                    Text(store.amount(p.net), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = EKColor.textPrimary)
                                    Text("${p.periodTitle} · ${p.paidAt?.let { EKFormat.shortDate(it) } ?: ""}", style = EKFont.caption, color = EKColor.textSecondary)
                                }
                                SFIcon("chevron.right", 16.dp, EKColor.textTertiary)
                            }
                        }
                        Chart()
                        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            SectionHeader(L("payroll.yearTotals", Instant.now().year.toString()))
                            StatGrid(listOf(
                                { StatisticCard(L("pay.item.bonus"), store.amount(store.yearTotal(PayItemCategory.bonus)), "gift.fill", tone = BadgeTone.success) },
                                { StatisticCard(L("pay.item.overtime"), store.amount(store.yearTotal(PayItemCategory.overtime)), "clock.badge.checkmark.fill", tone = BadgeTone.info) },
                                { StatisticCard(L("payroll.deductions"), store.amount(store.yearDeductions), "minus.circle.fill", tone = BadgeTone.error) },
                                { StatisticCard(L("pay.item.allowance"), store.amount(store.yearTotal(PayItemCategory.allowance)), "plus.circle.fill", tone = BadgeTone.teal) },
                            ))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                            SectionHeader(L("payroll.history"))
                            Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.sm)) {
                                store.payslips.forEachIndexed { i, p ->
                                    Row(
                                        Modifier.fillMaxWidth().ekPressable(scale = 0.99f) { c.router.push(Route.Payslip(p.id)) }.testTag("payslip.${p.id}").padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
                                    ) {
                                        IconTile("doc.text.fill", tone = if (p.status == PayslipStatus.paid) BadgeTone.success else BadgeTone.warning, size = 38.dp)
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(p.periodTitle, style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                                            Text(p.paidAt?.let { L("payroll.paidOn", EKFormat.shortDate(it)) } ?: p.status.title, style = EKFont.caption, color = EKColor.textSecondary)
                                        }
                                        Text(store.amount(p.net), style = EKFont.subheadline.copy(fontWeight = FontWeight.SemiBold), color = EKColor.textPrimary)
                                        SFIcon("chevron.right", 12.dp, EKColor.textTertiary)
                                    }
                                    if (i < store.payslips.size - 1) HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                                }
                            }
                        }
                        DemoNotice(L("payroll.demoNotice"))
                    }
                }
            }
        }
    }
}

@Composable
private fun Overview() {
    val store = LocalContainer.current.payroll
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxWidth().background(EKColor.heroGradient, RoundedCornerShape(EKRadius.xl)).padding(EKSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(EKSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("payroll.currentSalary"), style = EKFont.subheadline, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
            Row(
                Modifier.heightIn(min = 44.dp).ekPressable { scope.launch { store.toggleReveal() } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.heightIn(min = 32.dp).background(Color.White.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SFIcon(if (store.isRevealed) "eye.slash.fill" else "eye.fill", 14.dp, Color.White)
                    Text(if (store.isRevealed) L("payroll.hide") else L("payroll.show"), style = EKFont.captionMedium, color = Color.White)
                }
            }
        }
        Text(
            store.salary?.let { store.amount(it.baseSalary) } ?: "—",
            fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, modifier = Modifier.testTag("salaryAmount"),
            style = EKFont.body.copy(fontFeatureSettings = "tnum"),
        )
        store.salary?.let { s ->
            Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                HeroMeta(L("payroll.grade"), s.grade, Modifier.weight(1f))
                HeroMeta(L("payroll.paymentDay"), L("payroll.dayOfMonth", s.paymentDay), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroMeta(title: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = EKFont.caption, color = Color.White.copy(alpha = 0.8f))
        Text(value, style = EKFont.subheadlineMedium, color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Last six paid months, net amount in millions (Swift Charts bar chart equivalent). */
@Composable
private fun Chart() {
    val store = LocalContainer.current.payroll
    val data = store.payslips.filter { it.status == PayslipStatus.paid }.take(6).reversed()
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        SectionHeader(L("payroll.chart"))
        Box(Modifier.fillMaxWidth().ekCard().semantics { contentDescription = L("payroll.chart") }, contentAlignment = Alignment.Center) {
            val max = (data.maxOfOrNull { it.net } ?: 0.0) / 1_000_000
            val top = maxOf(1, kotlin.math.ceil(max).toInt())
            val teal = EKColor.teal
            val grid = EKColor.border
            Column(Modifier.fillMaxWidth().then(if (store.isRevealed) Modifier else Modifier.blur(6.dp))) {
                Row(Modifier.fillMaxWidth().height(140.dp)) {
                    Column(Modifier.width(44.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        listOf(top, top / 2, 0).forEach { v -> Text(if (store.isRevealed) "$v mln" else "", style = EKFont.caption, color = EKColor.textSecondary) }
                    }
                    Canvas(Modifier.weight(1f).fillMaxHeight()) {
                        listOf(0f, 0.5f, 1f).forEach { f ->
                            drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), strokeWidth = 1f)
                        }
                        if (data.isEmpty()) return@Canvas
                        val slot = size.width / data.size
                        val bw = slot * 0.55f
                        data.forEachIndexed { i, p ->
                            val h = (p.net / 1_000_000 / top).toFloat() * size.height
                            val x = slot * i + (slot - bw) / 2
                            drawRoundRect(
                                Brush.verticalGradient(listOf(teal, teal.copy(alpha = 0.6f)), startY = size.height - h, endY = size.height),
                                Offset(x, size.height - h), Size(bw, h), CornerRadius(6.dp.toPx()),
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = 44.dp, top = 6.dp)) {
                    data.forEach { p ->
                        Text(EKFormat.monthName(p.period).take(3).replaceFirstChar { it.uppercase() }, style = EKFont.caption, color = EKColor.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (!store.isRevealed) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SFIcon("eye.slash", 15.dp, EKColor.textSecondary)
                    Text(L("payroll.hiddenChart"), style = EKFont.footnote, color = EKColor.textSecondary)
                }
            }
        }
    }
}

@Composable
fun PayslipDetailView(id: String, onBack: () -> Unit) {
    val c = LocalContainer.current
    val store = c.payroll
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<PreviewFile?>(null) }
    var pdf by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(Unit) { store.load() }
    val p = store.payslip(id)
    if (p == null) {
        EKScreen(L("payslip.title"), onBack, scrollable = false) { if (store.state != LoadState.Loaded) LoadingView() else MissingItemView() }
        return
    }
    fun makePDF(): File? {
        val e = c.session.employee
        val money = { d: Double -> EKFormat.money(d) }
        val line = { it: PayItem -> it.category.title + (it.note?.let { n -> " ($n)" } ?: "") }
        return PDFGenerator.make(
            context, "eKadr-${p.id}", L("payslip.pdfTitle", p.periodTitle),
            "${e?.fullLegalName ?: ""} · ${e?.id ?: ""} · ${e?.jobTitle ?: ""}",
            listOf(
                PDFGenerator.Section(L("payslip.earnings"), p.earnings.map { line(it) to money(it.amount) } + (L("payslip.total") to money(p.gross))),
                PDFGenerator.Section(L("payslip.deductions"), p.deductions.map { line(it) to "−" + money(it.amount) } + (L("payslip.total") to money(p.totalDeductions))),
                PDFGenerator.Section(L("payslip.summary"), listOf(
                    L("payslip.net") to money(p.net),
                    L("payslip.workedDays") to "${p.workedDays} / ${p.workingDays}",
                    L("payslip.status") to p.status.title,
                    L("payslip.paidAt") to (p.paidAt?.let { EKFormat.longDate(it) } ?: "—"),
                )),
            ),
        )
    }
    LaunchedEffect(store.isRevealed) { if (pdf == null) pdf = makePDF() }

    EKScreen(L("payslip.title"), onBack) {
        Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.periodTitle, style = EKFont.title3, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
                StatusBadge(p.status.title, tone = p.status.tone)
            }
            Text(L("payslip.net"), style = EKFont.footnote, color = EKColor.textSecondary)
            Text(store.amount(p.net), style = EKFont.metric, color = EKColor.textPrimary, maxLines = 1)
            val paid = p.paidAt
            if (paid != null) Text(L("payroll.paidOn", EKFormat.longDate(paid)), style = EKFont.footnote, color = EKColor.textSecondary)
            else Text(L("payslip.processingNote"), style = EKFont.footnote, color = EKColor.warningText)
            if (!store.isRevealed) {
                SecondaryButton(L("payroll.show"), Modifier.padding(top = EKSpacing.xs), icon = "eye", kind = SecondaryKind.tonal) { scope.launch { store.toggleReveal() } }
            }
        }
        ItemsCard(L("payslip.earnings"), p.earnings, p.gross, BadgeTone.success)
        ItemsCard(L("payslip.deductions"), p.deductions, p.totalDeductions, BadgeTone.error)
        Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
            InfoRow(L("payslip.workedDays"), "${p.workedDays} / ${p.workingDays}", icon = "calendar")
            HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
            InfoRow(L("payslip.overtimeHours"), LPlural("unit.hour", p.overtimeHours), icon = "clock")
            store.salary?.let { s ->
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("payslip.bank"), s.bankName, icon = "building.columns")
                HorizontalDivider(color = EKColor.panelBorder, thickness = 0.5.dp)
                InfoRow(L("payslip.card"), s.cardMasked, icon = "creditcard")
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            PrimaryButton(L("payslip.preview"), Modifier.testTag("previewPayslip"), icon = "doc.richtext") {
                scope.launch {
                    // Salary documents require the same reveal (and biometric check) as on-screen amounts.
                    if (!store.isRevealed) store.toggleReveal()
                    if (!store.isRevealed) return@launch
                    val f = pdf ?: makePDF() ?: return@launch
                    preview = PreviewFile(f, p.periodTitle)
                }
            }
            val f = pdf
            if (f != null && store.isRevealed) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).background(EKColor.brandBlue.copy(alpha = 0.1f), RoundedCornerShape(EKRadius.md))
                        .ekPressable { PDFGenerator.share(context, f, p.periodTitle) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    SFIcon("square.and.arrow.down", 18.dp, EKColor.brandBlue); Spacer(Modifier.width(8.dp))
                    Text(L("payslip.download"), style = EKFont.headline, color = EKColor.brandBlue)
                }
            }
        }
        DemoNotice(L("payslip.demoNotice"))
    }
    preview?.let { PDFPreviewSheet(it) { preview = null } }
}

@Composable
private fun ItemsCard(title: String, items: List<PayItem>, total: Double, tone: BadgeTone) {
    val store = LocalContainer.current.payroll
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
        SectionHeader(title)
        Column(Modifier.fillMaxWidth().ekCard(padding = EKSpacing.md)) {
            items.forEach { item ->
                Row(Modifier.padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    IconTile(item.category.icon, tone = tone, size = 34.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.category.title, style = EKFont.subheadline, color = EKColor.textPrimary)
                        item.note?.let { Text(it, style = EKFont.caption, color = EKColor.textSecondary) }
                    }
                    Text(
                        (if (item.category.isDeduction) "−" else "") + store.amount(item.amount),
                        style = EKFont.subheadline.copy(fontWeight = FontWeight.SemiBold),
                        color = if (item.category.isDeduction) EKColor.error else EKColor.textPrimary,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = EKColor.panelBorder, thickness = 0.5.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L("payslip.total"), style = EKFont.subheadlineMedium, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
                Text(store.amount(total), style = EKFont.headline.copy(fontWeight = FontWeight.Bold), color = tone.foreground)
            }
        }
    }
}
