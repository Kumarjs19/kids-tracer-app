package com.example.kidstracer.features.accounts

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetOwner
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import com.example.kidstracer.features.worksheet.ui.AndroidPathSink
import com.example.kidstracer.features.worksheet.ui.SheetRenderer
import com.example.kidstracer.features.worksheet.ui.STAMP_TOP
import com.example.kidstracer.features.worksheet.ui.drawStamps
import com.example.kidstracer.features.worksheet.ui.glyphEdge
import com.example.kidstracer.features.worksheet.ui.glyphOffsetX
import com.example.kidstracer.features.worksheet.ui.glyphSpan
import com.example.kidstracer.features.worksheet.ui.stampsWidth
import java.io.File

/** One child's paper, or an empty sheet with the child's name when [sub] is null. */
class Paper(val owner: SheetOwner?, val sub: Submission?)

/** Worksheets and handed-in work as a PDF, to send to a parent or to print. Nothing leaves the phone until an adult picks an app to send it with. */
object WorkPdf {
    private const val DIR = "papers"
    private const val W = SheetPlanner.A4_W
    private const val H = SheetPlanner.A4_H
    private const val M = 36f

    /** How long a copy stays, so that a slow mail or upload can still read it. */
    const val KEEP_MS = 24 * 60 * 60 * 1000L

