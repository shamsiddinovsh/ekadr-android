package uz.ekadr.employee.feature.face

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import uz.ekadr.employee.app.LocalContainer
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.network.APIError
import uz.ekadr.employee.core.network.userMessage
import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.core.util.PermissionBridge
import uz.ekadr.employee.data.mock.DemoTenant
import uz.ekadr.employee.data.model.BadgeTone
import uz.ekadr.employee.data.model.FaceEnrollmentInfo
import uz.ekadr.employee.data.model.FaceEnrollmentState
import uz.ekadr.employee.data.repo.FacePose
import uz.ekadr.employee.data.repo.FaceSession
import uz.ekadr.employee.feature.auth.CheckboxRow
import uz.ekadr.employee.feature.auth.DemoBadge

/** Bar insets the content of a [FullScreenCover] must keep clear of (null outside a cover). */
val LocalCoverInsets = staticCompositionLocalOf<WindowInsets?> { null }

/**
 * `systemBarsPadding()` that also works inside a [FullScreenCover]: a Compose dialog window gets no reliable
 * bar insets (it may start below the status bar and still run under the gesture bar), so there the padding is
 * computed from where the window actually sits against the activity's bars.
 */
@Composable
fun Modifier.coverBarsPadding(): Modifier {
    val cover = LocalCoverInsets.current
    return if (cover != null) this.windowInsetsPadding(cover) else this.systemBarsPadding()
}

/** Full-screen modal (iOS `fullScreenCover`). Content should use [coverBarsPadding] instead of `systemBarsPadding()`. */
@Composable
fun FullScreenCover(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // Read the bars from the activity window itself: inside another cover (camera opened from enrollment) the local
    // view belongs to a dialog that has no bar insets.
    val context = LocalContext.current
    val fallbackView = LocalView.current
    val decor = remember(context) {
        generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()?.window?.decorView
    } ?: fallbackView.rootView
    val bars = androidx.core.view.ViewCompat.getRootWindowInsets(decor)
        ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    val barTop = bars?.top ?: 0
    val barBottom = bars?.bottom ?: 0
    val screenHeight = decor.height
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                it.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                WindowCompat.getInsetsController(it, it.decorView).apply {
                    isAppearanceLightStatusBars = !EKAppearance.isDark
                    isAppearanceLightNavigationBars = !EKAppearance.isDark
                }
            }
        }
        var top by remember { mutableIntStateOf(barTop) }
        var bottom by remember { mutableIntStateOf(barBottom) }
        Box(
            Modifier.fillMaxSize().onGloballyPositioned { c ->
                val y = c.positionOnScreen().y.toInt()
                top = (barTop - y).coerceAtLeast(0)
                bottom = if (screenHeight > 0) (y + c.size.height - (screenHeight - barBottom)).coerceAtLeast(0) else barBottom
            },
        ) {
            CompositionLocalProvider(LocalCoverInsets provides WindowInsets(0, top, 0, bottom)) { content() }
        }
    }
}

enum class FaceFlowMode { setup, settings }

private sealed class EnrollStep {
    data object Intro : EnrollStep()
    data object Capture : EnrollStep()
    data object Review : EnrollStep()
    data object Uploading : EnrollStep()
    data object Success : EnrollStep()
    data class Failed(val message: String) : EnrollStep()
    data class CameraProblem(val code: String) : EnrollStep()
}

private enum class HeroTone { idle, waiting, done, problem }

private val infoKeys = listOf("why", "what", "use", "protect", "delete", "alternative")
private val infoIcons = mapOf(
    "why" to "checkmark.shield", "what" to "camera", "use" to "clock.badge.checkmark",
    "protect" to "lock.shield", "delete" to "trash", "alternative" to "person.badge.clock",
)
private val poseIcons = mapOf(FacePose.front to "face.smiling", FacePose.left to "arrow.turn.up.left", FacePose.right to "arrow.turn.up.right")

/**
 * Guided face enrollment, Face ID–style. Every step shares one layout: a dark hero panel with the tick ring
 * (pulsing while waiting, green when done, red on a problem), a centred title, the step's content, and a bottom
 * bar pinned above the navigation bar with the step's actions.
 *
 * Flow: what / why / how protected + explicit consent (with the privacy policy link) on ONE screen → front, left
 * and right captured in ONE camera session → review of all three → a single upload → result.
 * Raw captures live only in memory until uploaded.
 */
