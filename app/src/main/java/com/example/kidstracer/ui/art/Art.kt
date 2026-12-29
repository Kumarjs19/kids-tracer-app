package com.example.kidstracer.ui.art

import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.Segment
import com.example.kidstracer.features.worksheet.data.StrokePath
import kotlin.math.cos
import kotlin.math.sin

/** One flat shape of a picture: filled, or a line when [width] is set. Colours are 0xRRGGBB. */
data class Mark(val path: List<Segment>, val color: Int, val width: Float = 0f)

/**
 * The app's own drawings, as shapes instead of image files: they stay sharp at any size, weigh nothing,
 * look the same on every phone (emoji do not) and parts of them can move.
 */
internal class Drawing {
    val marks = ArrayList<Mark>()

    fun path(d: String, color: Int, width: Float = 0f) { marks += Mark(StrokePath.parse(d), color, width) }

    /** [turn] degrees clockwise around the middle, or around [pivot]. */
    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, color: Int, turn: Float = 0f, pivot: Pt = Pt(cx, cy)) {
        val a = Math.toRadians(turn.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        fun p(x: Float, y: Float): Pt {
            val dx = cx + x * rx - pivot.x; val dy = cy + y * ry - pivot.y
            return Pt(pivot.x + dx * c - dy * s, pivot.y + dx * s + dy * c)
        }
        marks += Mark(
            listOf(
                Segment.MoveTo(p(1f, 0f)),
                Segment.CubicTo(p(1f, K), p(K, 1f), p(0f, 1f)), Segment.CubicTo(p(-K, 1f), p(-1f, K), p(-1f, 0f)),
                Segment.CubicTo(p(-1f, -K), p(-K, -1f), p(0f, -1f)), Segment.CubicTo(p(K, -1f), p(1f, -K), p(1f, 0f)),
            ),
            color,
        )
    }

    private companion object { const val K = 0.5523f }
}

/** Tutu the owl, on a square of 100 by 100. */
object Owl {
    enum class Mood { HAPPY, THINK, CHEER }

    private const val BODY = 0x5B7FA6
    private const val WING = 0x43648A
    private const val CREAM = 0xFFEBCB
    private const val FEATHER = 0xE9C48F
    private const val FACE = 0xFFF8EC
    private const val DARK = 0x2B3850
    private const val BEAK = 0xF59331
    private const val SCARF = 0xFF7B5A
    private const val SCARF_DARK = 0xE05F40
    private const val WHITE = 0xFFFFFF

