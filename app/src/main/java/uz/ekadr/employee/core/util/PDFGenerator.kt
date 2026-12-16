package uz.ekadr.employee.core.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import uz.ekadr.employee.R
import uz.ekadr.employee.core.l10n.L
import java.io.File
import java.time.Instant

/**
 * Generates clearly watermarked demo PDFs locally (payslips, document previews).
 * Real documents will be downloaded from the backend once it exists.
 */
object PDFGenerator {
    data class Section(val heading: String, val rows: List<Pair<String, String>>)

    fun make(context: Context, fileName: String, title: String, subtitle: String, sections: List<Section>, body: String? = null): File? {
        val pw = 595; val ph = 842 // A4 @ 72 dpi
        val margin = 48f
        val navy = Color.parseColor("#0B2033")
        val gray = Color.parseColor("#5E6E82")
        val teal = Color.parseColor("#08A6A6")
        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f

        fun paint(size: Float, color: Int, bold: Boolean = false, heavy: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = when { heavy -> Typeface.create(Typeface.DEFAULT, 900, false); bold -> Typeface.DEFAULT_BOLD; else -> Typeface.DEFAULT }
        }

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            val p = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo).create())
            page = p
            val cv = p.canvas
            canvas = cv
            // Watermark
            val wm = paint(90f, Color.argb((0.06 * 255).toInt(), 0x24, 0x57, 0xE6), heavy = true)
            val text = L("pdf.watermark")
            cv.save()
            cv.translate(pw / 2f, ph / 2f)
            cv.rotate(-30f)
            cv.drawText(text, -wm.measureText(text) / 2, wm.textSize / 3, wm)
            cv.restore()
            // Header
            // The PDF is always light: resolve the light-mode logo even when the app is dark.
            val light = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or android.content.res.Configuration.UI_MODE_NIGHT_NO
            })
            ContextCompat.getDrawable(light, R.drawable.brand_mark)?.let { d ->
                d.setBounds(margin.toInt(), 40, margin.toInt() + 46, 68); d.draw(cv)
            }
            cv.drawText("eKadr", margin + 54, 41 + 20f, paint(20f, Color.parseColor("#171367"), heavy = true))
            cv.drawText(L("pdf.demoLabel"), pw - margin - 140, 48 + 9f, paint(9f, teal, bold = true))
            cv.drawRect(margin, 82f, pw - margin, 83f, Paint().apply { color = Color.parseColor("#E5ECEF") })
            y = 104f
        }

        fun draw(text: String, p: TextPaint, x: Float = margin, width: Float? = null, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): Float {
            val w = (width ?: (pw - margin - x)).toInt()
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, p, w).setAlignment(align).build()
            val cv = canvas ?: return 0f
            cv.save(); cv.translate(x, y); layout.draw(cv); cv.restore()
            return layout.height.toFloat()
        }

        return try {
            newPage()
            y += draw(title, paint(22f, navy, bold = true)) + 4
            y += draw(subtitle, paint(12f, gray)) + 20
            val divider = Paint().apply { color = Color.parseColor("#F1F5F7") }
            for (section in sections) {
                if (y > ph - 140) newPage()
                y += draw(section.heading.uppercase(), paint(10f, teal, bold = true)) + 8
                for ((label, value) in section.rows) {
                    if (y > ph - 80) newPage()
                    val colW = (pw - margin * 2) / 2
                    val h1 = draw(label, paint(12f, gray), width = colW)
                    val h2 = draw(value, paint(12f, navy, bold = true), x = margin + colW, width = colW, align = Layout.Alignment.ALIGN_OPPOSITE)
                    y += maxOf(h1, h2) + 6
                    canvas?.drawRect(margin, y - 3, pw - margin, y - 2.5f, divider)
                }
                y += 16
            }
            if (body != null) {
                if (y > ph - 160) newPage()
                y += draw(body, paint(12f, navy)) + 16
            }
            y = maxOf(y, ph - 90f)
            draw(L("pdf.footer", EKFormat.dateTime(Instant.now())), paint(9f, gray))
            page?.let { doc.finishPage(it) }
            val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
            val file = File(dir, "${fileName.replace("/", "-")}.pdf")
            file.outputStream().use { doc.writeTo(it) }
            file
        } catch (e: Exception) {
            null
        } finally {
            doc.close()
        }
    }

    /** Renders every page of a PDF to bitmaps for the in-app preview. */
    fun render(file: File, widthPx: Int): List<Bitmap> {
        val out = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                for (i in 0 until r.pageCount) {
                    r.openPage(i).use { p ->
                        val h = (widthPx.toFloat() * p.height / p.width).toInt()
                        val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        out += bmp
                    }
                }
            }
        }
        return out
    }

    /** System share sheet for a generated PDF. */
    fun share(context: Context, file: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