@Composable
fun FaceEnrollmentFlowView(mode: FaceFlowMode, onFinish: (FaceEnrollmentInfo?) -> Unit) {
    val c = LocalContainer.current
    val session = c.session
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var step by remember { mutableStateOf<EnrollStep>(EnrollStep.Intro) }
    var agreed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var faceSession by remember { mutableStateOf<FaceSession?>(null) }
    var captures by remember { mutableStateOf(mapOf<FacePose, ByteArray>()) }
    var issues by remember { mutableStateOf(mapOf<FacePose, String>()) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var cameraPoses by remember { mutableStateOf(listOf<FacePose>()) }
    var showCamera by remember { mutableStateOf(false) }
    val poses = faceSession?.requiredPoses ?: FacePose.entries
    val allCaptured = poses.all { captures[it] != null }

    fun openCamera(shots: List<FacePose>) {
        if (shots.isEmpty()) return
        cameraPoses = shots; showCamera = true
    }

    fun acceptConsent() = scope.launch {
        busy = true
        try {
            session.updateFaceEnrollment(c.faces.giveConsent(DemoTenant.consentVersion))
            faceSession = c.faces.startEnrollment()
            captures = emptyMap(); issues = emptyMap(); sendError = null
            step = EnrollStep.Capture
            openCamera(faceSession?.requiredPoses ?: FacePose.entries)
        } catch (e: Exception) {
            step = EnrollStep.Failed(e.userMessage)
        } finally { busy = false }
    }

    fun submit() = scope.launch {
        val s = faceSession ?: return@launch
        if (!allCaptured) return@launch
        busy = true; sendError = null; step = EnrollStep.Uploading
        try {
            val r = c.faces.submitEnrollment(s.id, captures)
            val info = r.enrollment
            if (!r.accepted || info == null) {
                val rejected = r.issues ?: emptyList()
                issues = rejected.associateBy({ it.pose }, { it.issue })
                // Drop the rejected photos at once; the accepted ones stay (in memory) so only the bad ones are retaken.
                captures = captures - rejected.map { it.pose }.toSet()
                if (issues.isEmpty()) sendError = L("enroll.failed.message")
                step = EnrollStep.Review
                return@launch
            }
            captures = emptyMap(); issues = emptyMap() // drop the images as soon as the server has them
            session.updateFaceEnrollment(info)
            if (info.state == FaceEnrollmentState.enrolled) Haptics.success()
            step = if (info.state == FaceEnrollmentState.enrolled) EnrollStep.Success
            else EnrollStep.Failed(info.message ?: L(if (info.state == FaceEnrollmentState.underReview || info.state == FaceEnrollmentState.pending) "enroll.review.pending" else "enroll.failed.message"))
        } catch (e: APIError) {
            if (e.code == "enrollment_session_expired") { captures = emptyMap(); step = EnrollStep.Failed(e.userMessage) }
            else { sendError = e.userMessage; step = EnrollStep.Review }
        } catch (e: Exception) {
            sendError = e.userMessage; step = EnrollStep.Review
        } finally { busy = false }
    }

    @Composable
    fun LaterButton() {
        Text(
            L("enroll.later"), style = EKFont.subheadlineMedium, color = EKColor.textSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(EKRadius.sm)).clickable { onFinish(null) }
                .wrapContentHeight().testTag("enrollLater"),
        )
    }

    @Composable
    fun CloseOrLater() {
        if (mode == FaceFlowMode.setup) LaterButton() else SecondaryButton(L("common.close"), kind = SecondaryKind.outline) { onFinish(null) }
    }

    /** Ring segments for the idle hero: one arc per pose, green once that pose is taken, pulsing while it is still due. */
    val idleSegments = FaceScanRing.layout(poses).mapIndexed { i, arc ->
        val done = captures[poses[i]] != null
        FaceScanRing.Segment(arc.first, arc.second, if (done) 1f else 0f, !done)
    }

    Column(Modifier.fillMaxSize().background(EKColor.background).coverBarsPadding()) {
        // Top bar
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = EKSpacing.page), verticalAlignment = Alignment.CenterVertically) {
            if (mode == FaceFlowMode.setup) BrandLogo(height = 28.dp, showsWordmark = false)
            else if (step != EnrollStep.Uploading) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(EKColor.surfaceMuted).clickable { onFinish(null) }
                        .semantics { contentDescription = L("common.close") }.testTag("enrollClose"),
                    contentAlignment = Alignment.Center,
                ) { SFIcon("xmark", 16.dp, EKColor.textPrimary) }
            }
            Spacer(Modifier.weight(1f))
            if (AppConfig.shared.isDemo) DemoBadge()
        }

        // Content
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = EKSpacing.page).padding(top = EKSpacing.xs, bottom = EKSpacing.lg)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(EKSpacing.xl),
        ) {
            when (val st = step) {
                EnrollStep.Intro -> {
                    Hero(HeroTone.idle, "faceid", L("enroll.title"), L("enroll.subtitle"), idleSegments)
                    Section(L("enroll.section.steps")) { PoseTiles(poses, captures) }
                    Section(L("enroll.section.privacy")) { InfoList() }
                    if (AppConfig.shared.isDemo) DemoNotice(L("enroll.demo"))
                    ConsentCard()
                }
                EnrollStep.Capture -> {
                    Hero(HeroTone.idle, "faceid", L("enroll.capture.heading"), L("enroll.capture.tips"), idleSegments)
                    PoseTiles(poses, captures)
                    Notice("camera.viewfinder", L("enroll.capture.steps"))
                }
                EnrollStep.Review -> {
                    Column(Modifier.fillMaxWidth().padding(top = EKSpacing.xs), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(L("enroll.review.title"), style = EKFont.title, color = EKColor.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                        Text(L("enroll.review.subtitle"), style = EKFont.subheadline, color = EKColor.textSecondary, textAlign = TextAlign.Center)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(EKRadius.lg)).background(EKColor.surface)
                            .border(1.dp, EKColor.panelBorder, RoundedCornerShape(EKRadius.lg)).padding(EKSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
                    ) {
                        poses.forEach { pose ->
                            Thumbnail(pose, captures[pose], issues[pose], Modifier.weight(1f)) { Haptics.tap(); openCamera(listOf(pose)) }
                        }
                    }
                    if (issues.isNotEmpty()) Banner(L("enroll.review.fixIssues"), EKColor.warning)
                    sendError?.let { Banner(it, EKColor.error) }
                    Notice("lock.shield", L("face.capture.privacy"))
                }
                EnrollStep.Uploading -> Hero(HeroTone.waiting, null, L("enroll.uploading"), L("face.capture.privacy"))
                EnrollStep.Success -> Hero(HeroTone.done, "checkmark", L("enroll.success.title"), L("enroll.success.message"))
                is EnrollStep.Failed -> {
                    Hero(HeroTone.problem, "exclamationmark", L("enroll.failed.title"), st.message)
                    Notice("person.badge.clock", L("enroll.failed.support"))
                }
                is EnrollStep.CameraProblem -> {
                    Hero(HeroTone.problem, "video.slash", L("enroll.camera.title"), APIError(st.code).userMessage)
                    Notice("person.badge.clock", L("enroll.info.alternative.text"))
                }
            }
        }

        // Bottom bar, pinned
        if (step != EnrollStep.Uploading) {
            HorizontalDivider(thickness = 0.5.dp, color = EKColor.panelBorder)
            Column(
                Modifier.fillMaxWidth().background(EKColor.background).padding(horizontal = EKSpacing.page).padding(top = EKSpacing.sm, bottom = EKSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(EKSpacing.xs),
            ) {
                when (val st = step) {
                    EnrollStep.Intro -> {
                        Box(Modifier.testTag("enrollAgree")) { CheckboxRow(agreed, { agreed = it }, L("enroll.consent.agree")) }
                        PrimaryButton(L("enroll.consent.accept"), Modifier.testTag("enrollAccept"), icon = "faceid", isLoading = busy, isEnabled = agreed) { acceptConsent() }
                        if (mode == FaceFlowMode.setup) LaterButton()
                    }
                    EnrollStep.Capture -> {
                        PrimaryButton(L("enroll.capture.open"), Modifier.testTag("enrollOpenCamera"), icon = "camera") { openCamera(poses.filter { captures[it] == null }) }
                        if (mode == FaceFlowMode.setup) LaterButton()
                    }
                    EnrollStep.Review -> {
                        PrimaryButton(L("enroll.review.send"), Modifier.testTag("enrollSend"), icon = "arrow.up.circle", isLoading = busy, isEnabled = allCaptured && issues.isEmpty()) { submit() }
                        SecondaryButton(L("enroll.review.retakeAll"), icon = "arrow.counterclockwise", kind = SecondaryKind.outline) {
                            captures = emptyMap(); issues = emptyMap(); sendError = null; openCamera(poses)
                        }
                    }
                    EnrollStep.Success ->
                        PrimaryButton(L("common.done"), Modifier.testTag("enrollDone"), icon = "checkmark") { onFinish(session.context?.faceEnrollment) }
                    is EnrollStep.Failed -> {
                        PrimaryButton(L("common.retry"), icon = "arrow.counterclockwise") { step = EnrollStep.Intro }
                        CloseOrLater()
                    }
                    is EnrollStep.CameraProblem -> {
                        val denied = st.code == "camera_denied"
                        if (denied) PrimaryButton(L("common.openSettings"), icon = "gear") { PermissionBridge.openAppSettings(context) }
                        SecondaryButton(L("common.retry"), icon = "arrow.counterclockwise", kind = if (denied) SecondaryKind.outline else SecondaryKind.tonal) {
                            if (faceSession != null) { step = EnrollStep.Capture; openCamera(poses.filter { captures[it] == null }) } else step = EnrollStep.Intro
                        }
                        CloseOrLater()
                    }
                    EnrollStep.Uploading -> Unit
                }
            }
        }
    }

    if (showCamera) {
        val shots = cameraPoses
        FullScreenCover({ showCamera = false }) {
            FaceCaptureView(
                poses = shots,
                title = { i ->
                    val n = poses.indexOf(shots[i]).let { if (it < 0) i else it } + 1
                    L("enroll.capture.title", n, poses.size, L("enroll.pose.${shots[i].name}"))
                },
                onComplete = { taken ->
                    captures = captures + taken
                    issues = issues - taken.keys
                    sendError = null
                    showCamera = false
                    step = if (poses.all { captures[it] != null }) EnrollStep.Review else EnrollStep.Capture
                },
                onUnavailable = { code -> showCamera = false; step = EnrollStep.CameraProblem(code) },
                onCancel = { showCamera = false; step = if (poses.all { captures[it] != null }) EnrollStep.Review else EnrollStep.Capture },
            )
        }
    }
}

