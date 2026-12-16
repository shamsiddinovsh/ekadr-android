package uz.ekadr.employee.feature.face

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import uz.ekadr.employee.core.components.*
import uz.ekadr.employee.core.config.AppConfig
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.Haptics
import uz.ekadr.employee.core.util.PermissionBridge
import uz.ekadr.employee.data.repo.FacePose
import uz.ekadr.employee.feature.auth.DemoBadge
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Front-camera capture with ON-DEVICE QUALITY GUIDANCE ONLY (ML Kit: one face, size, centring, light, head pose,
 * steadiness). It does not identify anyone and does not decide liveness: identity matching and liveness are done
 * by the biometric service on the server.
 *
 * Privacy: frames stay in memory; the single accepted frame is encoded to JPEG in memory and handed to the
 * caller for upload. Nothing is written to disk, the gallery or logs.
 */
class FaceCamera {
    enum class Status { idle, starting, running, unavailable, denied }

    enum class Guidance {
        noFace, multipleFaces, moveCloser, moveBack, center, tooDark, tooBright, holdStill, turnLeft, turnRight, lookStraight, ready;
        val text: String get() = L("face.guide.$name")
    }

    data class FrameResult(
        val faceCount: Int = 0,
        val faceWidth: Double = 0.0,
        val centerX: Double = 0.0,
        val centerY: Double = 0.0,
        /** Radians, like Vision's yaw. */
        val yaw: Double = 0.0,
        val quality: Double = 0.0,
        val brightness: Double = 0.5,
    )

    var status by mutableStateOf(Status.idle); private set
    var guidance by mutableStateOf(Guidance.noFace); private set
    /** 0…1 — how long the frame has stayed "ready" (auto-capture at 1). */
    var steadiness by mutableDoubleStateOf(0.0); private set
    var targetPose = FacePose.front
    var onCapture: ((ByteArray) -> Unit)? = null