    /** [blink] closes the eyes and [wings] lifts the wings, both from 0 to 1. */
    fun draw(mood: Mood, blink: Float = 0f, wings: Float = if (mood == Mood.CHEER) 1f else 0f): List<Mark> = Drawing().apply {
        // Feet and tail behind the body.
        for (x in listOf(40f, 60f)) for (t in -1..1) oval(x + t * 4f, 94f, 2.6f, 4.4f, BEAK, t * -24f)
        val lift = wings.coerceIn(0f, 1f) * 128f
        val chin = mood == Mood.THINK
        // A raised wing goes behind the head, a resting one lies on the body.
        fun wing(left: Boolean) {
            val s = if (left) -1f else 1f
            val turn = if (chin && !left) 0f else s * (-14f - lift)
            oval(50f + s * 30f, 68f, 9.5f, 20f, WING, turn, Pt(50f + s * 27f, 52f))
        }
        if (lift > 60f) { wing(true); wing(false) }
        path("M 22 30 C 19 18 19 11 22 5 C 28 11 36 14 43 15 L 57 15 C 64 14 72 11 78 5 C 81 11 81 18 78 30 C 84 42 86 56 84 68 C 81 86 67 93 50 93 C 33 93 19 86 16 68 C 14 56 16 42 22 30", BODY)
        oval(50f, 72f, 22f, 19.5f, CREAM)
        for ((x, y) in listOf(41f to 72f, 50f to 72f, 59f to 72f, 45.5f to 80f, 54.5f to 80f)) path("M ${x - 3.2f} $y Q $x ${y + 4.5f} ${x + 3.2f} $y", FEATHER, 1.7f)
        if (lift <= 60f) { wing(true); if (!chin) wing(false) }
        // Face.
        oval(36f, 36f, 16.5f, 16.5f, FACE); oval(64f, 36f, 16.5f, 16.5f, FACE)
        val open = 1f - blink.coerceIn(0f, 1f)
        val (lookX, lookY) = if (chin) 3.4f to -4f else 1.2f to 0.8f
        for (x in listOf(36f, 64f)) {
            val inward = if (x < 50f) 1f else -1f
            when {
                mood == Mood.CHEER -> path("M ${x - 7.5f} 39 Q $x 27 ${x + 7.5f} 39", DARK, 3.4f)
                open < 0.15f -> path("M ${x - 7.5f} 37 Q $x 41 ${x + 7.5f} 37", DARK, 3f)
                else -> {
                    val px = x + if (chin) lookX else inward * lookX; val py = 36f + lookY
                    oval(px, py, 8.6f, 9.6f * open, DARK)
                    oval(px + 2.8f, py - 3.4f * open, 2.9f, 3.1f * open, WHITE)
                    oval(px - 2.6f, py + 3.6f * open, 1.4f, 1.4f * open, WHITE)
                }
            }
        }
        if (chin) { path("M 27 17.5 Q 34 13.5 42 17", WING, 2.8f); path("M 57 13 Q 66 9 73 13.5", WING, 2.8f) }
        // Rosy cheeks.
        oval(25.5f, 49f, 4.4f, 2.8f, 0xFFB7A0); oval(74.5f, 49f, 4.4f, 2.8f, 0xFFB7A0)
        if (mood == Mood.CHEER) {
            path("M 43 44 Q 50 40 57 44 Q 55 57 50 57.5 Q 45 57 43 44", 0xC4472E)
            path("M 42.5 44.5 Q 50 38 57.5 44.5 Q 50 49.5 42.5 44.5", BEAK)
        } else path("M 44 42.5 Q 50 39 56 42.5 Q 54 51 50 54 Q 46 51 44 42.5", BEAK)
        // A scarf, so nobody takes Tutu for somebody else's bird.
        path("M 24 56 Q 50 68 76 56 Q 78 60 75.5 63.5 Q 50 75 24.5 63.5 Q 22 60 24 56", SCARF)
        path("M 62 64 Q 67 72 65 81 L 74 79 Q 76 70 70 62 Q 66 62 62 64", SCARF_DARK)
        if (chin) oval(66f, 65f, 8.5f, 18f, WING, 52f)
    }.marks
}

/** Painted landscapes, 100 wide and 60 high. The lower third is ground, so somebody can stand there. */
object Scenery {
    enum class Place(val sky: Int, val far: Int, val hill: Int, val ground: Int) {
        HOME(0xCDEBFA, 0xB6DDB0, 0x93CB8B, 0x74B56C),
        READING(0xFFF0C2, 0xF3D58A, 0xBFD98A, 0x93C06A),
        MATHS(0xD9F3E4, 0xABDDBE, 0x86CB97, 0x62AF7A),
        SCIENCE(0x33456F, 0x475C8C, 0x5673A3, 0x6C8DBB),
    }