// region Hero

private val heroRed = Color(0xFFFF453A)

/** Dark panel with the tick ring and a glyph in the middle, then the centred title and explanation. */
@Composable
private fun Hero(tone: HeroTone, icon: String?, title: String, subtitle: String, idleSegments: List<FaceScanRing.Segment> = emptyList()) {
    val ringColor = if (tone == HeroTone.problem) heroRed else FaceScanRing.green
    val segments = when (tone) {
        HeroTone.idle -> idleSegments
        HeroTone.waiting -> listOf(FaceScanRing.Segment(0f, 360f, 0f, true))
        HeroTone.done, HeroTone.problem -> listOf(FaceScanRing.Segment(0f, 360f, 1f, false))
    }
    val shape = RoundedCornerShape(EKRadius.xl)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
        Box(
            Modifier.fillMaxWidth().height(210.dp).clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xFF071521), Color(0xFF0B2033), Color(0xFF1E2296).copy(alpha = 0.85f))))
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            if (tone == HeroTone.done || tone == HeroTone.problem) {
                Box(Modifier.size(280.dp).background(Brush.radialGradient(listOf(ringColor.copy(alpha = 0.22f), Color.Transparent))))
            }
            FaceScanRing(diameter = 118.dp, segments = segments, tickCount = 72, tickWidth = 2.5.dp, litColor = ringColor)
            Box(Modifier.size(118.dp).background(Color.White.copy(alpha = 0.06f), CircleShape), contentAlignment = Alignment.Center) {
                when {
                    tone == HeroTone.waiting -> CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                    icon != null -> {
                        val scale = remember(tone) { Animatable(if (tone == HeroTone.done) 0.6f else 1f) }
                        LaunchedEffect(tone) { if (tone == HeroTone.done) scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
                        SFIcon(
                            icon, if (tone == HeroTone.idle) 58.dp else 48.dp,
                            when (tone) { HeroTone.done -> FaceScanRing.green; HeroTone.problem -> ringColor; else -> Color.White.copy(alpha = 0.92f) },
                            Modifier.scale(scale.value),
                        )
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = EKSpacing.xs), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = EKFont.title, color = EKColor.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
            Text(subtitle, style = EKFont.subheadline, color = EKColor.textSecondary, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Face ID–style ring of radial ticks around a circle. Each segment covers an arc (degrees clockwise from the top);
 * its filled part is drawn long and in [litColor], and an `active` segment's remaining ticks pulse softly.
 */
object FaceScanRing {
    data class Segment(val center: Float, val span: Float, val fill: Float, val active: Boolean)

    val green = Color(0xFF33D666)

    /** Where each pose sits on the ring: front on top, then right and left (as seen in the mirrored preview). */
    fun layout(poses: List<FacePose>): List<Pair<Float, Float>> {
        if (poses.size <= 1) return poses.map { 0f to 360f }
        val span = 360f / poses.size
        if (poses.toSet() == FacePose.entries.toSet() && poses.size == FacePose.entries.size) {
            return poses.map { p -> when (p) { FacePose.front -> 0f to span; FacePose.right -> 120f to span; FacePose.left -> 240f to span } }
        }
        return poses.indices.map { it * span to span }
    }
}

@Composable
fun FaceScanRing(diameter: Dp, segments: List<FaceScanRing.Segment>, tickCount: Int = 96, tickWidth: Dp = 3.dp, litColor: Color = FaceScanRing.green) {
    val pulse by rememberInfiniteTransition(label = "ring").animateFloat(
        0.25f, 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    val gap = maxOf(6.dp, diameter * 0.035f)
    val short = maxOf(6.dp, diameter * 0.035f)
    val long = maxOf(10.dp, diameter * 0.065f)
    val total = diameter + (gap + long) * 2 + 4.dp
    Canvas(Modifier.size(total)) {
        val cx = size.width / 2; val cy = size.height / 2
        val r0 = diameter.toPx() / 2 + gap.toPx()
        val w = tickWidth.toPx()
        for (i in 0 until tickCount) {
            val a = i.toFloat() / tickCount * 360f
            var lit = false; var hint = false
            for (s in segments) {
                var d = (a - s.center) % 360f
                if (d > 180f) d -= 360f
                if (d < -180f) d += 360f
                if (abs(d) > s.span / 2 + 0.001f) continue
                lit = s.fill > 0f && abs(d) <= maxOf(s.fill * s.span / 2, 360f / tickCount / 2)
                hint = s.active && !lit
                break
            }
            val len = (if (lit) long else short).toPx()
            val rad = Math.toRadians(a.toDouble() - 90.0)
            val dx = cos(rad).toFloat(); val dy = sin(rad).toFloat()
            val start = Offset(cx + dx * (r0 + w / 2), cy + dy * (r0 + w / 2))
            val end = Offset(cx + dx * (r0 + len - w / 2), cy + dy * (r0 + len - w / 2))
            drawLine(if (lit) litColor else Color.White.copy(alpha = 0.18f), start, end, w, StrokeCap.Round)
            if (hint) drawLine(Color.White.copy(alpha = 0.75f * pulse), start, end, w, StrokeCap.Round)
        }
    }
}

// endregion

// region Intro pieces

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        Text(title.uppercase(), style = EKFont.captionMedium, letterSpacing = 0.6.sp, color = EKColor.textSecondary, modifier = Modifier.padding(start = 4.dp))
        content()
    }
}

/** Front · left · right as three tiles; a taken pose turns green. */
@Composable
private fun PoseTiles(poses: List<FacePose>, captures: Map<FacePose, ByteArray>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        poses.forEachIndexed { i, pose ->
            val done = captures[pose] != null
            val shape = RoundedCornerShape(EKRadius.md)
            Column(
                Modifier.weight(1f).clip(shape).background(EKColor.surface)
                    .border(1.dp, if (done) EKColor.success.copy(alpha = 0.5f) else EKColor.panelBorder, shape)
                    .padding(vertical = EKSpacing.sm).semantics(mergeDescendants = true) { },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.xs),
            ) {
                Box {
                    Box(Modifier.size(46.dp).background(if (done) EKColor.successSoft else EKColor.blueSoft, CircleShape), contentAlignment = Alignment.Center) {
                        SFIcon(poseIcons[pose] ?: "face.smiling", 22.dp, if (done) EKColor.success else EKColor.logoBlue)
                    }
                    if (done) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(18.dp).background(EKColor.surface, CircleShape), contentAlignment = Alignment.Center) {
                            SFIcon("checkmark.circle.fill", 16.dp, EKColor.success)
                        }
                    }
                }
                Text("${i + 1}. " + L("enroll.poseShort.${pose.name}"), style = EKFont.captionMedium, color = EKColor.textPrimary, maxLines = 1)
            }
        }
    }
}

