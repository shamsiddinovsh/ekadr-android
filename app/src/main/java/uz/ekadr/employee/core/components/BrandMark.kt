package uz.ekadr.employee.core.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The eKadr mark rebuilt from the brand SVG (viewBox 140×86) as three separate shapes so each element can be
 * animated on its own: ring (the "e" bowl with the opening cut out), bar (the "e" crossbar), chevron (the "K").
 */
object EKMark {
    private class Space(val w: Float, val h: Float) {
        fun p(x: Float, y: Float) = Offset(x * w / 140f, y * h / 86f)
        fun circle(cx: Float, cy: Float, r: Float) = Path().apply {
            addOval(Rect(p(cx - r, cy - r), p(cx + r, cy + r)))
        }
        fun polygon(vararg pts: Pair<Float, Float>) = Path().apply {
            pts.forEachIndexed { i, (x, y) -> val o = p(x, y); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            close()
        }
    }

    private fun op(a: Path, b: Path, o: PathOperation) = Path().apply { op(a, b, o) }

    fun ring(w: Float, h: Float): Path {
        val m = Space(w, h)
        val opening = m.polygon(44.4f to 50.8f, 100f to 14f, 100f to 73.5f)
        return op(op(m.circle(42f, 43f, 42f), m.circle(42f, 43f, 22.8f), PathOperation.Difference), opening, PathOperation.Difference)
    }

    fun bar(w: Float, h: Float): Path {
        val m = Space(w, h)
        return op(m.polygon(30.25f to 43.8f, 90f to 4.4f, 90f to 21.46f, 38.1f to 55.7f), m.circle(42f, 43f, 42f), PathOperation.Intersect)
    }

    /** The whole "e" (bowl ∪ crossbar) as one outline. */
    fun e(w: Float, h: Float): Path = op(ring(w, h), bar(w, h), PathOperation.Union)

    fun chevron(w: Float, h: Float): Path =
        Space(w, h).polygon(73.2f to 43.3f, 112.7f to 1f, 139.5f to 1f, 100.6f to 43.3f, 140f to 85f, 112.5f to 85f)

    fun all(w: Float, h: Float): Path = op(e(w, h), chevron(w, h), PathOperation.Union)

    /** The first `fraction` of the path's total length, across all its contours (SwiftUI `trim(from: 0, to:)`). */
    fun trim(path: Path, fraction: Float): Path {
        if (fraction >= 1f) return path
        val out = android.graphics.Path()
        if (fraction <= 0f) return out.asComposePath()
        val src = path.asAndroidPath()
        val pm = android.graphics.PathMeasure(src, false)
        var total = 0f
        do { total += pm.length } while (pm.nextContour())
        var remaining = total * fraction
        val pm2 = android.graphics.PathMeasure(src, false)
        do {
            val len = pm2.length
            if (remaining <= 0f) break
            pm2.getSegment(0f, minOf(len, remaining), out, true)
            remaining -= len
        } while (pm2.nextContour())
        return out.asComposePath()
    }
}

/**
 * Brand mark reveal used by the splash. The "e" and the "K" first draw their outer borders (`ring`, `chevron` are
 * trim progress 0…1), then the gradient fill fades in (`fill`), and a soft light sweeps across the finished mark
 * (`shine` −1…1, outside that range the band is off the mark).
 */
@Composable
fun BrandMarkReveal(width: Dp = 140.dp, ring: Float = 1f, chevron: Float = 1f, fill: Float = 1f, shine: Float = -2f, modifier: Modifier = Modifier) {
    val dark = EKAppearance.isDark
    val colors = if (dark) listOf(hex(0x6F8DFF), hex(0x4A63F5), hex(0x3A3FD6)) else listOf(hex(0x4A6CFF), hex(0x3248E6), hex(0x1E2296))
    Canvas(modifier.size(width, width * 86f / 140f)) {
        val w = size.width; val h = size.height
        val brush = Brush.verticalGradient(0f to colors[0], 0.55f to colors[1], 1f to colors[2])
        val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (fill < 1f) {
            drawPath(EKMark.trim(EKMark.e(w, h), ring), brush, alpha = 1f - fill, style = stroke)
            drawPath(EKMark.trim(EKMark.chevron(w, h), chevron), brush, alpha = 1f - fill, style = stroke)
        }
        if (fill > 0f) {
            drawPath(EKMark.ring(w, h), brush, alpha = fill)
            drawPath(EKMark.bar(w, h), brush, alpha = fill)
            drawPath(EKMark.chevron(w, h), brush, alpha = fill)
        }
        if (shine > -1.5f && shine < 1.5f) {
            clipPath(EKMark.all(w, h)) {
                val cx = w / 2 + shine * w * 0.8f
                rotate(20f, Offset(cx, h / 2)) {
                    val bw = w * 0.32f
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0f)), startX = cx - bw / 2, endX = cx + bw / 2),
                        topLeft = Offset(cx - bw / 2, -h * 0.4f), size = androidx.compose.ui.geometry.Size(bw, h * 1.8f),
                    )
                }
            }
        }
    }
}
