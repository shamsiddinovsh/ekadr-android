package uz.ekadr.employee.core.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan

/**
 * The app's own soft linear icons, drawn on a 24×24 grid with round caps and joins
 * (same family as `EKCalendarIcon`). Same geometry as the iOS `EKGlyph`.
 */
enum class EKGlyph {
    home, clock, document, person,
    umbrella, medicalCase, timeBack, swap, idCard, certificate, suitcase, edit,
    briefcase, phone, wallet, gear, headset, checklist, globe, bell, contrast, shield, eye, info, logout, pen,
    calendar, people, pin, mail, hourglass, lock, megaphone, card, building, cup, sun, folder, star, gift,
    checkCircle, xCircle;

    internal fun strokes(g: GlyphPen) {
        when (this) {
            home -> {
                g.poly(listOf(3.2f to 11f, 10.6f to 4.4f, 13.4f to 4.4f, 20.8f to 11f), 1.6f)
                g.poly(listOf(5.2f to 9.4f, 5.2f to 20.5f, 18.8f to 20.5f, 18.8f to 9.4f), 2.6f)
                g.poly(listOf(9.8f to 20.5f, 9.8f to 15f, 14.2f to 15f, 14.2f to 20.5f), 1.4f)
            }
            clock -> {
                g.circle(12f, 12f, 8.8f)
                g.poly(listOf(12f to 7.6f, 12f to 12f, 15f to 13.9f), 0.8f)
            }
            document -> {
                g.docOutline()
                g.line(8.6f, 12.6f, 15.4f, 12.6f)
                g.line(8.6f, 16.4f, 12.8f, 16.4f)
            }
            person -> {
                g.circle(12f, 7.8f, 3.9f)
                g.curve(4.6f to 20.6f, 4.6f to 16.4f, 8f to 14.2f, 12f to 14.2f)
                g.curve(12f to 14.2f, 16f to 14.2f, 19.4f to 16.4f, 19.4f to 20.6f)
            }
            umbrella -> {
                g.arc(12f, 12f, 8.8f, 180f, 360f)
                g.curve(20.8f to 12f, 19.5f to 10.6f, 17.4f to 10.6f, 16.4f to 12f)
                g.curve(16.4f to 12f, 15f to 10.4f, 13f to 10.4f, 12f to 12f)
                g.curve(12f to 12f, 11f to 10.4f, 9f to 10.4f, 7.6f to 12f)
                g.curve(7.6f to 12f, 6.6f to 10.6f, 4.5f to 10.6f, 3.2f to 12f)
                g.line(12f, 12f, 12f, 18.6f)
                g.arc(10.1f, 18.6f, 1.9f, 0f, 180f)
            }
            medicalCase -> {
                g.rect(3.2f, 7.2f, 17.6f, 13.4f, 3f)
                g.poly(listOf(8.8f to 7.2f, 8.8f to 4.6f, 15.2f to 4.6f, 15.2f to 7.2f), 1.4f)
                g.line(12f, 11f, 12f, 16.8f)
                g.line(9.1f, 13.9f, 14.9f, 13.9f)
            }
            timeBack -> {
                g.arc(12f, 12f, 8.6f, 200f, 520f)
                g.arrowHead(GlyphPen.point(12f, 12f, 8.6f, 200f), 110f, 3f)
                g.poly(listOf(12f to 8f, 12f to 12f, 14.6f to 13.6f), 0.8f)
            }
            swap -> {
                g.line(4f, 8.2f, 19.5f, 8.2f)
                g.poly(listOf(16.2f to 4.9f, 19.6f to 8.2f, 16.2f to 11.5f), 0.6f)
                g.line(20f, 15.8f, 4.5f, 15.8f)
                g.poly(listOf(7.8f to 12.5f, 4.4f to 15.8f, 7.8f to 19.1f), 0.6f)
            }
            idCard -> {
                g.rect(2.8f, 5f, 18.4f, 14f, 3f)
                g.circle(8.6f, 10.4f, 2f)
                g.curve(5.4f to 16f, 5.8f to 14.2f, 7f to 13.6f, 8.6f to 13.6f)
                g.curve(8.6f to 13.6f, 10.2f to 13.6f, 11.4f to 14.2f, 11.8f to 16f)
                g.line(14.4f, 10f, 18f, 10f)
                g.line(14.4f, 14f, 16.8f, 14f)
            }
            certificate -> {
                g.docOutline()
                g.poly(listOf(8.8f to 14.4f, 11f to 16.6f, 15.2f to 12.2f), 0.6f)
            }
            suitcase -> {
                g.rect(3.2f, 7.4f, 17.6f, 13.2f, 3f)
                g.poly(listOf(8.8f to 7.4f, 8.8f to 4.6f, 15.2f to 4.6f, 15.2f to 7.4f), 1.4f)
                g.line(8f, 7.6f, 8f, 20.4f)
                g.line(16f, 7.6f, 16f, 20.4f)
            }
            briefcase -> {
                g.rect(3.2f, 7.4f, 17.6f, 13.2f, 3f)
                g.poly(listOf(8.8f to 7.4f, 8.8f to 4.8f, 15.2f to 4.8f, 15.2f to 7.4f), 1.4f)
                g.line(3.6f, 12.8f, 10.4f, 12.8f)
                g.line(13.6f, 12.8f, 20.4f, 12.8f)
                g.rect(10.4f, 11.4f, 3.2f, 2.8f, 0.9f)
            }
            phone -> {
                g.rect(6.4f, 2.8f, 11.2f, 18.4f, 3f)
                g.line(10.6f, 17.6f, 13.4f, 17.6f)
            }
            wallet -> {
                g.rect(3.2f, 6.2f, 17.6f, 14f, 3f)
                g.poly(listOf(20.6f to 10f, 15f to 10f, 15f to 15.2f, 20.6f to 15.2f), 2f)
                g.circle(17.6f, 12.6f, 0.35f)
                g.poly(listOf(5.8f to 6f, 14.6f to 3.5f, 16.6f to 4.4f, 16.6f to 6f), 1f)
            }
            gear -> {
                val pts = mutableListOf<Pair<Float, Float>>()
                for (k in 0 until 8) {
                    val a = k * 45f - 90f
                    pts.add(GlyphPen.point(12f, 12f, 6.9f, a - 15))
                    pts.add(GlyphPen.point(12f, 12f, 9.1f, a - 8))
                    pts.add(GlyphPen.point(12f, 12f, 9.1f, a + 8))
                    pts.add(GlyphPen.point(12f, 12f, 6.9f, a + 15))
                }
                g.poly(pts + listOf(pts[0], pts[1]), 0.9f)
                g.circle(12f, 12f, 2.9f)
            }
            headset -> {
                g.arc(12f, 13.4f, 8.2f, 180f, 360f)
                g.rect(3.4f, 13f, 3.8f, 6f, 1.6f)
                g.rect(16.8f, 13f, 3.8f, 6f, 1.6f)
                g.poly(listOf(18.7f to 19f, 18.7f to 19.6f, 16.6f to 21.2f, 13.4f to 21.2f), 1.6f)
            }
            checklist -> {
                g.poly(listOf(3.6f to 6.6f, 5.2f to 8.2f, 8.2f to 5f), 0.5f)
                g.line(11.6f, 6.6f, 20.4f, 6.6f)
                g.poly(listOf(3.6f to 12.6f, 5.2f to 14.2f, 8.2f to 11f), 0.5f)
                g.line(11.6f, 12.6f, 20.4f, 12.6f)
                g.circle(5.8f, 18.4f, 1.7f)
                g.line(11.6f, 18.4f, 20.4f, 18.4f)
            }
            globe -> {
                g.circle(12f, 12f, 8.8f)
                g.ellipse(12f, 12f, 3.9f, 8.8f)
                g.line(3.4f, 12f, 20.6f, 12f)
            }
            bell -> {
                g.poly(listOf(4.8f to 17f, 6.4f to 15.2f, 6.4f to 10.6f), 1.4f)
                g.arc(12f, 10.6f, 5.6f, 180f, 360f)
                g.poly(listOf(17.6f to 10.6f, 17.6f to 15.2f, 19.2f to 17f, 4.8f to 17f), 1.4f)
                g.curve(9.8f to 19.6f, 10.4f to 21.2f, 13.6f to 21.2f, 14.2f to 19.6f)
                g.line(12f, 3.2f, 12f, 5f)
            }
            contrast -> {
                g.circle(12f, 12f, 8.8f)
                g.arc(12f, 12f, 5f, 270f, 450f)
                g.line(12f, 7f, 12f, 17f)
            }
            shield -> {
                g.curve(12f to 3.2f, 14.4f to 4.4f, 16.8f to 5.4f, 19.2f to 5.9f)
                g.curve(19.2f to 5.9f, 19.6f to 13.4f, 17f to 18.4f, 12f to 20.8f)
                g.curve(12f to 20.8f, 7f to 18.4f, 4.4f to 13.4f, 4.8f to 5.9f)
                g.curve(4.8f to 5.9f, 7.2f to 5.4f, 9.6f to 4.4f, 12f to 3.2f)
                g.poly(listOf(8.9f to 12.1f, 11f to 14.2f, 15.1f to 10f), 0.5f)
            }
            eye -> {
                g.curve(2.8f to 12f, 5.6f to 6.6f, 18.4f to 6.6f, 21.2f to 12f)
                g.curve(21.2f to 12f, 18.4f to 17.4f, 5.6f to 17.4f, 2.8f to 12f)
                g.circle(12f, 12f, 3f)
            }
            info -> {
                g.circle(12f, 12f, 8.8f)
                g.line(12f, 11f, 12f, 16.4f)
                g.circle(12f, 7.9f, 0.35f)
            }
            logout -> {
                g.poly(listOf(10.4f to 3.8f, 4.4f to 3.8f, 4.4f to 20.2f, 10.4f to 20.2f), 2.6f)
                g.line(9.6f, 12f, 20f, 12f)
                g.poly(listOf(16.4f to 8.4f, 20f to 12f, 16.4f to 15.6f), 0.6f)
            }
            pen -> {
                g.poly(listOf(16.6f to 3.8f, 20.2f to 7.4f, 9.2f to 18.4f, 4.4f to 19.6f, 5.6f to 14.8f, 16.6f to 3.8f, 20.2f to 7.4f), 0.8f)
                g.line(14.2f, 6.2f, 17.8f, 9.8f)
            }
            calendar -> {
                g.rect(3.4f, 5f, 17.2f, 15.8f, 3.6f)
                g.line(3.6f, 10.2f, 20.4f, 10.2f)
                g.line(8.4f, 3.2f, 8.4f, 6.6f)
                g.line(15.6f, 3.2f, 15.6f, 6.6f)
                g.circle(8.4f, 14.4f, 0.3f); g.circle(12f, 14.4f, 0.3f); g.circle(15.6f, 14.4f, 0.3f)
                g.circle(8.4f, 17.4f, 0.3f); g.circle(12f, 17.4f, 0.3f)
            }
            people -> {
                g.circle(9.4f, 8.2f, 3.4f)
                g.curve(3f to 19.8f, 3f to 16.2f, 5.8f to 14.2f, 9.4f to 14.2f)
                g.curve(9.4f to 14.2f, 13f to 14.2f, 15.8f to 16.2f, 15.8f to 19.8f)
                g.curve(15.2f to 4.9f, 17.2f to 5.3f, 18.4f to 6.7f, 18.4f to 8.3f)
                g.curve(18.4f to 8.3f, 18.4f to 9.9f, 17.2f to 11.2f, 15.6f to 11.6f)
                g.curve(17.4f to 14.6f, 19.6f to 15.2f, 21f to 16.9f, 21f to 19.8f)
            }
            pin -> {
                g.curve(12f to 21f, 8.2f to 17.2f, 5f to 13.6f, 5f to 10f)
                g.arc(12f, 10f, 7f, 180f, 360f)
                g.curve(19f to 10f, 19f to 13.6f, 15.8f to 17.2f, 12f to 21f)
                g.circle(12f, 10f, 2.6f)
            }
            mail -> {
                g.rect(3f, 5.4f, 18f, 13.2f, 3f)
                g.poly(listOf(6.4f to 9.2f, 12f to 13f, 17.6f to 9.2f), 1.2f)
            }
            hourglass -> {
                g.line(6f, 3.4f, 18f, 3.4f)
                g.line(6f, 20.6f, 18f, 20.6f)
                g.poly(listOf(7.6f to 3.6f, 7.6f to 6.4f, 12f to 12f, 16.4f to 6.4f, 16.4f to 3.6f), 2.2f)
                g.poly(listOf(7.6f to 20.4f, 7.6f to 17.6f, 12f to 12f, 16.4f to 17.6f, 16.4f to 20.4f), 2.2f)
            }
            lock -> {
                g.rect(4.4f, 10.4f, 15.2f, 10.4f, 3f)
                g.poly(listOf(7.8f to 10.4f, 7.8f to 7.6f), 0f)
                g.arc(12f, 7.6f, 4.2f, 180f, 360f)
                g.line(16.2f, 7.6f, 16.2f, 10.4f)
                g.line(12f, 14.4f, 12f, 16.6f)
            }
            megaphone -> {
                g.poly(listOf(4f to 9.4f, 4f to 14.6f, 8.4f to 14.6f, 18.6f to 19.4f, 18.6f to 4.6f, 8.4f to 9.4f, 4f to 9.4f, 4f to 14.6f), 1.4f)
                g.line(8.4f, 9.6f, 8.4f, 14.4f)
                g.poly(listOf(7f to 14.8f, 8.4f to 20f, 10.8f to 20f, 10.4f to 15.8f), 0.8f)
            }
            card -> {
                g.rect(2.8f, 5.4f, 18.4f, 13.2f, 3f)
                g.line(3f, 9.8f, 21f, 9.8f)
                g.line(6.6f, 15f, 10f, 15f)
            }
            building -> {
                g.poly(listOf(3.2f to 9f, 12f to 4f, 20.8f to 9f), 1f)
                g.line(3.6f, 20.4f, 20.4f, 20.4f)
                g.line(6f, 11.4f, 6f, 17.6f)
                g.line(10f, 11.4f, 10f, 17.6f)
                g.line(14f, 11.4f, 14f, 17.6f)
                g.line(18f, 11.4f, 18f, 17.6f)
            }
            cup -> {
                g.poly(listOf(4.4f to 8.6f, 4.4f to 14.4f, 8.4f to 18.4f, 12.4f to 18.4f, 16.4f to 14.4f, 16.4f to 8.6f, 4.4f to 8.6f, 4.4f to 14.4f), 3.2f)
                g.curve(16.4f to 10f, 19.8f to 9.6f, 20.6f to 14f, 16.2f to 14.2f)
                g.line(4.2f, 21f, 16.6f, 21f)
                g.line(8.4f, 3.2f, 8.4f, 5.4f)
                g.line(12.4f, 3.2f, 12.4f, 5.4f)
            }
            sun -> {
                g.circle(12f, 12f, 4f)
                for (k in 0 until 8) {
                    val a = k * 45f
                    val p1 = GlyphPen.point(12f, 12f, 6.9f, a)
                    val p2 = GlyphPen.point(12f, 12f, 8.9f, a)
                    g.line(p1.first, p1.second, p2.first, p2.second)
                }
            }
            folder -> {
                g.poly(listOf(3.2f to 12f, 3.2f to 4.6f, 9.2f to 4.6f, 11.2f to 7.2f, 20.8f to 7.2f, 20.8f to 19.6f, 3.2f to 19.6f, 3.2f to 12f), 2.4f)
                g.line(3.4f, 10.6f, 20.6f, 10.6f)
            }
            star -> {
                val pts = (0 until 10).map { k -> GlyphPen.point(12f, 12.6f, if (k % 2 == 0) 9f else 4.3f, k * 36f - 90f) }
                g.poly(pts + listOf(pts[0], pts[1]), 1f)
            }
            gift -> {
                g.rect(3.4f, 8f, 17.2f, 4.4f, 1.6f)
                g.poly(listOf(5f to 12.4f, 5f to 20.4f, 19f to 20.4f, 19f to 12.4f), 2.2f)
                g.line(12f, 8f, 12f, 20.4f)
                g.curve(12f to 8f, 10.6f to 4.4f, 6.6f to 4.2f, 7.6f to 6.8f)
                g.curve(7.6f to 6.8f, 8.2f to 7.8f, 10.4f to 8f, 12f to 8f)
                g.curve(12f to 8f, 13.4f to 4.4f, 17.4f to 4.2f, 16.4f to 6.8f)
                g.curve(16.4f to 6.8f, 15.8f to 7.8f, 13.6f to 8f, 12f to 8f)
            }
            checkCircle -> {
                g.circle(12f, 12f, 8.8f)
                g.poly(listOf(8.4f to 12.2f, 10.9f to 14.6f, 15.8f to 9.6f), 0.6f)
            }
            xCircle -> {
                g.circle(12f, 12f, 8.8f)
                g.line(9.2f, 9.2f, 14.8f, 14.8f)
                g.line(14.8f, 9.2f, 9.2f, 14.8f)
            }
            edit -> {
                g.poly(listOf(11.2f to 4f, 4f to 4f, 4f to 20f, 20f to 20f, 20f to 12.8f), 3f)
                g.poly(listOf(17.6f to 3.6f, 20.4f to 6.4f, 12.2f to 14.6f, 8.8f to 15.2f, 9.4f to 11.8f, 17.6f to 3.6f), 0.7f)
            }
        }
    }

