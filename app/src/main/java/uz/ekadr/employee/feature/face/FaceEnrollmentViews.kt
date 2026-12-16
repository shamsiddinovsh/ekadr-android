package uz.ekadr.employee.feature.face

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.ui.window.Dialog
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

/** Full-screen modal (iOS `fullScreenCover`). */
@Composable
fun FullScreenCover(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize()) { content() }
    }
}

enum class FaceFlowMode { setup, settings }

private sealed class EnrollStep {
    data object Intro : EnrollStep()
    data object Consent : EnrollStep()
    data object Capture : EnrollStep()
    data object Review : EnrollStep()
    data object Uploading : EnrollStep()
    data object Success : EnrollStep()
    data class Failed(val message: String) : EnrollStep()
    data class CameraProblem(val code: String) : EnrollStep()
}

/**
 * Guided face enrollment: what / why / how protected → explicit consent → front, left and right captured in ONE
 * camera session → review of all three → a single upload → result. Raw captures live only in memory until uploaded.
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
                captures = captures - rejected.map { it.pose }.toSet()
                if (issues.isEmpty()) sendError = L("enroll.failed.message")
                step = EnrollStep.Review
                return@launch
            }
            captures = emptyMap(); issues = emptyMap()
            session.updateFaceEnrollment(info)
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onFinish(null) }.wrapContentHeight().testTag("enrollLater"),
        )
    }

    Column(
        Modifier.fillMaxSize().background(EKColor.background).systemBarsPadding().verticalScroll(rememberScrollState()).padding(EKSpacing.page),
        verticalArrangement = Arrangement.spacedBy(EKSpacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mode == FaceFlowMode.setup) BrandLogo(height = 30.dp, showsWordmark = false)
            Spacer(Modifier.weight(1f))
            if (AppConfig.shared.isDemo) DemoBadge()
        }
        when (val st = step) {
            EnrollStep.Intro -> Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                FlowHeader("faceid", L("enroll.title"), L("enroll.subtitle"))
                val icons = mapOf("why" to "checkmark.shield", "what" to "camera", "use" to "clock.badge.checkmark",
                    "protect" to "lock.shield", "delete" to "trash", "alternative" to "person.badge.clock")
                listOf("why", "what", "use", "protect", "delete", "alternative").forEach { key ->
                    InfoBlock(icons[key] ?: "info.circle", L("enroll.info.$key.title"), L("enroll.info.$key.text"))
                }
                if (AppConfig.shared.isDemo) DemoNotice(L("enroll.demo"))
                PrimaryButton(L("common.continue"), Modifier.testTag("enrollContinue"), icon = "arrow.right") { step = EnrollStep.Consent }
                if (mode == FaceFlowMode.setup) LaterButton()
            }
            EnrollStep.Consent -> Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                FlowHeader("hand.raised", L("enroll.consent.title"), L("enroll.consent.subtitle"))
                Text(L("enroll.consent.text"), style = EKFont.body, color = EKColor.textPrimary, modifier = Modifier.fillMaxWidth().ekCard())
                Box(Modifier.testTag("enrollAgree")) { CheckboxRow(agreed, { agreed = it }, L("enroll.consent.agree")) }
                PrimaryButton(L("enroll.consent.accept"), Modifier.testTag("enrollAccept"), icon = "checkmark", isLoading = busy, isEnabled = agreed) { acceptConsent() }
                SecondaryButton(L("common.back"), kind = SecondaryKind.outline) { step = EnrollStep.Intro }
                if (mode == FaceFlowMode.setup) LaterButton()
            }
            EnrollStep.Capture -> Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                FlowHeader("person.crop.square", L("enroll.capture.heading"), L("enroll.capture.tips"))
                Column(Modifier.fillMaxWidth().ekCard(), verticalArrangement = Arrangement.spacedBy(EKSpacing.sm)) {
                    poses.forEachIndexed { i, pose ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(30.dp).background(EKColor.blueSoft, CircleShape), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EKColor.logoBlue)
                            }
                            Text(L("enroll.poseShort.${pose.name}"), style = EKFont.subheadlineMedium, color = EKColor.textPrimary, modifier = Modifier.weight(1f))
                            if (captures[pose] != null) SFIcon("checkmark.circle.fill", 20.dp, EKColor.success)
                        }
                    }
                    Text(L("enroll.capture.steps"), style = EKFont.footnote, color = EKColor.textSecondary)
                }
                PrimaryButton(L("enroll.capture.open"), Modifier.testTag("enrollOpenCamera"), icon = "camera") { openCamera(poses.filter { captures[it] == null }) }
            }
            EnrollStep.Review -> Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                FlowHeader("eye", L("enroll.review.title"), L("enroll.review.subtitle"))
                Row(horizontalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
                    poses.forEach { pose ->
                        Thumbnail(pose, captures[pose], issues[pose], Modifier.weight(1f)) { Haptics.tap(); openCamera(listOf(pose)) }
                    }
                }
                if (issues.isNotEmpty()) IconLine("exclamationmark.triangle.fill", L("enroll.review.fixIssues"), EKColor.warning)
                sendError?.let { IconLine("exclamationmark.triangle.fill", it, EKColor.error) }
                PrimaryButton(L("enroll.review.send"), Modifier.testTag("enrollSend"), icon = "arrow.up.circle", isLoading = busy, isEnabled = allCaptured && issues.isEmpty()) { submit() }
                SecondaryButton(L("enroll.review.retakeAll"), icon = "arrow.counterclockwise", kind = SecondaryKind.outline) {
                    captures = emptyMap(); issues = emptyMap(); sendError = null; openCamera(poses)
                }
            }
            EnrollStep.Uploading -> Column(Modifier.fillMaxWidth().padding(top = EKSpacing.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                CircularProgressIndicator(color = EKColor.brandBlue)
                Text(L("enroll.uploading"), style = EKFont.body, color = EKColor.textSecondary)
            }
            EnrollStep.Success, is EnrollStep.Failed -> {
                val ok = st == EnrollStep.Success
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                    SFIcon(if (ok) "checkmark.seal.fill" else "exclamationmark.triangle.fill", 64.dp, if (ok) EKColor.success else EKColor.warning, Modifier.padding(top = EKSpacing.xl))
                    Text(if (ok) L("enroll.success.title") else L("enroll.failed.title"), style = EKFont.title, color = EKColor.textPrimary)
                    Text(if (ok) L("enroll.success.message") else (st as EnrollStep.Failed).message, style = EKFont.body, color = EKColor.textSecondary, textAlign = TextAlign.Center)
                    if (ok) {
                        PrimaryButton(L("common.done"), Modifier.testTag("enrollDone"), icon = "checkmark") { onFinish(session.context?.faceEnrollment) }
                    } else {
                        PrimaryButton(L("common.retry"), icon = "arrow.counterclockwise") { step = EnrollStep.Consent }
                        Text(L("enroll.failed.support"), style = EKFont.footnote, color = EKColor.textSecondary, textAlign = TextAlign.Center)
                        if (mode == FaceFlowMode.setup) LaterButton() else SecondaryButton(L("common.close"), kind = SecondaryKind.outline) { onFinish(null) }
                    }
                }
            }
            is EnrollStep.CameraProblem -> Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.md)) {
                FlowHeader("camera.badge.ellipsis", L("enroll.camera.title"), APIError(st.code).userMessage)
                InfoBlock("person.badge.clock", L("enroll.info.alternative.title"), L("enroll.info.alternative.text"))
                if (st.code == "camera_denied") PrimaryButton(L("common.openSettings"), icon = "gear") { PermissionBridge.openAppSettings(context) }
                SecondaryButton(L("common.retry"), icon = "arrow.counterclockwise", kind = SecondaryKind.outline) {
                    if (faceSession != null) { step = EnrollStep.Capture; openCamera(poses.filter { captures[it] == null }) } else step = EnrollStep.Consent
                }
                if (mode == FaceFlowMode.setup) LaterButton() else SecondaryButton(L("common.close"), kind = SecondaryKind.outline) { onFinish(null) }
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
                onCancel = { showCamera = false },
            )
        }
    }
}

@Composable
private fun IconLine(icon: String, text: String, color: androidx.compose.ui.graphics.Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SFIcon(icon, 17.dp, color); Text(text, style = EKFont.subheadline, color = color) }
}

@Composable
private fun Thumbnail(pose: FacePose, data: ByteArray?, issue: String?, modifier: Modifier, onRetake: () -> Unit) {
    val bmp = remember(data) { data?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
    val shape = RoundedCornerShape(EKRadius.md)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(shape).background(EKColor.surfaceMuted)
                .border(if (issue == null) 1.dp else 2.dp, if (issue == null) EKColor.panelBorder else EKColor.error, shape)
                .semantics { contentDescription = L("enroll.review.a11y") + ", " + L("enroll.poseShort.${pose.name}") },
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else SFIcon("person.crop.square", 30.dp, EKColor.textTertiary)
        }
        Text(L("enroll.poseShort.${pose.name}"), style = EKFont.captionMedium, color = EKColor.textPrimary)
        issue?.let { Text(APIError(it).userMessage, style = EKFont.caption, color = EKColor.error, textAlign = TextAlign.Center) }
        Row(
            Modifier.heightIn(min = 32.dp).clickable(onClick = onRetake).testTag("enrollRetake.${pose.name}"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SFIcon("arrow.counterclockwise", 13.dp, EKColor.brandBlue)
            Text(L("enroll.review.retake"), style = EKFont.captionMedium, color = EKColor.brandBlue)
        }
    }
}

@Composable
fun FlowHeader(icon: String, title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(EKSpacing.xs)) {
        Box(Modifier.size(58.dp).background(EKColor.blueSoft, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            SFIcon(icon, 32.dp, EKColor.brandBlue)
        }
        Text(title, style = EKFont.title, color = EKColor.textPrimary)
        Text(subtitle, style = EKFont.body, color = EKColor.textSecondary)
    }
}

@Composable
fun InfoBlock(icon: String, title: String, text: String) {
    Row(Modifier.fillMaxWidth().ekCard(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(26.dp)) { SFIcon(icon, 20.dp, EKColor.brandBlue) }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = EKFont.subheadlineMedium, color = EKColor.textPrimary)
            Text(text, style = EKFont.footnote, color = EKColor.textSecondary)
        }
    }
}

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