    fun draw(place: Place): List<Mark> = Drawing().apply {
        path("M 0 0 L 100 0 L 100 60 L 0 60 L 0 0", place.sky)
        if (place == Place.SCIENCE) {
            for ((x, y, r) in listOf(Triple(8f, 9f, .7f), Triple(19f, 20f, .5f), Triple(30f, 7f, .8f), Triple(46f, 14f, .5f), Triple(57f, 5f, .7f), Triple(70f, 20f, .6f), Triple(94f, 26f, .7f), Triple(40f, 24f, .5f), Triple(5f, 29f, .5f))) oval(x, y, r, r, 0xFFF3C4)
            oval(83f, 13f, 7f, 7f, 0xF6B26B); path("M 77.6 14.6 Q 82 11.4 87.6 10", 0xE39548, 1.5f)
            path("M 72.5 18.5 C 76 21 92 14 93.5 8.5", 0xFFE3B8, 1.3f)
        } else {
            oval(86f, 11f, 9f, 9f, 0xFFF3C9); oval(86f, 11f, 6.3f, 6.3f, 0xFFD84D)
        }
        path("M 0 40 C 12 26 26 26 40 36 C 54 24 74 22 100 36 L 100 60 L 0 60 L 0 40", place.far)
        path("M 0 46 C 20 34 38 38 54 45 C 70 37 86 36 100 44 L 100 60 L 0 60 L 0 46", place.hill)
        when (place) {
            Place.HOME -> { tree(12f, 45f, 1f); tree(21f, 47f, .7f); house(84f, 47f) }
            Place.READING -> { tree(88f, 46f, 1.1f); books(14f, 48.5f) }
            Place.MATHS -> { blocks(80f, 48.5f); tree(12f, 46f, .9f) }
            Place.SCIENCE -> { rocket(14f, 47f); tree(90f, 47f, .8f, 0x3F7F78, 0x4E978D) }
        }
        path("M 0 52 C 26 45 62 47 100 52 L 100 60 L 0 60 L 0 52", place.ground)
        val petals = listOf(0xFFFFFF, 0xFFD84D, 0xFF9AA8)
        listOf(7f to 55.5f, 29f to 53f, 70f to 54f, 93f to 56f).forEachIndexed { i, (x, y) ->
            for (k in 0..4) { val a = Math.toRadians(72.0 * k); oval(x + 1.05f * cos(a).toFloat(), y + 1.05f * sin(a).toFloat(), .75f, .75f, petals[i % 3]) }
            oval(x, y, .65f, .65f, 0xF59331)
        }
    }.marks

    /** On their own, so that they can drift. */
    fun clouds(place: Place): List<Mark> = if (place == Place.SCIENCE) emptyList() else Drawing().apply { cloud(20f, 12f, 1f); cloud(55f, 8f, .75f) }.marks

    /** A butterfly around the point 0, 0. [open] is how far its wings are open, from 0 to 1. */
    fun butterfly(open: Float): List<Mark> = Drawing().apply {
        val w = .25f + .75f * open.coerceIn(0f, 1f)
        for (s in listOf(-1f, 1f)) { oval(s * 1.7f * w, -1f, 1.7f * w, 1.7f, 0xFF9570, s * 20f); oval(s * 1.3f * w, 1.1f, 1.2f * w, 1.2f, 0xFFD84D); oval(s * 1.8f * w, -1.1f, .6f * w, .6f, 0xFFF3C9) }
        path("M 0 -1.8 L 0 1.8", 0x35445D, .6f)
    }.marks

    private fun Drawing.cloud(x: Float, y: Float, s: Float) {
        oval(x - 5 * s, y + 1 * s, 4 * s, 2.6f * s, 0xFFFFFF); oval(x, y - 1 * s, 5 * s, 4 * s, 0xFFFFFF); oval(x + 5.5f * s, y + .8f * s, 4.4f * s, 2.8f * s, 0xFFFFFF)
    }

    private fun Drawing.tree(x: Float, y: Float, s: Float, dark: Int = 0x4F9A5B, light: Int = 0x66B26F) {
        path("M ${x - 1.1f * s} $y L ${x - .7f * s} ${y - 8 * s} L ${x + .7f * s} ${y - 8 * s} L ${x + 1.1f * s} $y", 0x9A6B45)
        oval(x, y - 12 * s, 6 * s, 6.6f * s, dark); oval(x - 1.4f * s, y - 13.4f * s, 4 * s, 4.4f * s, light)
    }

    private fun Drawing.box(x: Float, y: Float, w: Float, h: Float, color: Int) = path("M $x $y L ${x + w} $y L ${x + w} ${y + h} L $x ${y + h} L $x $y", color)

