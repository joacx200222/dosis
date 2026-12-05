package app.dosis.android.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.dosis.core.export.JournalReport
import app.dosis.core.ui.DosisPalette
import java.io.OutputStream

/** Draws a [JournalReport] onto A4 pages with Android's built-in PdfDocument (no extra libraries). */
object PdfExport {
    private const val PAGE_W = 595 // A4 in PostScript points
    private const val PAGE_H = 842
    private const val MARGIN = 40f
    private const val CELL_PAD = 4f

    private val blue = DosisPalette.Blue.toInt()
    private val muted = DosisPalette.InkMuted.toInt()
    private val ink = DosisPalette.Ink.toInt()
    private val line = 0xFFE3E5E8.toInt()

    private fun paint(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun write(report: JournalReport, out: OutputStream) {
        val title = paint(22f, blue, bold = true)
        val sub = paint(9f, muted)
        val h2 = paint(10f, blue, bold = true).apply { letterSpacing = 0.08f }
        val th = paint(8.5f, ink, bold = true)
        val td = paint(8.5f, ink)
        val note = paint(7.5f, muted)
        val rule = Paint().apply { color = line; strokeWidth = 0.6f }
        val heavyRule = Paint().apply { color = ink; strokeWidth = 1.2f }
        val width = PAGE_W - 2 * MARGIN

        val doc = PdfDocument()
        var pageNo = 0
        lateinit var page: PdfDocument.Page
        lateinit var canvas: Canvas
        var y = 0f

        fun startPage() {
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            canvas = page.canvas
            y = MARGIN
            canvas.drawText("$pageNo", PAGE_W - MARGIN, PAGE_H - MARGIN / 2, note.apply { textAlign = Paint.Align.RIGHT })
            note.textAlign = Paint.Align.LEFT
        }

        fun layout(text: String, p: TextPaint, w: Float): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, p, w.toInt().coerceAtLeast(10))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build()

        fun draw(l: StaticLayout, x: Float, top: Float) {
            canvas.save()
            canvas.translate(x, top)
            l.draw(canvas)
            canvas.restore()
        }

        /** Starts a new page when [h] points don't fit; returns true if it did. */
        fun ensure(h: Float): Boolean {
            if (y + h <= PAGE_H - MARGIN - 12) return false
            doc.finishPage(page)
            startPage()
            return true
        }

        fun paragraph(text: String, p: TextPaint, after: Float = 4f) {
            val l = layout(text, p, width)
            ensure(l.height.toFloat())
            draw(l, MARGIN, y)
            y += l.height + after
        }

        startPage()
        paragraph(report.title, title, 2f)
        paragraph(report.subtitle, sub, 14f)

        for (s in report.sections) {
            val total = s.widths.sum()
            val cols = s.widths.map { it / total * width }
            fun xs() = cols.runningFold(MARGIN) { acc, w -> acc + w }

            fun header() {
                val cells = s.header.mapIndexed { i, h -> layout(h, th, cols[i] - CELL_PAD) }
                val h = cells.maxOf { it.height } + CELL_PAD * 2
                val x = xs()
                cells.forEachIndexed { i, l -> draw(l, x[i], y + CELL_PAD) }
                y += h
                canvas.drawLine(MARGIN, y, MARGIN + width, y, heavyRule)
            }

            // Keep the section title with its header and first row.
            ensure(60f)
            y += 10f
            paragraph(s.title.uppercase(), h2, 6f)
            if (s.rows.isEmpty()) {
                paragraph(s.empty, note, 4f)
            } else {
                header()
                for (row in s.rows) {
                    val cells = row.mapIndexed { i, c -> layout(c, td, cols[i] - CELL_PAD) }
                    val h = cells.maxOf { it.height } + CELL_PAD * 2
                    if (ensure(h)) header()
                    val x = xs()
                    cells.forEachIndexed { i, l -> draw(l, x[i], y + CELL_PAD) }
                    y += h
                    canvas.drawLine(MARGIN, y, MARGIN + width, y, rule)
                }
            }
            s.note?.let { y += 4f; paragraph(it, note, 4f) }
        }

        y += 16f
        paragraph(report.footer, note)
        doc.finishPage(page)
        doc.writeTo(out)
        doc.close()
    }
}