/** One grouped list instead of six cards: tinted round icon, title, short text. */
@Composable
private fun InfoList() {
    val shape = RoundedCornerShape(EKRadius.lg)
    Column(Modifier.fillMaxWidth().clip(shape).background(EKColor.surface).border(1.dp, EKColor.panelBorder, shape).padding(horizontal = EKSpacing.md, vertical = EKSpacing.xxs)) {
        infoKeys.forEachIndexed { i, key ->
            Row(Modifier.fillMaxWidth().padding(vertical = EKSpacing.sm).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                Box(Modifier.size(34.dp).background(EKColor.blueSoft, CircleShape), contentAlignment = Alignment.Center) {
                    SFIcon(infoIcons[key] ?: "info.circle", 17.dp, EKColor.logoBlue)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(L("enroll.info.$key.title"), style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
                    Text(L("enroll.info.$key.text"), style = EKFont.footnote, color = EKColor.textSecondary)
                }
            }
            if (i < infoKeys.size - 1) HorizontalDivider(Modifier.padding(start = 46.dp), thickness = 0.5.dp, color = EKColor.panelBorder)
        }
    }
}

/** The consent text itself, with the full privacy policy one tap away (opens in the browser). */
@Composable
private fun ConsentCard() {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(EKRadius.lg)).background(EKColor.blueSoft).padding(EKSpacing.md),
        verticalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
            Box(Modifier.size(28.dp).background(EKColor.brandBlue, CircleShape), contentAlignment = Alignment.Center) {
                SFIcon("hand.raised.fill", 15.dp, Color.White)
            }
            Text(L("enroll.consent.title"), style = EKFont.headline, color = EKColor.textPrimary)
        }
        Text(L("enroll.consent.text"), style = EKFont.footnote, color = EKColor.textSecondary)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(EKRadius.sm)).background(EKColor.surface)
                .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(L("enroll.consent.privacyUrl")))) } }
                .padding(horizontal = EKSpacing.sm).testTag("enrollPrivacyLink"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SFIcon("lock.shield", 16.dp, EKColor.brandBlue)
            Text(L("enroll.consent.privacyLink"), style = EKFont.subheadlineMedium, color = EKColor.brandBlue, modifier = Modifier.weight(1f))
            SFIcon("arrow.up.right", 14.dp, EKColor.brandBlue)
        }
    }
}