    val previewView: (Context) -> PreviewView = { ctx -> PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }.also { view = it } }
    private var view: PreviewView? = null
    private var provider: ProcessCameraProvider? = null
    private val executor = Executors.newSingleThreadExecutor()
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.15f)
            .build()
    )
    @Volatile private var armed = true
    @Volatile private var captureNext = false
    @Volatile private var busy = false
    private var lastRun = 0L
    private var lastCenter: Pair<Double, Double>? = null
    private var readyFrames = 0
    private var captured = false
    private val main = ContextCompat.getMainExecutor(uz.ekadr.employee.EKadrApplication.instance)

    suspend fun start(context: Context, owner: LifecycleOwner) {
        if (status != Status.idle && status != Status.unavailable) return
        status = Status.starting
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            val granted = PermissionBridge.request(arrayOf(Manifest.permission.CAMERA))[Manifest.permission.CAMERA] == true
            if (!granted) { status = Status.denied; return }
        }
        val p = runCatching {
            suspendCancellableCoroutine<ProcessCameraProvider> { cont ->
                val f = ProcessCameraProvider.getInstance(context)
                f.addListener({ cont.resume(f.get()) }, ContextCompat.getMainExecutor(context))
            }
        }.getOrNull()
        if (p == null || !p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) { status = Status.unavailable; return }
        provider = p
        val preview = Preview.Builder().build()
        // Wait for the preview view to be created by the composition.
        repeat(20) { if (view == null) delay(50) }
        view?.let { preview.surfaceProvider = it.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()
        analysis.setAnalyzer(executor) { analyze(it) }
        status = runCatching {
            p.unbindAll()
            p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            Status.running
        }.getOrDefault(Status.unavailable)
    }

    fun stop() {
        armed = false
        runCatching { provider?.unbindAll() }
    }

    /** Start a new capture (retake / next pose). */
    fun rearm(pose: FacePose) {
        targetPose = pose
        captured = false
        readyFrames = 0
        steadiness = 0.0
        lastCenter = null
        armed = true
    }

    /** Manual shutter — allowed only when the frame passes the checks. */
    fun captureNow() {
        if (guidance == Guidance.ready) captureNext = true
    }

    private fun analyze(image: ImageProxy) {
        if (!armed || busy) { image.close(); return }
        if (captureNext) {
            captureNext = false
            armed = false
            val jpeg = runCatching { jpeg(image) }.getOrNull()
            image.close()
            main.execute { if (jpeg != null) handleCapture(jpeg) else { armed = true } }
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastRun < 160) { image.close(); return }
        lastRun = now
        val media = image.image ?: run { image.close(); return }
        val rotation = image.imageInfo.rotationDegrees
        val upW = if (rotation % 180 == 0) image.width else image.height
        val upH = if (rotation % 180 == 0) image.height else image.width
        val brightness = brightness(image)
        busy = true
        detector.process(InputImage.fromMediaImage(media, rotation))
            .addOnSuccessListener { faces ->
                var r = FrameResult(faceCount = faces.size, brightness = brightness)
                faces.firstOrNull()?.let { f ->
                    val b = f.boundingBox
                    val cx = b.exactCenterX() / upW - 0.5
                    val cy = b.exactCenterY() / upH - 0.5
                    // Steadiness stands in for Vision's capture quality: small movement between frames = sharp frame.
                    val move = lastCenter?.let { (lx, ly) -> abs(cx - lx) + abs(cy - ly) } ?: 1.0
                    lastCenter = cx to cy
                    r = r.copy(
                        faceWidth = b.width().toDouble() / upW, centerX = cx, centerY = cy,
                        yaw = Math.toRadians(f.headEulerAngleY.toDouble()),
                        quality = (1.0 - move * 12).coerceIn(0.0, 1.0),
                    )
                }
                main.execute { handle(r) }
            }
            .addOnCompleteListener { busy = false; image.close() }
    }

    private fun handle(r: FrameResult) {
        if (captured) return
        guidance = guidance(r, targetPose)
        if (guidance == Guidance.ready) readyFrames++ else readyFrames = 0
        steadiness = minOf(1.0, readyFrames.toDouble() / FRAMES_FOR_CAPTURE)
        if (readyFrames >= FRAMES_FOR_CAPTURE) captureNext = true
    }

    private fun handleCapture(jpeg: ByteArray) {
        if (captured) return
        captured = true
        onCapture?.invoke(jpeg)
    }

    /** Mean luma of a sparse grid of the Y plane (0…1). */
    private fun brightness(image: ImageProxy): Double {
        val plane = image.planes.firstOrNull() ?: return 0.5
        val buf = plane.buffer
        val w = image.width; val h = image.height; val row = plane.rowStride; val px = plane.pixelStride
        var sum = 0.0; var n = 0
        var y = h / 4
        while (y < h * 3 / 4) {
            var x = w / 4
            while (x < w * 3 / 4) {
                val i = y * row + x * px
                if (i < buf.limit()) { sum += (buf.get(i).toInt() and 0xFF); n++ }
                x += maxOf(1, w / 24)
            }
            y += maxOf(1, h / 24)
        }
        return if (n > 0) sum / n / 255 else 0.5
    }

    private fun jpeg(image: ImageProxy): ByteArray {
        var bmp: Bitmap = image.toBitmap()
        val rotation = image.imageInfo.rotationDegrees
        if (rotation != 0) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        return ByteArrayOutputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it); it.toByteArray() }
    }

    companion object {
        private const val FRAMES_FOR_CAPTURE = 8

        fun guidance(r: FrameResult, pose: FacePose): Guidance {
            if (r.faceCount <= 0) return Guidance.noFace
            if (r.faceCount != 1) return Guidance.multipleFaces
            if (r.brightness < 0.22) return Guidance.tooDark
            if (r.brightness > 0.92) return Guidance.tooBright
            if (r.faceWidth < 0.30) return Guidance.moveCloser
            if (r.faceWidth > 0.72) return Guidance.moveBack
            if (abs(r.centerX) > 0.16 || abs(r.centerY) > 0.18) return Guidance.center
            // ML Kit: positive Y euler angle = the person turns to their left (front camera). Verify on a device.
            when (pose) {
                FacePose.front -> if (abs(r.yaw) > 0.20) return Guidance.lookStraight
                FacePose.left -> if (r.yaw < 0.35) return Guidance.turnLeft
                FacePose.right -> if (r.yaw > -0.35) return Guidance.turnRight
            }
            if (r.quality < 0.35) return Guidance.holdStill
            return Guidance.ready
        }
    }
}

/**
 * Camera screen with the oval guide, live instructions and the shutter. Walks through `poses` in ONE camera
 * session: after each accepted frame it confirms briefly, then asks for the next pose (front → left → right).
 */
