package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.PatternGlyphs

import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import kotlin.math.floor
import kotlin.math.min

/** One word/letter placed on a row; [x] is the left edge in page points. */
data class CellPlan(val x: Float, val text: String, val model: Boolean)

data class RowPlan(
    val kind: RowKind,
    val top: Float,
    val height: Float,
    /** Points per stroke unit for this sheet. */
    val scale: Float,
    val cells: List<CellPlan>,
    /** Small caption printed at the left of a model row, e.g. "A for Apple". */
    val caption: String?,
)

/** Who a sheet belongs to, for the lines at its top. What is empty stays a line to write on. */
data class SheetOwner(val name: String = "", val grade: String = "", val school: String = "", val date: String = "")

data class PagePlan(val rows: List<RowPlan>)

data class SheetPlan(
    val spec: AssignmentSpec,
    val items: List<String>,
    val warnings: List<String>,
    val pageWidth: Float,
    val pageHeight: Float,
    val margin: Float,
    val headerHeight: Float,
    val scale: Float,
    val pages: List<PagePlan>,
)

/**
 * Pure layout: decides which rows go on which page and where each word sits.
 * No Android classes, so it is unit-tested on the JVM. [SheetRenderer] only draws the result.
 */
class SheetPlanner(private val library: GlyphLibrary) {

    fun plan(
        spec: AssignmentSpec,
        pageWidth: Float = A4_W,
        pageHeight: Float = A4_H,
    ): SheetPlan {
        val parsed = AssignmentParser.parse(spec.input, spec.caseMode)
        val items = parsed.items.filter { item -> item.all { library.glyph(it) != null } }
        val warnings = parsed.warnings.toMutableList()
        val margin = 36f
        val header = if (spec.showNameLine) 64f else 44f
        val usableW = pageWidth - 2 * margin
        val usableH = pageHeight - 2 * margin - header - FOOTER

        val gap = 14f
        val widest = items.maxOfOrNull { advanceOf(it) } ?: 1f
        // Every row on the sheet shares one scale so lines and letters look consistent.
        val scale = min(DEFAULT_SCALE, usableW / widest).coerceAtLeast(MIN_SCALE)
        if (widest * scale > usableW + 0.5f) {
            warnings += "A word is too wide to fit one line at a readable size."
        }
        val rowH = (library.metrics.descender - library.metrics.top) * scale
        val rowGap = 6f
        val itemGap = 24f

        val rowKinds = buildList {
            add(RowKind.MODEL)
            repeat(spec.traceRows.coerceIn(0, 8)) { add(RowKind.TRACE) }
            repeat(spec.blankRows.coerceIn(0, 8)) { add(RowKind.BLANK) }
        }
        val itemH = rowKinds.size * rowH + (rowKinds.size - 1) * rowGap

        val pages = ArrayList<PagePlan>()
        var rows = ArrayList<RowPlan>()
        var y = 0f
        fun newPage() {
            if (rows.isNotEmpty()) pages += PagePlan(rows)
            rows = ArrayList()
            y = 0f
        }

        for (item in items) {
            // Keep one item's rows together on a page whenever they fit on one.
            if (y > 0f && y + itemH > usableH) newPage()
            val adv = advanceOf(item) * scale
            val perRow = floor((usableW + gap) / (adv + gap)).toInt().coerceAtLeast(1)
            for (kind in rowKinds) {
                if (y > 0f && y + rowH > usableH) newPage()
                val top = margin + header + y
                val cells = when (kind) {
                    RowKind.BLANK -> emptyList()
                    RowKind.MODEL -> (0 until perRow).map { CellPlan(margin + it * (adv + gap), item, model = it == 0) }
                    RowKind.TRACE -> (0 until perRow).map { CellPlan(margin + it * (adv + gap), item, model = false) }
                }
                rows += RowPlan(
                    kind = kind,
                    top = top,
                    height = rowH,
                    scale = scale,
                    cells = cells,
                    caption = if (kind == RowKind.MODEL && spec.showWordCue) captionFor(item) else null,
                )
                y += rowH + rowGap
            }
            y += itemGap - rowGap
        }
        newPage()
        if (pages.isEmpty()) pages += PagePlan(emptyList())
        return SheetPlan(spec, items, warnings, pageWidth, pageHeight, margin, header, scale, pages)
    }

    /** "A for Apple" for a single letter, the printed word above a cursive one; nothing for other words and numbers. */
    private fun captionFor(item: String): String? {
        val first = item.firstOrNull() ?: return null
        if (CursiveGlyphs.isWord(item)) return CursiveGlyphs.readable(item)
        PatternGlyphs.labelFor(first)?.let { return "Trace: $it" }
        val letter = library.plain(first)
        val isLetterItem = item.length == 1 || CursiveGlyphs.isPair(item) || (item.length == 2 && item[0].uppercaseChar() == item[1].uppercaseChar())
        if (!isLetterItem || !letter.isLetter()) return null
        val cue = library.cueFor(first) ?: return null
        return "${letter.uppercaseChar()} for $cue"
    }

    fun advanceOf(text: String): Float = library.shapes(text).sumOf { it.advance.toDouble() }.toFloat()

    companion object {
        const val A4_W = 595f
        const val A4_H = 842f
        const val FOOTER = 20f
        const val DEFAULT_SCALE = 0.42f
        const val MIN_SCALE = 0.25f
    }
}