    fun path(sizePx: Float): Path {
        val pen = GlyphPen(sizePx / 24f)
        strokes(pen)
        return pen.path
    }

    companion object {
        /** The glyph standing in for an SF Symbol name used across the app (null = use the fallback icon). */
        fun forSymbol(name: String): EKGlyph? {
            val n = name.replace(".fill", "")
            symbolMap[n]?.let { return it }
            for ((prefix, glyph) in prefixMap) if (n.startsWith(prefix)) return glyph
            return null
        }

        private val symbolMap: Map<String, EKGlyph> = mapOf(
            "house" to home, "clock" to clock, "person" to person, "person.crop.circle" to person,
            "person.2" to people, "person.3" to people, "figure.2.and.child.holdinghands" to people,
            "mappin" to pin, "mappin.and.ellipse" to pin, "location" to pin, "location.circle" to pin,
            "phone" to phone, "phone.badge.waveform" to phone, "envelope" to mail, "envelope.badge" to mail,
            "hourglass" to hourglass, "checklist" to checklist, "beach.umbrella" to umbrella, "airplane" to suitcase,
            "arrow.left.arrow.right" to swap, "cross.case" to medicalCase, "clock.arrow.circlepath" to timeBack,
            "arrow.counterclockwise" to timeBack, "lock" to lock, "lock.rotation" to lock, "key" to lock,
            "person.badge.key" to lock, "lock.shield" to shield, "shield.lefthalf.filled" to shield,
            "checkmark.shield" to shield, "globe" to globe, "bell" to bell, "info.circle" to info, "eye" to eye,
            "hand.raised" to eye, "gearshape" to gear, "headset" to headset, "megaphone" to megaphone,
            "creditcard" to card, "banknote" to card, "building.columns" to building, "building.2" to building,
            "cup.and.saucer" to cup, "sun.max" to sun, "folder" to folder, "questionmark.folder" to folder,
            "star" to star, "star.circle" to star, "gift" to gift, "party.popper" to gift, "wallet.bifold" to wallet,
            "briefcase" to briefcase, "square.and.pencil" to edit, "pencil" to pen, "signature" to pen,
            "person.text.rectangle" to idCard, "person.crop.rectangle" to idCard, "doc.badge.ellipsis" to certificate,
            "checkmark.seal" to certificate, "circle.lefthalf" to contrast, "circle.lefthalf.filled" to contrast,
            "rectangle.portrait.and.arrow.right" to logout, "checkmark.circle" to checkCircle, "xmark.circle" to xCircle,
        )
        private val prefixMap = listOf("calendar" to calendar, "doc" to document, "clock.badge" to clock, "bell." to bell)
    }
}