@Composable
fun FaceCaptureView(
    poses: List<FacePose>,
    title: (Int) -> String,
    onComplete: (Map<FacePose, ByteArray>) -> Unit,
    onUnavailable: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val camera = remember { FaceCamera() }
    var index by remember { mutableIntStateOf(0) }
    var captures by remember { mutableStateOf(mapOf<FacePose, ByteArray>()) }
    var confirming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        camera.onCapture = { jpeg ->
            captures = captures + (poses[index] to jpeg)
            if (index + 1 >= poses.size) {
                camera.stop()
                onComplete(captures)
            } else {
                Haptics.success()
                confirming = true
                scope.launch {
                    delay(700)
                    index += 1
                    confirming = false
                    camera.rearm(poses[index])
                }
            }
        }
        camera.rearm(poses[0])
        camera.start(context, owner)
        if (camera.status == FaceCamera.Status.unavailable) onUnavailable("camera_unavailable")
        if (camera.status == FaceCamera.Status.denied) onUnavailable("camera_denied")
    }
    DisposableEffect(Unit) { onDispose { camera.stop() } }

    val statusText = when {
        confirming -> L("face.capture.saved")
        camera.status == FaceCamera.Status.running -> camera.guidance.text
        camera.status == FaceCamera.Status.unavailable -> L("apierr.camera_unavailable")
        camera.status == FaceCamera.Status.denied -> L("apierr.camera_denied")
        else -> L("common.loading")
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (camera.status == FaceCamera.Status.running || camera.status == FaceCamera.Status.starting) {
            AndroidView(factory = camera.previewView, modifier = Modifier.fillMaxSize())
        }
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).background(Color.Black.copy(alpha = 0.35f), CircleShape)
                        .clickable { camera.stop(); onCancel() }.semantics { contentDescription = L("common.cancel") },
                    contentAlignment = Alignment.Center,
                ) { SFIcon("xmark", 20.dp, Color.White) }
                Spacer(Modifier.weight(1f))
                if (AppConfig.shared.isDemo) DemoBadge()
            }
            if (poses.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    poses.forEachIndexed { i, pose ->
                        val done = captures[pose] != null
                        val fg = if (done) EKColor.success else if (i == index) Color.White else Color.White.copy(alpha = 0.55f)
                        Row(
                            Modifier.background(Color.Black.copy(alpha = if (i == index) 0.55f else 0.3f), CircleShape).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            SFIcon(if (done) "checkmark.circle.fill" else "circle", 14.dp, fg)
                            Text(L("enroll.poseShort.${pose.name}"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = fg)
                        }
                    }
                }
            }
            Text(
                title(minOf(index, poses.size - 1)), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White,
                textAlign = TextAlign.Center, modifier = Modifier.testTag("faceCaptureTitle"),
            )
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(250.dp, 330.dp), contentAlignment = Alignment.Center) {
                val ready = confirming || camera.guidance == FaceCamera.Guidance.ready
                val progress = if (confirming) 1f else camera.steadiness.toFloat()
                Canvas(Modifier.fillMaxSize()) {
                    val inset = 2.5.dp.toPx()
                    drawOval(Color.White.copy(alpha = 0.35f), Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(3.dp.toPx()))
                    if (progress > 0f) {
                        drawArc(
                            if (ready) EKColor.success else Color.White, -90f, 360f * progress, false,
                            Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
                androidx.compose.animation.AnimatedVisibility(confirming, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                    Box(Modifier.size(76.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                        SFIcon("checkmark.circle.fill", 72.dp, EKColor.success)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                statusText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(horizontal = 18.dp, vertical = 10.dp).testTag("faceGuidance"),
            )
            Text(L("face.capture.privacy"), style = EKFont.footnote, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            val canShoot = !confirming && camera.guidance == FaceCamera.Guidance.ready
            Box(
                Modifier.size(70.dp).alpha(if (canShoot) 1f else 0.4f).background(Color.White, CircleShape)
                    .clickable(enabled = canShoot) { camera.captureNow() }
                    .semantics { contentDescription = L("face.capture.shutter") },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.padding(5.dp).fillMaxSize().border(3.dp, Color.Black.copy(alpha = 0.2f), CircleShape)) }
        }
    }
}

/** Single capture (attendance verification). */
@Composable
fun FaceCaptureView(pose: FacePose, title: String, onCapture: (ByteArray) -> Unit, onUnavailable: (String) -> Unit, onCancel: () -> Unit) {
    FaceCaptureView(listOf(pose), { title }, { m -> m[pose]?.let(onCapture) }, onUnavailable, onCancel)
}