    private fun Drawing.house(x: Float, y: Float) {
        box(x - 6, y - 9, 12f, 9f, 0xFFF8EC); path("M ${x - 8} ${y - 8.5f} L $x ${y - 15.5f} L ${x + 8} ${y - 8.5f} L ${x - 8} ${y - 8.5f}", 0xFF7B5A)
        box(x - 1.6f, y - 5.4f, 3.2f, 5.4f, 0x9A6B45); box(x + 2.7f, y - 6.4f, 2.4f, 2.4f, 0x8CC8F0); box(x - 5.1f, y - 6.4f, 2.4f, 2.4f, 0x8CC8F0)
    }

    private fun Drawing.books(x: Float, y: Float) {
        box(x - 8, y - 3.2f, 16f, 3.2f, 0xFF7B5A); box(x - 6.5f, y - 6.2f, 14f, 3f, 0x5B7FA6); box(x - 7.5f, y - 9f, 13f, 2.8f, 0x8FD18F)
        path("M $x ${y - 9.6f} Q ${x - 4} ${y - 13} ${x - 8} ${y - 11.4f} L ${x - 8} ${y - 17} Q ${x - 4} ${y - 18.6f} $x ${y - 15.4f} Q ${x + 4} ${y - 18.6f} ${x + 8} ${y - 17} L ${x + 8} ${y - 11.4f} Q ${x + 4} ${y - 13} $x ${y - 9.6f}", 0xFFFFFF)
        path("M $x ${y - 9.8f} L $x ${y - 15.4f}", 0xC9B79A, .5f)
        for (k in 0..1) { path("M ${x - 6} ${y - 14.6f + 1.7f * k} Q ${x - 4} ${y - 15.6f + 1.7f * k} ${x - 2} ${y - 14.2f + 1.7f * k}", 0xC9B79A, .5f); path("M ${x + 6} ${y - 14.6f + 1.7f * k} Q ${x + 4} ${y - 15.6f + 1.7f * k} ${x + 2} ${y - 14.2f + 1.7f * k}", 0xC9B79A, .5f) }
    }

    /** Three, two, one: a staircase to count. */
    private fun Drawing.blocks(x: Float, y: Float) {
        val colors = listOf(0xFF9570, 0xFFD84D, 0x8CC8F0)
        for (row in 0..2) for (k in 0 until 3 - row) { val bx = x - 9 + 6 * k + 3 * row; val by = y - 6 * (row + 1); box(bx, by, 5.7f, 5.7f, colors[(row + k) % 3]); box(bx + .9f, by + .9f, 3.9f, .8f, 0xFFF8EC) }
    }

    private fun Drawing.rocket(x: Float, y: Float) {
        path("M ${x - 3.6f} ${y - 7} L ${x - 7} ${y - 1} L ${x - 3} ${y - 2.6f}", 0xFF7B5A); path("M ${x + 3.6f} ${y - 7} L ${x + 7} ${y - 1} L ${x + 3} ${y - 2.6f}", 0xFF7B5A)
        path("M $x ${y - 21} C ${x + 6} ${y - 15} ${x + 5} ${y - 7} ${x + 3} ${y - 2} L ${x - 3} ${y - 2} C ${x - 5} ${y - 7} ${x - 6} ${y - 15} $x ${y - 21}", 0xFFF8EC)
        path("M $x ${y - 21} C ${x + 2.6f} ${y - 18.4f} ${x + 3.8f} ${y - 16.4f} ${x + 4.2f} ${y - 14.4f} L ${x - 4.2f} ${y - 14.4f} C ${x - 3.8f} ${y - 16.4f} ${x - 2.6f} ${y - 18.4f} $x ${y - 21}", 0xFF7B5A)
        oval(x, y - 10, 2.4f, 2.4f, 0x43648A); oval(x, y - 10, 1.6f, 1.6f, 0x8CC8F0)
    }
}