/** Small path builder on the 24 grid (CoreGraphics semantics, incl. tangent arcs for rounded corners). */
internal class GlyphPen(private val s: Float) {
    val path = Path()

    private fun p(x: Float, y: Float) = Offset(x * s, y * s)

    companion object {
        fun point(cx: Float, cy: Float, r: Float, deg: Float): Pair<Float, Float> {
            val a = Math.toRadians(deg.toDouble())
            return (cx + r * cos(a)).toFloat() to (cy + r * sin(a)).toFloat()
        }
    }

    /** Page with a folded top-right corner. */
    fun docOutline() {
        poly(listOf(13.6f to 3.2f, 5f to 3.2f, 5f to 20.8f, 19f to 20.8f, 19f to 8.6f, 13.6f to 3.2f, 5f to 3.2f), 2.6f)
        poly(listOf(13.6f to 3.6f, 13.6f to 8.6f, 18.6f to 8.6f), 1.6f)
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        val a = p(x1, y1); val b = p(x2, y2)
        path.moveTo(a.x, a.y); path.lineTo(b.x, b.y)
    }

    private var cur = Offset.Zero

    /** Open polyline with rounded inner corners (CGPath `addArc(tangent1End:tangent2End:radius:)`). */
    fun poly(pts: List<Pair<Float, Float>>, r: Float) {
        if (pts.isEmpty()) return
        val first = p(pts[0].first, pts[0].second)
        path.moveTo(first.x, first.y)
        cur = first
        for (i in 1 until pts.size) {
            val c = p(pts[i].first, pts[i].second)
            if (i < pts.size - 1 && r > 0) {
                tangentArc(c, p(pts[i + 1].first, pts[i + 1].second), r * s)
            } else {
                path.lineTo(c.x, c.y)
                cur = c
            }
        }
    }