// endregion

// region Review & small pieces

/** One capture in a circle with a status ring; a server rejection is shown in red under it. */
@Composable
private fun Thumbnail(pose: FacePose, data: ByteArray?, issue: String?, modifier: Modifier, onRetake: () -> Unit) {
    val bmp = remember(data) { data?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
    val taken = bmp != null
    val ring = if (issue != null) EKColor.error else if (taken) EKColor.success else EKColor.panelBorder
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = L("enroll.review.a11y") + ", " + L("enroll.poseShort.${pose.name}") }) {
            Box(
                Modifier.fillMaxSize().border(if (taken || issue != null) 3.dp else 1.dp, ring, CircleShape).padding(6.dp).clip(CircleShape).background(EKColor.surfaceMuted),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) Image(bmp, null, Modifier.fillMaxSize().scale(scaleX = -1f, scaleY = 1f), contentScale = ContentScale.Crop)
                else SFIcon("faceid", 30.dp, EKColor.textTertiary)
            }
            if (issue != null || taken) {
                Box(Modifier.align(Alignment.BottomEnd).size(24.dp).background(EKColor.surface, CircleShape), contentAlignment = Alignment.Center) {
                    SFIcon(if (issue != null) "exclamationmark.circle.fill" else "checkmark.circle.fill", 22.dp, ring)
                }
            }
        }
        Text(L("enroll.poseShort.${pose.name}"), style = EKFont.captionMedium, color = EKColor.textPrimary)
        issue?.let { Text(APIError(it).userMessage, style = EKFont.caption, color = EKColor.error, textAlign = TextAlign.Center) }
        Row(
            Modifier.heightIn(min = 30.dp).clip(CircleShape).background(EKColor.blueSoft).clickable(onClick = onRetake)
                .padding(horizontal = 10.dp).testTag("enrollRetake.${pose.name}"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SFIcon("arrow.counterclockwise", 13.dp, EKColor.brandBlue)
            Text(L("enroll.review.retake"), style = EKFont.captionMedium, color = EKColor.brandBlue)
        }
    }
}

