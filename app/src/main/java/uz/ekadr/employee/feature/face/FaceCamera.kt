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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

    val previewView: (Context) -> PreviewView = { ctx -> PreviewView(ctx).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        // TextureView, so the preview can be clipped to the circle (a SurfaceView ignores Compose clipping).
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }.also { view = it } }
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
 * Face ID–style capture screen: dark background, the live camera in a circle with the tick ring around it, a
 * large instruction above and the live guidance below. No shutter — the frame is taken automatically once it
 * holds steady (the current pose's ring segment fills green meanwhile). Walks through `poses` in ONE camera
 * session (front → left → right) with a short "captured ✓" between them.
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
            Haptics.success()
            confirming = true
            val last = index + 1 >= poses.size
            if (last) camera.stop()
            scope.launch {
                delay(if (last) 650 else 800)
                if (last) { onComplete(captures); return@launch }
                index += 1
                confirming = false
                camera.rearm(poses[index])
            }
        }
        camera.rearm(poses[0])
        camera.start(context, owner)
        if (camera.status == FaceCamera.Status.unavailable) onUnavailable("camera_unavailable")
        if (camera.status == FaceCamera.Status.denied) onUnavailable("camera_denied")
    }
    DisposableEffect(Unit) { onDispose { camera.stop() } }

    val statusText = when {
        confirming -> if (index + 1 >= poses.size) L("face.capture.done") else L("face.capture.saved")
        camera.status == FaceCamera.Status.running -> camera.guidance.text
        camera.status == FaceCamera.Status.unavailable -> L("apierr.camera_unavailable")
        camera.status == FaceCamera.Status.denied -> L("apierr.camera_denied")
        else -> L("common.loading")
    }
    val good = confirming || camera.guidance == FaceCamera.Guidance.ready
    val fill by animateFloatAsState(if (confirming) 1f else camera.steadiness.toFloat(), tween(250), label = "fill")
    val segments = FaceScanRing.layout(poses).mapIndexed { i, arc ->
        val done = captures[poses[i]] != null
        FaceScanRing.Segment(arc.first, arc.second, if (done) 1f else if (i == index) fill else 0f,
            i == index && !done && camera.status == FaceCamera.Status.running)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(Modifier.fillMaxSize().coverBarsPadding().padding(horizontal = 22.dp)) {
            val d = (maxWidth - 100.dp).coerceIn(160.dp, 310.dp).let { if (maxHeight < 640.dp) minOf(it, maxHeight * 0.42f) else it }
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                // Top bar
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        L("common.cancel"), fontSize = 17.sp, color = Color.White,
                        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                            .clickable { camera.stop(); onCancel() }.wrapContentHeight().padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    if (AppConfig.shared.isDemo) DemoBadge()
                }
                AnimatedContent(minOf(index, poses.size - 1), transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(250)) }, label = "title") { i ->
                    Text(
                        title(i), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = TextAlign.Center, maxLines = 2,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(top = 8.dp).wrapContentHeight().testTag("faceCaptureTitle"),
                    )
                }
                Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
                Box(Modifier.fillMaxWidth().clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                    FaceScanRing(diameter = d, segments = segments)
                    Box(
                        Modifier.size(d).clip(CircleShape).background(Color(0xFF1C1C1E)).border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (camera.status == FaceCamera.Status.running || camera.status == FaceCamera.Status.starting) {
                            AndroidView(factory = camera.previewView, modifier = Modifier.fillMaxSize())
                        } else {
                            SFIcon("faceid", d * 0.32f, Color.White.copy(alpha = 0.35f))
                        }
                        androidx.compose.animation.AnimatedVisibility(confirming, enter = scaleIn(initialScale = 0.6f) + fadeIn(), exit = scaleOut() + fadeOut()) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(70.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                                    SFIcon("checkmark.circle.fill", 76.dp, FaceScanRing.green)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
                AnimatedContent(statusText, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) }, label = "status") { s ->
                    Text(
                        s, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (good) FaceScanRing.green else Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight().testTag("faceGuidance"),
                    )
                }
                if (poses.size > 1) {
                    Row(Modifier.padding(top = 10.dp).semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        poses.forEachIndexed { i, pose ->
                            val done = captures[pose] != null
                            val current = i == index
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    Modifier.size(26.dp).background(
                                        if (done) FaceScanRing.green else Color.White.copy(alpha = if (current) 0.22f else 0.08f), CircleShape,
                                    ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (done) SFIcon("checkmark", 14.dp, Color.Black)
                                    else Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = if (current) 1f else 0.5f))
                                }
                                Text(
                                    L("enroll.poseShort.${pose.name}"), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                                    color = if (done) FaceScanRing.green else Color.White.copy(alpha = if (current) 0.9f else 0.45f),
                                )
                            }
                        }
                    }
                }
                Text(
                    L("face.capture.privacy"), style = EKFont.footnote, color = Color.White.copy(alpha = 0.5f), textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
                )
            }
        }
    }
}

/** Single capture (attendance verification). */
@Composable
fun FaceCaptureView(pose: FacePose, title: String, onCapture: (ByteArray) -> Unit, onUnavailable: (String) -> Unit, onCancel: () -> Unit) {
    FaceCaptureView(listOf(pose), { title }, { m -> m[pose]?.let(onCapture) }, onUnavailable, onCancel)
}