    private fun tangentArc(corner: Offset, next: Offset, radius: Float) {
        val v1 = cur - corner
        val v2 = next - corner
        val l1 = hypot(v1.x, v1.y)
        val l2 = hypot(v2.x, v2.y)
        if (l1 < 1e-4f || l2 < 1e-4f) { path.lineTo(corner.x, corner.y); cur = corner; return }
        val u1 = Offset(v1.x / l1, v1.y / l1)
        val u2 = Offset(v2.x / l2, v2.y / l2)
        val cosT = (u1.x * u2.x + u1.y * u2.y).coerceIn(-1f, 1f)
        val theta = acos(cosT) // angle between the two legs
        if (theta < 1e-3f || abs(theta - Math.PI.toFloat()) < 1e-3f) { path.lineTo(corner.x, corner.y); cur = corner; return }
        val d = radius / tan(theta / 2)
        val t1 = corner + u1 * d
        val t2 = corner + u2 * d
        path.lineTo(t1.x, t1.y)
        val sweep = Math.PI.toFloat() - theta
        val h = 4f / 3f * tan(sweep / 4) * radius
        val c1 = t1 + (corner - t1).let { val l = hypot(it.x, it.y); Offset(it.x / l, it.y / l) } * h
        val c2 = t2 + (corner - t2).let { val l = hypot(it.x, it.y); Offset(it.x / l, it.y / l) } * h
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, t2.x, t2.y)
        cur = t2
    }

    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) {
        path.addRoundRect(RoundRect(Rect(x * s, y * s, (x + w) * s, (y + h) * s), CornerRadius(r * s, r * s)))
    }

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float) {
        path.addOval(Rect((cx - rx) * s, (cy - ry) * s, (cx + rx) * s, (cy + ry) * s))
    }

    fun circle(cx: Float, cy: Float, r: Float) {
        path.addOval(Rect((cx - r) * s, (cy - r) * s, (cx + r) * s, (cy + r) * s))
    }

    /** Arc sampled from `from`° to `to`° (degrees grow clockwise on screen; 0° = right). */
    fun arc(cx: Float, cy: Float, r: Float, from: Float, to: Float) {
        val steps = max(8, (abs(to - from) / 6).toInt())
        for (i in 0..steps) {
            val (x, y) = point(cx, cy, r, from + (to - from) * i / steps)
            val pt = p(x, y)
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
    }

    fun curve(a: Pair<Float, Float>, c1: Pair<Float, Float>, c2: Pair<Float, Float>, b: Pair<Float, Float>) {
        val pa = p(a.first, a.second); val p1 = p(c1.first, c1.second); val p2 = p(c2.first, c2.second); val pb = p(b.first, b.second)
        path.moveTo(pa.x, pa.y)
        path.cubicTo(p1.x, p1.y, p2.x, p2.y, pb.x, pb.y)
    }

    /** Open chevron with its tip at `tip`, pointing along `towards`°. */
    fun arrowHead(tip: Pair<Float, Float>, towards: Float, size: Float) {
        val back1 = point(tip.first, tip.second, size, towards + 180 - 45)
        val back2 = point(tip.first, tip.second, size, towards + 180 + 45)
        poly(listOf(back1, tip, back2), 0.5f)
    }
}

@Composable
fun EKGlyphView(glyph: EKGlyph, size: Dp = 22.dp, color: Color = EKColor.textPrimary, lineWidth: Float = 1.6f, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val px = this.size.width
        val path = glyph.path(px)
        drawPath(path, color, style = Stroke(width = lineWidth * px / 24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Calm brand tile for an `EKGlyph`: logo-blue linear icon (red for destructive rows). */
@Composable
fun GlyphTile(glyph: EKGlyph, size: Dp = 44.dp, destructive: Boolean = false) {
    val tint = if (destructive) EKColor.error else EKColor.logoBlue
    androidx.compose.foundation.layout.Box(Modifier.size(size), contentAlignment = androidx.compose.ui.Alignment.Center) {
        EKGlyphView(glyph, size * 0.7f, tint, 1.6f)
    }
}