    fun make(ctx: Context, name: String, spec: AssignmentSpec, library: GlyphLibrary, papers: List<Paper>): File {
        clear(ctx, KEEP_MS)
        // A folder of its own, so that two files with the same name do not replace each other while one is being sent.
        val file = File(File(File(ctx.cacheDir, DIR), System.currentTimeMillis().toString()).apply { mkdirs() }, name)
        val doc = PdfDocument()
        try {
            val renderer = SheetRenderer(library)
            val plan = SheetPlanner(library).plan(spec)
            var n = 0
            fun page(draw: (Canvas) -> Unit) {
                val p = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), ++n).create())
                draw(p.canvas); doc.finishPage(p)
            }
            for (p in papers) {
                val stamps = p.sub?.let(::stampsOf).orEmpty()
                val room = W - M - maxOf(M, stampsWidth(stamps.size) + 18f)
                if (p.sub != null && p.sub.paper.isEmpty()) traced(p.sub, library).let { rows ->
                    rows.forEachIndexed { i, row ->
                        page { c ->
                            renderer.drawHeader(c, spec, W, M, room, p.owner)
                            row.forEach { it(c) }
                            drawStamps(c, stamps, W - 10f, STAMP_TOP)
                            if (i == 0) words(c, p.sub)
                            foot(c, "KidsTracer  •  page ${i + 1} of ${rows.size}")
                        }
                    }
                } else plan.pages.indices.forEach { i ->
                    page { c ->
                        renderer.draw(c, plan, i, room, p.owner)
                        p.sub?.paper?.getOrNull(i)?.forEach { s -> line(c, s.points, s.color.toInt(), s.width) }
                        drawStamps(c, stamps, W - 10f, STAMP_TOP)
                        if (i == 0) p.sub?.let { words(c, it) }
                    }
                }
                // A comment that is too long for the foot of the page gets pages of its own, as many as it needs, so that nothing the teacher wrote is lost.
                val said = p.sub?.let { lines(told(it)) }.orEmpty()
                if (p.sub != null && said.size > FOOT_LINES) commentPages(told(p.sub)).let { all ->
                    all.forEachIndexed { i, part ->
                        page { c ->
                            renderer.drawHeader(c, spec, W, M, room, p.owner)
                            drawStamps(c, stamps, W - 10f, STAMP_TOP)
                            part.forEachIndexed { k, l -> c.drawText(l, M, COMMENT_TOP + k * COMMENT_STEP, green(COMMENT_SIZE)) }
                            foot(c, "KidsTracer  •  the teacher's comment" + if (all.size > 1) ", ${i + 1} of ${all.size}" else "")
                        }
                    }
                }
            }
            file.outputStream().use { doc.writeTo(it) }
        } finally { doc.close() }
        return file
    }

    /** Lets the adult choose the app: mail, WhatsApp, Drive and so on. [to] is filled in where the app takes an address. */
    fun share(ctx: Context, file: File, subject: String, text: String, to: String = "") {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_SUBJECT, subject); putExtra(Intent.EXTRA_TEXT, text)
            if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Share worksheet"))
    }

    /** Deletes the copies that were made for sharing. All of them when a child is removed. */
    fun clear(ctx: Context, olderThanMs: Long = -1L) {
        Papers.clear(File(ctx.cacheDir, DIR), System.currentTimeMillis(), olderThanMs)
    }

    private const val COMMENT_TOP = 120f
    private const val COMMENT_STEP = 17f
    private const val COMMENT_SIZE = 12f
    /** The lines that fit between the top of the page and the line at its foot. */
    internal val COMMENT_LINES = ((H - M - 4f - COMMENT_TOP) / COMMENT_STEP).toInt() + 1

    /** A comment in lines, page by page. Every word is on one of them. */
    internal fun commentPages(comment: String): List<List<String>> = lines(comment, COMMENT_SIZE).chunked(COMMENT_LINES)

    private fun ink(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; strokeWidth = width; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    private fun text(size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF212121.toInt(); textSize = size; if (bold) typeface = Typeface.DEFAULT_BOLD }

    private fun line(c: Canvas, pts: List<Pt>, color: Int, width: Float) {
        if (pts.size < 2) return
        c.drawPath(Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }, ink(color, width))
    }

    private fun foot(c: Canvas, s: String) = c.drawText(s, W / 2f, H - M / 2f, text(9f).apply { textAlign = Paint.Align.CENTER; color = 0xFF616161.toInt() })

    private const val FOOT_LINES = 3

    private fun green(size: Float) = text(size, bold = true).apply { color = 0xFF2E7D32.toInt() }

    /** The mark and what the teacher wrote, or nothing before the work was checked. */
    private fun told(s: Submission): String = if (!s.reviewed) "" else
        listOf(if (s.marked) "Mark: ${s.finalScore}/100" else "", if (s.comment.isNotBlank()) "Teacher: “${s.comment.trim().replace(Regex("\\s+"), " ")}”" else "").filter { it.isNotEmpty() }.joinToString("     ")

    /** [t] in lines that fit the page, broken between words. */
    private fun lines(t: String, size: Float = 9f): List<String> {
        val p = green(size); val out = mutableListOf<String>(); var rest = t
        while (rest.isNotEmpty()) {
            val fits = p.breakText(rest, true, W - 2 * M, null).coerceAtLeast(1)
            val cut = if (fits >= rest.length) rest.length else rest.lastIndexOf(' ', fits).takeIf { it > 0 } ?: fits
            out += rest.take(cut); rest = rest.drop(cut).trim()
        }
        return out
    }

    /** At the foot of the first page. A longer comment starts here and stands in full on pages of its own. */
    private fun words(c: Canvas, s: Submission) {
        val all = lines(told(s))
        val here = if (all.size <= FOOT_LINES) all else all.take(FOOT_LINES - 1) + "… The whole comment is at the end of this work."
        here.forEachIndexed { k, l -> c.drawText(l, M, 790f + k * 11f, green(9f)) }
    }

    /** Work that was traced letter by letter: pages of things to draw. The automatic scores stay out until the teacher has checked the work. */
    private fun traced(sub: Submission, library: GlyphLibrary): List<List<(Canvas) -> Unit>> {
        val pages = mutableListOf(mutableListOf<(Canvas) -> Unit>())
        var y = 104f
        fun room(h: Float) { if (y + h > 776f) { pages += mutableListOf<(Canvas) -> Unit>(); y = 104f } }
        for (item in sub.items) {
            val word = library.shapes(item.item).singleOrNull()?.takeIf { CursiveGlyphs.isWord(item.item) }
            val skipped = item.chars.none { it.completed }
            val boxes = if (skipped) emptyList() else item.chars.map { (word ?: library.glyph(it.ch)) to it }
            val size = if (word != null) minOf(150f, (W - 2 * M) * 100f / glyphSpan(word)) else 96f
            room(18f + if (boxes.isEmpty()) 0f else size)
            val label = CursiveGlyphs.labelled(item.item) + if (skipped) "  —  skipped" else if (sub.reviewed) "  —  ${item.score}/100" else ""
            y.let { at -> pages.last() += { c -> c.drawText(label, M, at + 10f, text(11f, bold = true)) } }
            y += 16f
            var x = M
            boxes.forEach { (g, r) ->
                val w = size * glyphSpan(g) / 100f
                if (x > M && x + w > W - M + 0.5f) { x = M; y += size + 6f; room(size) }
                val bx = x; val by = y
                pages.last() += { c -> box(c, g, r.strokes, bx, by, w, size) }
                x += w + 6f
            }
            if (boxes.isNotEmpty()) y += size
            y += 10f
        }
        return pages
    }

    /** The grey letter with the child's line over it, as on the screen. */
    private fun box(c: Canvas, g: Glyph?, strokes: List<List<Pt>>, x: Float, y: Float, w: Float, h: Float) {
        val edge = glyphEdge(g); val k = h / (100f + 2 * edge)
        val left = x + (w - glyphSpan(g) * k) / 2f + (if (g != null) glyphOffsetX(g) else 0f) * k
        c.save(); c.clipRect(x, y, x + w, y + h)
        c.drawLine(x, y + (66.67f + edge) * k, x + w, y + (66.67f + edge) * k, ink(0xFF1E88E5.toInt(), 0.8f))
        g?.strokes?.forEach { st -> c.drawPath(Path().also { StrokePath.emit(st.segments, AndroidPathSink(it), k, k, left, y + edge * k) }, ink(0xFFD0D0D0.toInt(), 9f * k)) }
        strokes.forEach { s -> line(c, s.map { Pt(left + it.x * k, y + (it.y + edge) * k) }, 0xFF1565C0.toInt(), 3f * k) }
        c.restore()
        c.drawRect(x, y, x + w, y + h, ink(0xFFD0D0D0.toInt(), 0.6f))
    }
}