@Composable
private fun Notice(icon: String, text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(EKRadius.md)).background(EKColor.surfaceMuted).padding(EKSpacing.sm)
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.sm),
    ) {
        Box(Modifier.width(22.dp)) { SFIcon(icon, 18.dp, EKColor.logoBlue) }
        Text(text, style = EKFont.footnote, color = EKColor.textSecondary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Banner(text: String, color: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(EKRadius.md)).background(color.copy(alpha = 0.1f)).padding(EKSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs),
    ) {
        SFIcon("exclamationmark.triangle.fill", 17.dp, color)
        Text(text, style = EKFont.subheadline, color = color, modifier = Modifier.weight(1f))
    }
}

// endregion

/** Mandatory setup step after sign-in when the attendance policy requires face verification. */
@Composable
fun FaceSetupView() {
    val session = LocalContainer.current.session
    FaceEnrollmentFlowView(FaceFlowMode.setup) { info -> session.finishFaceSetup(deferred = info?.state != FaceEnrollmentState.enrolled, enrollment = info) }
}

/** Profile → face verification: status, re-enrollment, consent withdrawal. */
@Composable
fun FaceVerificationSettingsView(onBack: () -> Unit) {
    val c = LocalContainer.current
    val session = c.session
    val scope = rememberCoroutineScope()
    var showEnrollment by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<ConfirmationConfig?>(null) }
    val info = session.context?.faceEnrollment
    LaunchedEffect(Unit) { runCatching { c.faces.fetchEnrollment() }.getOrNull()?.let { session.updateFaceEnrollment(it) } }
    val tone = when (info?.state) {
        FaceEnrollmentState.enrolled -> BadgeTone.success
        FaceEnrollmentState.pending, FaceEnrollmentState.underReview -> BadgeTone.info
        FaceEnrollmentState.failed, FaceEnrollmentState.reenrollRequired -> BadgeTone.warning
        else -> BadgeTone.neutral
    }
    EKScreen(L("faceSettings.title"), onBack) {
        if (AppConfig.shared.isDemo) Row { Spacer(Modifier.weight(1f)); DemoBadge() }
        Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L("faceSettings.status"), style = EKFont.subheadlineMedium, color = EKColor.textSecondary, modifier = Modifier.weight(1f))
                StatusBadge(L("face.state.${info?.state?.rawValue ?: "not_enrolled"}"), Modifier.testTag("faceState"), tone = tone)
            }
            info?.updatedAt?.let { Text(L("faceSettings.updated", EKFormat.longDate(it)), style = EKFont.footnote, color = EKColor.textSecondary) }
            info?.message?.let { Text(it, style = EKFont.footnote, color = EKColor.textSecondary) }
            Text(
                if (session.context?.attendancePolicy?.requireFace == true) L("faceSettings.required") else L("faceSettings.optional"),
                style = EKFont.footnote, color = EKColor.textSecondary,
            )
        }
        PrimaryButton(if (info?.state == FaceEnrollmentState.enrolled) L("faceSettings.reenroll") else L("faceSettings.enroll"), icon = "faceid") { showEnrollment = true }
        if (info?.consentVersion != null) {
            SecondaryButton(L("faceSettings.revoke"), icon = "hand.raised.slash", kind = SecondaryKind.outline) {
                confirmation = ConfirmationConfig(L("faceSettings.revoke"), L("faceSettings.revokeConfirm"), L("faceSettings.revokeAction"), true) {
                    scope.launch {
                        try { session.updateFaceEnrollment(c.faces.revokeConsent()); c.toasts.success(L("faceSettings.revoked")) }
                        catch (e: Exception) { c.toasts.error(e) }
                    }
                }
            }
        }
        DemoNotice(L("faceSettings.privacy"), icon = "lock.shield", demoOnly = false)
    }
    EKConfirmation(confirmation) { confirmation = null }
    if (showEnrollment) FullScreenCover({ showEnrollment = false }) { FaceEnrollmentFlowView(FaceFlowMode.settings) { showEnrollment = false } }
}
