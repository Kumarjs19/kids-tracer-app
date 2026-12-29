package com.example.kidstracer.features.worksheet.ui

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.PathSink
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.RowKind
import com.example.kidstracer.features.worksheet.engine.RowPlan
import com.example.kidstracer.features.worksheet.data.PictureCues
import com.example.kidstracer.features.worksheet.engine.Ruling
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetOwner
import com.example.kidstracer.features.worksheet.engine.SheetPlan
import kotlin.math.cos
import kotlin.math.sin

class AndroidPathSink(private val path: Path) : PathSink {
    override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
    override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
    override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        path.cubicTo(x1, y1, x2, y2, x3, y3)
}

/**
 * Draws a [SheetPlan] page onto any android Canvas, in page points (1/72 inch).
 * The same code serves the on-screen preview and the printed/PDF page, so what the
 * parent sees is exactly what comes out of the printer.
 */
class SheetRenderer(private val library: GlyphLibrary) {

    private fun line(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; strokeWidth = width; style = Paint.Style.STROKE
    }

    private val topPaint = line(0xFFE57373.toInt(), 0.8f)
    private val tailPaint = line(0xFFE57373.toInt(), 0.8f)
    private val midPaint = line(0xFF64B5F6.toInt(), 0.8f).apply { pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f) }
    private val basePaint = line(0xFF1E88E5.toInt(), 1.2f)
    private val modelPaint = line(0xFF212121.toInt(), 1.7f).apply {
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val tracePaint = line(0xFFB8B8B8.toInt(), 3.2f).apply {
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = line(0xFF9E9E9E.toInt(), 2.2f).apply { strokeCap = Paint.Cap.ROUND; pathEffect = DashPathEffect(floatArrayOf(0.1f, 4.2f), 0f) }
    private val badgeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF212121.toInt() }
    private val arrowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD32F2F.toInt() }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textSize = 6f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF212121.toInt(); textSize = 18f; typeface = Typeface.DEFAULT_BOLD
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF616161.toInt(); textSize = 9f }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A237E.toInt(); typeface = Typeface.DEFAULT_BOLD }
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f }
    private val fieldPaint = line(0xFF9E9E9E.toInt(), 0.7f)

    /** [titleRoom] is the width left for the title when stamps stand beside it. [owner] fills in the lines for name, class, school and date. */
    fun draw(canvas: Canvas, plan: SheetPlan, pageIndex: Int, titleRoom: Float = plan.pageWidth - 2 * plan.margin, owner: SheetOwner? = null) {
        drawHeader(canvas, plan.spec, plan.pageWidth, plan.margin, titleRoom, owner)
        plan.pages.getOrNull(pageIndex)?.rows?.forEach { drawRow(canvas, plan, it) }
        val footer = "KidsTracer  •  page ${pageIndex + 1} of ${plan.pages.size}"
        smallPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(footer, plan.pageWidth / 2f, plan.pageHeight - plan.margin / 2f, smallPaint)
        smallPaint.textAlign = Paint.Align.LEFT
    }

    /** The title, and under it name, date, class and school. The header keeps its height, so that writing saved earlier still fits its page. */
    fun drawHeader(canvas: Canvas, spec: AssignmentSpec, pageWidth: Float, m: Float, room: Float, owner: SheetOwner?) {
        // A long title gets smaller, and only then shorter.
        titlePaint.textSize = 18f
        titlePaint.measureText(spec.title).let { if (it > room) titlePaint.textSize = maxOf(9f, 17.8f * room / it) }
        val fits = titlePaint.breakText(spec.title, true, room, null)
        val title = if (fits >= spec.title.length) spec.title else spec.title.take((fits - 1).coerceAtLeast(1)) + "…"
        canvas.drawText(title, m, m + 10f, titlePaint)
        val right = pageWidth - m; val middle = m + (right - m) * 0.62f
        if (spec.showNameLine) {
            field(canvas, "Name", owner?.name.orEmpty(), m, middle - 12f, m + 28f)
            field(canvas, "Date", owner?.date.orEmpty(), middle, right, m + 28f)
            field(canvas, "Class", owner?.grade.orEmpty(), m, m + 150f, m + 43f)
            field(canvas, "School", owner?.school.orEmpty(), m + 162f, right, m + 43f)
        } else if (owner != null) canvas.drawText(listOf(owner.name, owner.grade, owner.school, owner.date).filter { it.isNotBlank() }.joinToString("  ·  "), m, m + 24f, smallPaint)
    }

    /** A label, and a line with what is known on it. */
    private fun field(canvas: Canvas, label: String, value: String, left: Float, right: Float, y: Float) {
        val from = left + 34f
        canvas.drawText(label, left, y, smallPaint)
        canvas.drawLine(from, y + 2.5f, right, y + 2.5f, fieldPaint)
        valuePaint.textSize = 11f
        valuePaint.measureText(value).let { if (it > right - from - 4f) valuePaint.textSize = 11f * (right - from - 4f) / it }
        canvas.drawText(value, from + 3f, y, valuePaint)
    }

    private fun drawRow(canvas: Canvas, plan: SheetPlan, row: RowPlan) {
        val mt = library.metrics
        val s = row.scale
        val left = plan.margin
        val right = plan.pageWidth - plan.margin
        fun y(u: Float) = row.top + (u - mt.top) * s

        val rl = plan.spec.ruling
        if (rl.grid) {
            // Squares between the top and base lines.
            val cell = (mt.baseline - mt.top) / 4f * s
            var gx = left
            while (gx <= right + 0.5f) { canvas.drawLine(gx, y(mt.top), gx, y(mt.baseline), midPaint); gx += cell }
            for (k in 1..3) canvas.drawLine(left, y(mt.top) + k * cell, right, y(mt.top) + k * cell, midPaint)
        }
        if (rl.top) canvas.drawLine(left, y(mt.top), right, y(mt.top), topPaint)
        if (rl.mid) canvas.drawLine(left, y(mt.mid), right, y(mt.mid), midPaint)
        if (rl.base) canvas.drawLine(left, y(mt.baseline), right, y(mt.baseline), basePaint)
        if (rl.descender) canvas.drawLine(left, y(mt.descender), right, y(mt.descender), tailPaint)
        row.caption?.let { cap ->
            var cx = left
            val pic = if (cap.length > 6 && cap.startsWith("${cap[0]} for ")) PictureCues.emoji(cap[0]) else null
            if (pic != null && EmojiSupport.canDraw(pic)) {
                canvas.drawText(pic, cx, row.top - 8f, emojiPaint)
                cx += 20f
            }
            canvas.drawText(cap, cx, row.top - 9f, smallPaint)
        }

        for (cell in row.cells) {
            var x = cell.x
            for (g in library.shapes(cell.text)) {
                drawGlyph(canvas, g, x, row, if (row.kind == RowKind.MODEL && cell.model) 2 else 1, plan.spec.dotted)
                x += g.advance * s
            }
        }
    }

    /** mode 2 = model (numbered, with arrows), 1 = grey trace. */
    private fun drawGlyph(canvas: Canvas, g: Glyph, x: Float, row: RowPlan, mode: Int, dotted: Boolean) {
        val s = row.scale
        val ox = x + g.originX * s
        val oy = row.top - library.metrics.top * s
        val paint = if (mode == 2) modelPaint else if (dotted) dotPaint else tracePaint
        for (st in g.strokes) {
            val path = Path()
            StrokePath.emit(st.segments, AndroidPathSink(path), s, s, ox, oy)
            canvas.drawPath(path, paint)
        }
        if (mode != 2) return
        for (st in g.strokes) {
            // Arrow head at the stroke end, pointing along the end tangent.
            val ex = ox + st.end.x * s
            val ey = oy + st.end.y * s
            val a = Math.toRadians(st.arrowAngleDeg.toDouble())
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            val tri = Path().apply {
                moveTo(ex + dx * 4f, ey + dy * 4f)
                lineTo(ex - dx * 2f - dy * 3f, ey - dy * 2f + dx * 3f)
                lineTo(ex - dx * 2f + dy * 3f, ey - dy * 2f - dx * 3f)
                close()
            }
            canvas.drawPath(tri, arrowFill)
        }
        for (st in g.strokes) {
            val bx = ox + st.start.x * s
            val by = oy + st.start.y * s
            canvas.drawCircle(bx, by, 4f, badgeFill)
            canvas.drawText(st.order.toString(), bx, by + 2.2f, badgeText)
        }
    }
}
