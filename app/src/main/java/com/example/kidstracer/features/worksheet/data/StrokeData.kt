package com.example.kidstracer.features.worksheet.data

import org.json.JSONObject

class Stroke(
    val order: Int,
    val segments: List<Segment>,
    val start: Pt,
    val end: Pt,
    val arrowAngleDeg: Float,
) {
    /** Dense polyline, computed once. */
    val polyline: List<Pt> by lazy { StrokePath.flatten(segments) }
}

class Glyph(
    val id: String,
    val ch: Char,
    val category: String,
    val heightClass: String,
    val wordCue: String,
    val strokes: List<Stroke>,
) {
    private val xs: Pair<Float, Float> by lazy {
        val all = strokes.flatMap { it.polyline }
        // Only the space between two words has no strokes.
        if (all.isEmpty()) 0f to SignGlyphs.SPACE else all.minOf { it.x } to all.maxOf { it.x }
    }

    /** The highest and lowest point of the ink. A joined word can reach above 0, and tails go below 100. */
    val minY: Float by lazy { if (strokes.isEmpty()) 0f else strokes.minOf { s -> s.polyline.minOf { it.y } } }
    val maxY: Float by lazy { if (strokes.isEmpty()) 0f else strokes.maxOf { s -> s.polyline.maxOf { it.y } } }

    /** Ink extent along x in stroke units. */
    val minX: Float get() = xs.first
    val maxX: Float get() = xs.second

    /** Horizontal room a glyph needs when set in a word (ink + side bearings). */
    val advance: Float get() = (maxX - minX) + 2 * SIDE_BEARING

    /** Offset that moves the ink's left edge to [SIDE_BEARING]. */
    val originX: Float get() = SIDE_BEARING - minX

    companion object {
        const val SIDE_BEARING = 8f
    }
}

/** Lines of the four-line ruling in stroke units. */
data class Metrics(val top: Float, val mid: Float, val baseline: Float, val descender: Float)

interface GlyphLibrary {
    val metrics: Metrics
    fun glyph(ch: Char): Glyph?
    fun cueFor(ch: Char): String?

    /** What is drawn and traced for [text], one after the other: its letters, or one shape for a joined cursive word. */
    fun shapes(text: String): List<Glyph> = text.mapNotNull { glyph(it) }

    /** Name shown to a child for this item, e.g. "A", or "Circle" for a pattern. */
    fun label(ch: Char): String = ch.toString()

    /** The ordinary letter behind a special glyph (a cursive "A" -> 'A'); other characters stay as they are. */
    fun plain(ch: Char): Char = ch
}

/** Parses kidstracer_stroke_data.json (schema 1.x). Latin glyphs only for now. */
class StrokeLibrary private constructor(
    override val metrics: Metrics,
    private val byChar: Map<Char, Glyph>,
    val schemaVersion: String,
) : GlyphLibrary {

    override fun glyph(ch: Char): Glyph? = byChar[ch]
    override fun cueFor(ch: Char): String? = byChar[ch.uppercaseChar()]?.wordCue?.takeIf { it.isNotBlank() }
    val size: Int get() = byChar.size
    val chars: Set<Char> get() = byChar.keys

    companion object {
        fun parse(json: String): StrokeLibrary {
            val root = JSONObject(json)
            val cs = root.getJSONObject("coordinate_system")
            val metrics = Metrics(
                cs.getDouble("top_ascender_y").toFloat(),
                cs.getDouble("mid_x_height_y").toFloat(),
                cs.getDouble("baseline_y").toFloat(),
                cs.getDouble("descender_y").toFloat(),
            )
            val glyphs = root.getJSONArray("glyphs")
            val map = LinkedHashMap<Char, Glyph>()
            for (gi in 0 until glyphs.length()) {
                val g = glyphs.getJSONObject(gi)
                val chStr = g.getString("char")
                if (chStr.length != 1) continue
                val strokes = ArrayList<Stroke>()
                val sa = g.getJSONArray("strokes")
                for (si in 0 until sa.length()) {
                    val s = sa.getJSONObject(si)
                    val st = s.getJSONArray("start")
                    val en = s.getJSONArray("end")
                    strokes += Stroke(
                        order = s.getInt("order"),
                        segments = StrokePath.parse(s.getString("path")),
                        start = Pt(st.getDouble(0).toFloat(), st.getDouble(1).toFloat()),
                        end = Pt(en.getDouble(0).toFloat(), en.getDouble(1).toFloat()),
                        arrowAngleDeg = s.getDouble("arrow_angle_deg").toFloat(),
                    )
                }
                strokes.sortBy { it.order }
                map[chStr[0]] = Glyph(
                    id = g.getString("id"),
                    ch = chStr[0],
                    category = g.optString("category"),
                    heightClass = g.optString("height_class"),
                    wordCue = g.optString("word_cue"),
                    strokes = strokes,
                )
            }
            return StrokeLibrary(metrics, map, root.optString("schema_version"))
        }
    }
}
