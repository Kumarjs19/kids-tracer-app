package com.example.kidstracer.ui.art

import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.Segment
import com.example.kidstracer.features.worksheet.data.StrokePath
import kotlin.math.cos
import kotlin.math.sin

/**
 * One shape of a picture: filled, or a line when [width] is set. Colours are 0xRRGGBB. With [low] the colour changes from
 * [color] at the top to [low] at the bottom, and [alpha] lets what is behind shine through: mist, glow and shadow.
 */
data class Mark(val path: List<Segment>, val color: Int, val width: Float = 0f, val low: Int = -1, val alpha: Float = 1f)

/**
 * The app's own drawings, as shapes instead of image files: they stay sharp at any size, weigh nothing,
 * look the same on every phone (emoji do not) and parts of them can move.
 */
internal class Drawing {
    val marks = ArrayList<Mark>()

    fun path(d: String, color: Int, width: Float = 0f, low: Int = -1, alpha: Float = 1f) { marks += Mark(StrokePath.parse(d), color, width, low, alpha) }

    /** Lets the last [n] shapes shine through. */
    fun fade(alpha: Float, n: Int = 1) { for (i in marks.size - n until marks.size) marks[i] = marks[i].copy(alpha = alpha) }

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
    enum class Mood {
        HAPPY, THINK, CHEER, SLEEPY, PROUD, SURPRISED,
        /** Not right yet: a kind "oops", never sad or cross, so that nobody is afraid to try again. */
        OOPS,
    }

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
        val chin = mood == Mood.THINK; val oops = mood == Mood.OOPS
        // A raised wing goes behind the head, a resting one lies on the body.
        fun wing(left: Boolean) {
            val s = if (left) -1f else 1f
            val turn = if ((chin || oops) && !left) 0f else s * (-14f - lift)
            oval(50f + s * 30f, 68f, 9.5f, 20f, WING, turn, Pt(50f + s * 27f, 52f))
        }
        if (lift > 60f) { wing(true); wing(false) }
        path("M 22 30 C 19 18 19 11 22 5 C 28 11 36 14 43 15 L 57 15 C 64 14 72 11 78 5 C 81 11 81 18 78 30 C 84 42 86 56 84 68 C 81 86 67 93 50 93 C 33 93 19 86 16 68 C 14 56 16 42 22 30", BODY)
        oval(50f, 72f, 22f, 19.5f, CREAM)
        for ((x, y) in listOf(41f to 72f, 50f to 72f, 59f to 72f, 45.5f to 80f, 54.5f to 80f)) path("M ${x - 3.2f} $y Q $x ${y + 4.5f} ${x + 3.2f} $y", FEATHER, 1.7f)
        if (lift <= 60f) { wing(true); if (!chin && !oops) wing(false) }
        // Face.
        oval(36f, 36f, 16.5f, 16.5f, FACE); oval(64f, 36f, 16.5f, 16.5f, FACE)
        val open = 1f - blink.coerceIn(0f, 1f)
        val (lookX, lookY) = if (chin) 3.4f to -4f else 1.2f to 0.8f
        for (x in listOf(36f, 64f)) {
            val inward = if (x < 50f) 1f else -1f
            when {
                mood == Mood.CHEER || mood == Mood.PROUD -> path("M ${x - 7.5f} 39 Q $x 27 ${x + 7.5f} 39", DARK, 3.4f)
                // Big eyes that look down to the answers, for another try.
                oops && open >= 0.15f -> { val px = x + 1.4f; oval(px, 38f, 9.4f, 10.2f * open, DARK); oval(px + 3f, 34f, 3.4f, 3.6f * open, WHITE); oval(px - 2.8f, 42f, 1.7f, 1.7f * open, WHITE) }
                mood == Mood.SURPRISED -> { oval(x, 35f, 10.4f, 11.4f, DARK); oval(x + 3f, 31f, 4f, 4.2f, WHITE); oval(x - 3.4f, 40f, 1.8f, 1.8f, WHITE) }
                mood == Mood.SLEEPY || open < 0.15f -> path("M ${x - 7.5f} 37 Q $x 41 ${x + 7.5f} 37", DARK, 3f)
                else -> {
                    val px = x + if (chin) lookX else inward * lookX; val py = 36f + lookY
                    oval(px, py, 8.6f, 9.6f * open, DARK)
                    oval(px + 2.8f, py - 3.4f * open, 2.9f, 3.1f * open, WHITE)
                    oval(px - 2.6f, py + 3.6f * open, 1.4f, 1.4f * open, WHITE)
                }
            }
        }
        if (mood == Mood.SURPRISED) { path("M 28 15 Q 35 10 43 14", WING, 2.8f); path("M 57 14 Q 65 10 72 15", WING, 2.8f) }
        if (mood == Mood.SLEEPY) for ((x, y, s) in listOf(Triple(80f, 24f, 5f), Triple(88f, 13f, 6.5f))) path("M ${x - s / 2} ${y - s / 2} L ${x + s / 2} ${y - s / 2} L ${x - s / 2} ${y + s / 2} L ${x + s / 2} ${y + s / 2}", 0xDCE6F7, 1.8f)
        if (chin) { path("M 27 17.5 Q 34 13.5 42 17", WING, 2.8f); path("M 57 13 Q 66 9 73 13.5", WING, 2.8f) }
        // Brows that go up in the middle.
        if (oops) { path("M 27 19.5 Q 34 17 42 12.5", WING, 3f); path("M 58 12.5 Q 66 17 73 19.5", WING, 3f) }
        // Rosy cheeks.
        oval(25.5f, 49f, 4.4f, 2.8f, 0xFFB7A0); oval(74.5f, 49f, 4.4f, 2.8f, 0xFFB7A0)
        if (mood == Mood.CHEER) {
            path("M 43 44 Q 50 40 57 44 Q 55 57 50 57.5 Q 45 57 43 44", 0xC4472E)
            path("M 42.5 44.5 Q 50 38 57.5 44.5 Q 50 49.5 42.5 44.5", BEAK)
        } else if (oops) {
            path("M 45 43 Q 50 40 55 43 Q 53.5 48.5 50 50 Q 46.5 48.5 45 43", BEAK)
            path("M 43.5 54 Q 46.5 51.4 50 53.6 Q 53.5 55.8 56.5 53", DARK, 1.9f)
        } else path("M 44 42.5 Q 50 39 56 42.5 Q 54 51 50 54 Q 46 51 44 42.5", BEAK)
        // A scarf, so nobody takes Tutu for somebody else's bird.
        path("M 24 56 Q 50 68 76 56 Q 78 60 75.5 63.5 Q 50 75 24.5 63.5 Q 22 60 24 56", SCARF)
        path("M 62 64 Q 67 72 65 81 L 74 79 Q 76 70 70 62 Q 66 62 62 64", SCARF_DARK)
        if (chin) oval(66f, 65f, 8.5f, 18f, WING, 52f)
        // It scratches its head.
        if (oops) { oval(83f, 37f, 8.5f, 21f, WING, 8f); path("M 90 14 Q 94 11 96 7", WING, 2f); path("M 92 20 Q 96 19 99 16", WING, 2f) }
        // Stars fly when it cheers.
        if (mood == Mood.CHEER && wings > .7f) for ((x, y, r) in listOf(Triple(7f, 12f, 6f), Triple(93f, 12f, 6f), Triple(50f, 5f, 5f), Triple(5f, 66f, 4f), Triple(95f, 66f, 4f)))
            path((0..8).joinToString(" L ", "M ") { i -> val a = Math.toRadians(45.0 * i - 90); val q = if (i % 2 == 0) r else r * .4f; "${x + q * cos(a).toFloat()} ${y + q * sin(a).toFloat()}" }, 0xFFC83D)
        // A medal on the scarf.
        if (mood == Mood.PROUD) {
            path("M 44 64 L 50 78 L 56 64", 0x4A9FD8, 3.4f); oval(50f, 81f, 8f, 8f, 0xF2B632); oval(50f, 81f, 6.2f, 6.2f, 0xFFD84D)
            path((0..10).joinToString(" L ", "M ") { i -> val a = Math.toRadians(36.0 * i - 90); val r = if (i % 2 == 0) 4.4f else 1.9f; "${50 + r * cos(a).toFloat()} ${81 + r * sin(a).toFloat()}" }, WHITE)
        }
    }.marks
}

/** The light over a landscape. At home it follows the clock of the phone: in the evening the app gets calm as well. */
enum class Light(val dark: Boolean, private val tint: Int, private val share: Float) {
    DAY(false, 0, 0f), EVENING(false, 0xFF8A4A, .13f), NIGHT(true, 0x14204A, .56f);

    /** [color] as it looks in this light. */
    fun on(color: Int): Int = if (share == 0f) color else (0..2).sumOf { i ->
        val s = 8 * i; val a = color shr s and 0xFF; val b = tint shr s and 0xFF
        (a + (b - a) * share).toInt() shl s
    }

    companion object {
        fun at(hour: Int): Light = when (hour) { in 6..16 -> DAY; in 17..18 -> EVENING; else -> NIGHT }
    }
}

/**
 * Painted landscapes, 100 wide and 60 high, built like a stage from back to front: sky, mountains in the mist, hills, the place
 * itself, and grass close to the eye. What is far away is pale and blue. The lower third is ground, so somebody can stand there.
 */
object Scenery {
    enum class Place(val sky: Int, val horizon: Int, val far: Int, val hill: Int, val ground: Int) {
        HOME(0xA9DDF8, 0xFFF3D6, 0xA9D6B4, 0x8CCB84, 0x6DB565),
        READING(0xFFE3A3, 0xFFF8E2, 0xEBCF93, 0xB9D486, 0x8DBE66),
        MATHS(0xB4E6D8, 0xF4FBE6, 0xA5D9BC, 0x7FC795, 0x5BAA76),
        SCIENCE(0x1F2C56, 0x7A6FA8, 0x4B5C93, 0x5673A3, 0x6C8DBB),
    }

    /** The colour at the top of the sky, where a title can stand. */
    fun skyTop(place: Place, light: Light): Int = when { place == Place.SCIENCE || light == Light.DAY -> place.sky; light == Light.EVENING -> 0xFFC9A3; else -> 0x16214B }

    fun draw(place: Place, light: Light = Light.DAY): List<Mark> {
        val space = place == Place.SCIENCE
        val sky = Drawing().apply {
            val low = when { space || light == Light.DAY -> place.horizon; light == Light.EVENING -> 0xFFE9C4; else -> 0x4A5A96 }
            path("M 0 0 L 100 0 L 100 60 L 0 60 L 0 0", skyTop(place, light), low = low)
            if (space || light.dark) stars.forEach { (x, y, r) -> oval(x, y, r, r, 0xFFF3C4) }
            when {
                space -> {
                    oval(82f, 14f, 13f, 13f, 0xF6B26B); fade(.16f)
                    path("M 72 17.4 C 75 11 91 7 94 10.6", 0xC98C5A, 1.2f)
                    oval(83f, 14f, 7.4f, 7.4f, 0xF6B26B); path("M 76.4 12.4 Q 83 14.4 89.9 11.4 L 90.4 14 Q 83 17.6 75.7 15 L 76.4 12.4", 0xE39548); path("M 78 19 Q 84 20.6 88.6 18.4", 0xE39548, 1f)
                    path("M 72 17.4 C 74 21.4 92 16.6 94 10.6", 0xFFE3B8, 1.4f)
                    oval(24f, 12f, 3f, 3f, 0xD9DEF2); oval(23f, 11.4f, .8f, .8f, 0xB4BCDD); oval(25.2f, 13f, .5f, .5f, 0xB4BCDD)
                }
                light.dark -> {
                    oval(86f, 12f, 12f, 12f, 0xFFF3C9); fade(.1f); oval(86f, 12f, 9f, 9f, 0xFFF3C9); fade(.14f)
                    path("M 88.6 5.6 C 80 5 77 14 83.4 17.8 C 86.6 19.6 91 18.4 92.6 15.2 C 86.6 16.2 83.8 9.8 88.6 5.6", 0xFFF0BE)
                }
                else -> {
                    val y = if (light == Light.EVENING) 20f else 11f
                    val c = if (light == Light.EVENING) 0xFF9A5A else 0xFFD84D
                    oval(86f, y, 15f, 15f, 0xFFF6D0); fade(.35f); oval(86f, y, 10.5f, 10.5f, 0xFFF0B8); fade(.6f); oval(86f, y, 6.4f, 6.4f, c, )
                    oval(84.2f, y - 2f, 2.4f, 1.8f, 0xFFFFFF, -30f); fade(.35f)
                }
            }
        }.marks
        val land = Drawing().apply {
            if (!space) {
                // Mountains with snow, then mist at their feet.
                path("M -4 44 L 10 25 Q 13 21.5 16 25 L 24 35 L 33 21.5 Q 36.5 17.5 40 21.5 L 55 44 L -4 44", mix(place.sky, 0x6F8FC0, .42f), low = mix(place.horizon, place.far, .5f))
                path("M 33 21.5 Q 36.5 17.5 40 21.5 L 43.4 26.6 Q 40.6 25.4 39 28 Q 36.8 25 34.6 27.6 Q 32.6 25.6 29.6 26.6 L 33 21.5", 0xFFFFFF); fade(.85f)
                path("M 10 25 Q 13 21.5 16 25 L 18.8 28.5 Q 16.4 27.8 15 30 Q 13 27.6 11 29.4 Q 9.4 28 7.2 28.8 L 10 25", 0xFFFFFF); fade(.8f)
                path("M 50 44 L 66 27 Q 69 24 72 27 L 82 36 L 90 29 Q 92 27 94 29 L 104 40 L 104 44 L 50 44", mix(place.sky, 0x6F8FC0, .28f), low = mix(place.horizon, place.far, .6f))
                path("M 0 36 C 24 31 60 39 100 33 L 100 46 L 0 46 L 0 36", place.horizon); fade(.4f)
            } else {
                path("M -2 46 L 8 30 L 14 35 L 24 22 L 36 40 L 46 33 L 60 46 L -2 46", 0x5A6AA6, low = 0x4B5C93); path("M 24 22 L 36 40 L 27 37 L 24 22", 0x46568D)
                path("M 52 46 L 68 27 L 80 38 L 90 30 L 104 46 L 52 46", 0x52639E, low = 0x4B5C93); path("M 68 27 L 80 38 L 71 40 L 68 27", 0x41518A)
            }
            path("M 0 40 C 12 30 26 29 40 37 C 54 29 74 27 100 37 L 100 60 L 0 60 L 0 40", mix(place.far, 0xFFFFFF, .16f), low = place.far)
            // A row of small trees far away gives the hill its size.
            if (!space) for ((x, y) in listOf(47f to 34.6f, 50f to 34f, 52.6f to 33.4f, 70f to 32f, 73f to 32.2f)) { oval(x, y - 1.6f, 1.6f, 2.1f, mix(place.far, 0x3E7F5C, .45f)); oval(x - .4f, y - 2.1f, .9f, 1.2f, mix(place.far, 0x5FA878, .5f)) }
            path("M 0 46 C 20 35 38 39 54 45 C 70 38 86 37 100 44 L 100 60 L 0 60 L 0 46", mix(place.hill, 0xFFFFFF, .14f), low = place.hill)
            path("M 0 46 C 20 35 38 39 54 45 C 70 38 86 37 100 44", 0xFFFFFF, .7f, alpha = .28f)
            when (place) {
                Place.HOME -> {
                    path("M 82.4 47 C 79 48.4 74 48.4 71 50 C 67.4 52 76 53 76 56 Q 75.6 58.6 72 60 L 88 60 C 90 56 88 53.4 82 52 C 79.4 51.2 84 49.4 85.6 47 L 82.4 47", 0xF3DDB0, low = 0xE2C48E)
                    fence(66f, 48.4f); tree(12f, 47f, 1.1f); tree(23f, 48f, .72f); bush(30f, 48.6f, .8f); house(84f, 47.4f); bush(95f, 48.6f, 1f)
                }
                Place.READING -> { tree(88f, 47.6f, 1.2f); bush(78f, 48.8f, .8f); mushroom(74f, 51.6f, 1f); books(15f, 50f) }
                Place.MATHS -> { blocks(80f, 50f); tree(12f, 47.6f, 1.05f); bush(21f, 48.8f, .8f); fence(24f, 48.6f) }
                Place.SCIENCE -> { crater(40f, 48f, 5f); crater(68f, 50f, 3.4f); rocket(14f, 49f); tree(90f, 48.4f, .85f, 0x2F6F78, 0x4CA39A) }
            }
            path("M 0 52 C 26 45.6 62 47.6 100 52 L 100 60 L 0 60 L 0 52", mix(place.ground, 0xFFFFFF, .1f), low = mix(place.ground, 0x1F5A3C, .22f))
            if (place == Place.HOME) path("M 73.6 49.9 C 73 52.4 77 53 76 56 Q 75.6 58.6 72 60 L 88 60 C 90 56 86 53 80 50.4 Q 77 49.8 73.6 49.9", 0xF3DDB0, low = 0xDDBB82)
            // Blades of grass and flowers, close to the eye.
            val blade = mix(place.ground, 0x2F7A48, .45f)
            if (!space) for ((x, y, s) in listOf(Triple(3f, 58f, 1.3f), Triple(17f, 54.6f, .8f), Triple(36f, 58.6f, 1f), Triple(62f, 58f, .9f), Triple(92f, 58.6f, 1.3f), Triple(97.5f, 56f, 1f))) {
                path("M $x $y Q ${x - .3f * s} ${y - 2 * s} ${x - 1.5f * s} ${y - 3 * s}", blade, .5f * s); path("M $x $y Q ${x + .1f * s} ${y - 2.4f * s} ${x + .2f * s} ${y - 3.8f * s}", blade, .5f * s); path("M $x $y Q ${x + .4f * s} ${y - 1.8f * s} ${x + 1.6f * s} ${y - 2.7f * s}", blade, .5f * s)
            }
            if (!space) listOf(8f to 55.5f, 28f to 54.4f, 68f to 55f, 95f to 53.4f).forEachIndexed { i, (x, y) -> flower(x, y, listOf(0xFFFFFF, 0xFFD84D, 0xFF9AA8)[i % 3], blade) }
        }.marks
        val night = if (!light.dark || space) emptyList() else Drawing().apply {
            // Somebody is at home, and fireflies are out.
            if (place == Place.HOME) { oval(84f, 42f, 11f, 9f, 0xFFD27A); fade(.2f); window(79.9f, 40.9f, 0xFFE08A); window(86.1f, 40.9f, 0xFFE08A) }
            for ((x, y) in listOf(18f to 51f, 33f to 46f, 58f to 52f, 70f to 44f, 92f to 54f)) { oval(x, y, 1.7f, 1.7f, 0xFFF0A0); fade(.3f); oval(x, y, .5f, .5f, 0xFFF6C8) }
        }.marks
        return sky + (if (space) land else land.map { it.copy(color = light.on(it.color), low = if (it.low < 0) -1 else light.on(it.low)) }) + night
    }

    private val stars = listOf(
        Triple(8f, 9f, .6f), Triple(19f, 20f, .4f), Triple(30f, 7f, .7f), Triple(46f, 14f, .4f), Triple(57f, 5f, .6f), Triple(70f, 20f, .45f), Triple(94f, 27f, .5f), Triple(40f, 23f, .4f),
        Triple(5f, 28f, .4f), Triple(12f, 15f, .3f), Triple(63f, 12f, .35f), Triple(52f, 22f, .3f), Triple(36f, 13f, .3f), Triple(74f, 7f, .35f), Triple(26f, 26f, .35f),
    )

    private fun mix(a: Int, b: Int, share: Float): Int = (0..2).sumOf { i -> val s = 8 * i; val x = a shr s and 0xFF; val y = b shr s and 0xFF; (x + (y - x) * share).toInt() shl s }

    /** On their own, so that they can drift. */
    fun clouds(place: Place, light: Light = Light.DAY): List<Mark> = if (place == Place.SCIENCE) emptyList()
        else Drawing().apply { cloud(20f, 13f, 1f); cloud(55f, 8f, .72f) }.marks.map { it.copy(color = light.on(it.color), alpha = if (light.dark) .5f else .94f) }

    /** A butterfly around the point 0, 0. [open] is how far its wings are open, from 0 to 1. */
    fun butterfly(open: Float): List<Mark> = Drawing().apply {
        val w = .25f + .75f * open.coerceIn(0f, 1f)
        for (s in listOf(-1f, 1f)) { oval(s * 1.7f * w, -1f, 1.7f * w, 1.7f, 0xFF9570, s * 20f); oval(s * 1.3f * w, 1.1f, 1.2f * w, 1.2f, 0xFFD84D); oval(s * 1.8f * w, -1.1f, .6f * w, .6f, 0xFFF3C9) }
        path("M 0 -1.8 L 0 1.8", 0x35445D, .6f)
    }.marks

    /** The beams around the sun or a prize, around the point 0, 0 with a length of 1. They turn slowly. */
    fun beams(n: Int, color: Int): List<Mark> = Drawing().apply {
        for (i in 0 until n) {
            val a = 2 * Math.PI * i / n; val w = Math.PI / n * .5
            fun p(at: Double) = "${cos(at).toFloat()} ${sin(at).toFloat()}"
            path("M 0 0 L ${p(a - w)} L ${p(a + w)} L 0 0", color)
        }
    }.marks

    /** Something small that stands beside a lesson trail, on a square of 40 by 40. */
    /** The meadow of the child's garden, 100 by 84: much ground, because everything on it is the child's own. */
    fun meadow(): List<Mark> = Drawing().apply {
        path("M 0 0 L 100 0 L 100 84 L 0 84 L 0 0", 0x9AD6F8, low = 0xE6F6FF)
        for (r in listOf(13f, 10f)) { oval(88f, 9f, r, r, 0xFFF3B8); fade(.45f) }
        oval(88f, 9f, 7f, 7f, 0xFFD84D)
        cloud(24f, 9f, 1f); cloud(60f, 6f, .7f)
        path("M 0 25 Q 16 13 34 23 Q 54 12 74 22 Q 88 15 100 21 L 100 40 L 0 40 L 0 25", 0xB9DFC4, low = 0xA6D6AE)
        path("M 0 30 Q 24 20 50 27 Q 76 20 100 28 L 100 84 L 0 84 L 0 30", 0xA9DC97, low = 0x5FA95E)
        for ((y, a) in listOf(42f to .3f, 56f to .25f, 70f to .2f)) path("M 0 $y Q 26 ${y - 5} 52 ${y + 1} Q 78 ${y + 6} 100 ${y - 1} L 100 ${y + 5} Q 78 ${y + 11} 52 ${y + 6} Q 26 ${y} 0 ${y + 6} L 0 $y", 0xC6EBB0, alpha = a)
        for ((x, y) in listOf(8f to 47f, 31f to 44f, 52f to 58f, 90f to 52f, 20f to 69f, 71f to 72f, 44f to 81f, 94f to 80f)) path("M $x $y Q ${x - .4f} ${y - 1.6f} ${x - 1.4f} ${y - 2.4f} M $x $y L $x ${y - 3} M $x $y Q ${x + .4f} ${y - 1.6f} ${x + 1.4f} ${y - 2.4f}", 0x4F9A5B, .6f)
    }.marks

    enum class Prop { TREE, HOUSE, BUSH, POND, MUSHROOMS, FLOWERS, BLOCKS, BOOKS, ROCKET, PLANET }

    fun prop(p: Prop): List<Mark> = Drawing().apply {
        when (p) {
            Prop.TREE -> { tree(18f, 34f, 1.35f); bush(30f, 35f, .9f) }
            Prop.HOUSE -> { house(20f, 34f, 1.5f); bush(35f, 35f, .8f) }
            Prop.BUSH -> { bush(14f, 32f, 1.5f); bush(27f, 34f, 1.1f); flower(8f, 35f, 0xFFD84D, 0x4F9A5B); flower(34f, 36f, 0xFF9AA8, 0x4F9A5B) }
            Prop.POND -> {
                oval(20f, 27f, 17f, 8f, 0x5FA95E); oval(20f, 26.4f, 15.6f, 7f, 0x7CC4F2); oval(16f, 24.6f, 7f, 1.6f, 0xFFFFFF); fade(.45f)
                oval(27f, 28f, 3.4f, 1.6f, 0x66B26F); oval(12f, 29f, 2.6f, 1.2f, 0x66B26F); flower(27f, 27.6f, 0xFF9AA8, 0x66B26F)
                for (x in listOf(33f, 35f, 37f)) { path("M $x 26 L ${x + .4f} 15", 0x4F9A5B, .7f); oval(x + .4f, 14f, .9f, 2.2f, 0x9A6B45) }
            }
            Prop.MUSHROOMS -> { mushroom(16f, 34f, 2.6f); mushroom(27f, 36f, 1.7f); mushroom(7f, 36f, 1.3f) }
            Prop.FLOWERS -> for ((i, x) in listOf(6f, 13f, 20f, 27f, 34f).withIndex()) flower(x, 28f + 3.4f * (i % 2), listOf(0xFFFFFF, 0xFFD84D, 0xFF9AA8, 0xB98AE8, 0xFF9570)[i], 0x4F9A5B, 2f)
            Prop.BLOCKS -> blocks(20f, 35f, 1.5f)
            Prop.BOOKS -> books(20f, 35f, 1.6f)
            Prop.ROCKET -> rocket(20f, 37f, 1.5f)
            Prop.PLANET -> { oval(20f, 20f, 11f, 11f, 0xF6B26B); path("M 9.4 17 Q 20 21 30.6 16 L 30.9 20 Q 20 25.4 9 21 L 9.4 17", 0xE39548); path("M 6 26 C 10 33 34 24 35 14", 0xFFE3B8, 2f) }
        }
    }.marks

    private fun Drawing.cloud(x: Float, y: Float, s: Float) {
        oval(x + .6f * s, y + 2.6f * s, 9 * s, 1.8f * s, 0xD6E4F4)
        oval(x - 5.4f * s, y + 1 * s, 4 * s, 2.7f * s, 0xF4F9FF); oval(x + 5.8f * s, y + .8f * s, 4.4f * s, 2.9f * s, 0xF0F6FF); oval(x + 1.6f * s, y - 1.4f * s, 4.6f * s, 4 * s, 0xFFFFFF); oval(x - 2.4f * s, y - .2f * s, 3.8f * s, 3.4f * s, 0xFFFFFF)
    }

    private fun Drawing.tree(x: Float, y: Float, s: Float, dark: Int = 0x3F8A55, light: Int = 0x74C079) {
        oval(x + 1.2f * s, y + .2f * s, 6.6f * s, 1.3f * s, 0x1F5A3C); fade(.25f)
        path("M ${x - 1.5f * s} $y Q ${x - .7f * s} ${y - 3 * s} ${x - .8f * s} ${y - 9 * s} L ${x + .8f * s} ${y - 9 * s} Q ${x + .7f * s} ${y - 3 * s} ${x + 1.6f * s} $y L ${x - 1.5f * s} $y", 0xA9774E, low = 0x7E5637)
        path("M $x ${y - 6 * s} L ${x + 2.6f * s} ${y - 9.4f * s}", 0x8D6240, .7f * s)
        oval(x - 3.9f * s, y - 10.4f * s, 4 * s, 3.8f * s, dark); oval(x + 4 * s, y - 10.8f * s, 4.1f * s, 3.9f * s, dark); oval(x, y - 14.4f * s, 5.2f * s, 5.4f * s, dark); oval(x, y - 10.4f * s, 4.4f * s, 3.4f * s, dark)
        oval(x - 1.3f * s, y - 15.4f * s, 3.8f * s, 3.8f * s, light); fade(.85f); oval(x - 4.6f * s, y - 11.4f * s, 2.6f * s, 2.3f * s, light); fade(.75f); oval(x + 3 * s, y - 12.2f * s, 2.5f * s, 2 * s, light); fade(.6f)
        oval(x - 2.3f * s, y - 17 * s, 1.3f * s, .9f * s, 0xFFFFFF, -30f); fade(.35f)
    }

    private fun Drawing.bush(x: Float, y: Float, s: Float) {
        oval(x, y + .3f * s, 5.4f * s, .9f * s, 0x1F5A3C); fade(.22f)
        oval(x - 2.6f * s, y - 1.6f * s, 2.7f * s, 2.2f * s, 0x4A9659); oval(x + 2.7f * s, y - 1.5f * s, 2.6f * s, 2.1f * s, 0x4A9659); oval(x, y - 2.4f * s, 3 * s, 2.9f * s, 0x5BA968); oval(x - .9f * s, y - 3.4f * s, 1.7f * s, 1.4f * s, 0x86CC87); fade(.8f)
        for ((dx, dy) in listOf(-2.6f to -1.6f, 1.8f to -2.6f, 3.4f to -1.2f)) oval(x + dx * s, y + dy * s, .45f * s, .45f * s, 0xFF7B7B)
    }

    private fun Drawing.fence(x: Float, y: Float) {
        for (d in listOf(1.2f, 2.9f)) path("M ${x - 1} ${y - d} L ${x + 10} ${y - d - .2f}", 0xF1E1C4, .7f)
        for (k in 0..3) { val a = x + 3 * k; path("M ${a - .7f} $y L ${a - .7f} ${y - 3.6f} L $a ${y - 4.5f} L ${a + .7f} ${y - 3.6f} L ${a + .7f} $y L ${a - .7f} $y", 0xFFF8EC, low = 0xE3CFA9) }
    }

    private fun Drawing.mushroom(x: Float, y: Float, s: Float) {
        path("M ${x - .9f * s} $y Q ${x - .5f * s} ${y - 1.6f * s} ${x - .7f * s} ${y - 2.8f * s} L ${x + .7f * s} ${y - 2.8f * s} Q ${x + .5f * s} ${y - 1.6f * s} ${x + .9f * s} $y L ${x - .9f * s} $y", 0xFFF8EC, low = 0xE6D3B3)
        path("M ${x - 2.6f * s} ${y - 2.5f * s} Q ${x - 2.2f * s} ${y - 5.6f * s} $x ${y - 5.6f * s} Q ${x + 2.2f * s} ${y - 5.6f * s} ${x + 2.6f * s} ${y - 2.5f * s} Q $x ${y - 1.7f * s} ${x - 2.6f * s} ${y - 2.5f * s}", 0xFF6B5E, low = 0xD9483F)
        oval(x - 1.1f * s, y - 4.1f * s, .55f * s, .5f * s, 0xFFFFFF); oval(x + .9f * s, y - 3.4f * s, .45f * s, .4f * s, 0xFFFFFF); oval(x + .4f * s, y - 4.8f * s, .35f * s, .3f * s, 0xFFFFFF)
    }

    private fun Drawing.crater(x: Float, y: Float, r: Float) { oval(x, y, r, r * .3f, 0x7F9BC8); oval(x, y + r * .06f, r * .78f, r * .2f, 0x445F92) }

    private fun Drawing.flower(x: Float, y: Float, petal: Int, stem: Int, s: Float = 1f) {
        path("M $x $y Q ${x + .3f * s} ${y + 1.6f * s} $x ${y + 3 * s}", stem, .45f * s); oval(x + .9f * s, y + 2.1f * s, .9f * s, .4f * s, stem, -30f)
        for (k in 0..4) { val a = Math.toRadians(72.0 * k - 90); oval(x + 1.1f * s * cos(a).toFloat(), y + 1.1f * s * sin(a).toFloat(), .82f * s, .82f * s, petal) }
        oval(x, y, .7f * s, .7f * s, 0xF59331)
    }

    private fun Drawing.box(x: Float, y: Float, w: Float, h: Float, color: Int, low: Int = -1) = path("M $x $y L ${x + w} $y L ${x + w} ${y + h} L $x ${y + h} L $x $y", color, low = low)

    private fun Drawing.window(x: Float, y: Float, glass: Int, s: Float = 1f) {
        box(x - 1.6f * s, y - 1.6f * s, 3.2f * s, 3.2f * s, 0xFFFFFF); box(x - 1.2f * s, y - 1.2f * s, 2.4f * s, 2.4f * s, glass)
        path("M $x ${y - 1.2f * s} L $x ${y + 1.2f * s} M ${x - 1.2f * s} $y L ${x + 1.2f * s} $y", 0xFFFFFF, .3f * s)
    }

    private fun Drawing.house(x: Float, y: Float, s: Float = 1f) {
        oval(x + 1 * s, y + .2f * s, 9 * s, 1.2f * s, 0x1F5A3C); fade(.25f)
        box(x + 3.4f * s, y - 16.4f * s, 2.2f * s, 5f * s, 0xC9705A); box(x + 3f * s, y - 17 * s, 3 * s, 1 * s, 0xA9553F)
        box(x - 6.6f * s, y - 9.4f * s, 13.2f * s, 9.4f * s, 0xFFF8EC, 0xF1DDBB); box(x - 6.6f * s, y - 1 * s, 13.2f * s, 1 * s, 0xD9B98C)
        path("M ${x - 8.6f * s} ${y - 8.6f * s} L ${x - .8f * s} ${y - 16 * s} Q $x ${y - 16.6f * s} ${x + .8f * s} ${y - 16 * s} L ${x + 8.6f * s} ${y - 8.6f * s} L ${x - 8.6f * s} ${y - 8.6f * s}", 0xFF8A66, low = 0xE05F40)
        for (k in 1..2) path("M ${x - 8.2f * s + 2.4f * k * s} ${y - 8.9f * s - 2.2f * k * s} L ${x + 8.2f * s - 2.4f * k * s} ${y - 8.9f * s - 2.2f * k * s}", 0xC94F33, .35f * s)
        oval(x, y - 11.6f * s, 1.4f * s, 1.4f * s, 0xFFF8EC); oval(x, y - 11.6f * s, .95f * s, .95f * s, 0x8CC8F0)
        path("M ${x - 1.8f * s} $y L ${x - 1.8f * s} ${y - 4.6f * s} Q $x ${y - 6.8f * s} ${x + 1.8f * s} ${y - 4.6f * s} L ${x + 1.8f * s} $y L ${x - 1.8f * s} $y", 0xA9774E, low = 0x7E5637); oval(x + 1 * s, y - 2.6f * s, .3f * s, .3f * s, 0xFFD84D)
        window(x - 4.1f * s, y - 6.5f * s, 0x8CC8F0, s); window(x + 4.1f * s, y - 6.5f * s, 0x8CC8F0, s)
        for (k in listOf(-4.1f, 4.1f)) { box(x + (k - 1.9f) * s, y - 4.7f * s, 3.8f * s, .8f * s, 0x9A6B45); for (j in -1..1) oval(x + (k + 1.1f * j) * s, y - 5 * s, .5f * s, .5f * s, listOf(0xFF9AA8, 0xFFD84D, 0xFF7B7B)[j + 1]) }
    }

    private fun Drawing.books(x: Float, y: Float, s: Float = 1f) {
        oval(x, y + .2f * s, 9.6f * s, 1.1f * s, 0x1F5A3C); fade(.25f)
        fun book(dx: Float, dy: Float, w: Float, h: Float, c: Int, low: Int) { box(x + dx * s, y + dy * s, w * s, h * s, c, low); box(x + (dx + w - 1.4f) * s, y + (dy + .5f) * s, 1.4f * s, (h - 1f) * s, 0xFFF8EC); box(x + (dx + 1.6f) * s, y + dy * s, .7f * s, h * s, 0xFFE3A0) }
        book(-8f, -3.2f, 16f, 3.2f, 0xFF8A66, 0xE05F40); book(-6.5f, -6.2f, 14f, 3f, 0x6F95BF, 0x4B6F97); book(-7.5f, -9f, 13f, 2.8f, 0x9BDB9B, 0x63B26A)
        for (m in listOf(-1f, 1f)) path("M $x ${y - 9.6f * s} Q ${x + 4 * m * s} ${y - 13 * s} ${x + 8.4f * m * s} ${y - 11.4f * s} L ${x + 8.4f * m * s} ${y - 17.4f * s} Q ${x + 4 * m * s} ${y - 19 * s} $x ${y - 15.6f * s} L $x ${y - 9.6f * s}", 0xFFFFFF, low = if (m < 0) 0xEADFCB else 0xF6EEDF)
        path("M $x ${y - 9.8f * s} L $x ${y - 15.4f * s}", 0xC9B79A, .5f * s)
        for (k in 0..1) for (m in listOf(-1f, 1f)) path("M ${x + 6.4f * m * s} ${y + (-14.8f + 1.7f * k) * s} Q ${x + 4 * m * s} ${y + (-15.7f + 1.7f * k) * s} ${x + 2 * m * s} ${y + (-14.2f + 1.7f * k) * s}", 0xC9B79A, .5f * s)
    }

    /** Three, two, one: a staircase to count. */
    private fun Drawing.blocks(x: Float, y: Float, s: Float = 1f) {
        oval(x, y + .2f * s, 11 * s, 1.1f * s, 0x1F5A3C); fade(.25f)
        val colors = listOf(0xFF9570 to 0xE0694A, 0xFFDF66 to 0xEDB52E, 0x9AD3F6 to 0x5BA9DE)
        for (row in 0..2) for (k in 0 until 3 - row) {
            val bx = x + (-9 + 6 * k + 3 * row) * s; val by = y - 6 * (row + 1) * s; val (c, low) = colors[(row + k) % 3]
            box(bx, by, 5.8f * s, 5.8f * s, low); box(bx + .5f * s, by + .4f * s, 4.8f * s, 4.8f * s, c, low); box(bx + .9f * s, by + .8f * s, 3.9f * s, .7f * s, 0xFFFFFF); fade(.55f)
        }
    }

    private fun Drawing.rocket(x: Float, y: Float, s: Float = 1f) {
        oval(x, y, 7 * s, 1.2f * s, 0x16214B); fade(.3f)
        for (m in listOf(-1f, 1f)) path("M ${x + 3.6f * m * s} ${y - 8 * s} Q ${x + 7.4f * m * s} ${y - 5 * s} ${x + 7 * m * s} ${y - .6f * s} L ${x + 3 * m * s} ${y - 2.6f * s} L ${x + 3.6f * m * s} ${y - 8 * s}", 0xFF8A66, low = 0xD9553A)
        path("M $x ${y - 22 * s} C ${x + 6.4f * s} ${y - 15 * s} ${x + 5.2f * s} ${y - 7 * s} ${x + 3 * s} ${y - 1.6f * s} L ${x - 3 * s} ${y - 1.6f * s} C ${x - 5.2f * s} ${y - 7 * s} ${x - 6.4f * s} ${y - 15 * s} $x ${y - 22 * s}", 0xFFFFFF, low = 0xDCD3C4)
        path("M $x ${y - 22 * s} C ${x + 2.8f * s} ${y - 19 * s} ${x + 4 * s} ${y - 17 * s} ${x + 4.5f * s} ${y - 14.6f * s} Q $x ${y - 13.4f * s} ${x - 4.5f * s} ${y - 14.6f * s} C ${x - 4 * s} ${y - 17 * s} ${x - 2.8f * s} ${y - 19 * s} $x ${y - 22 * s}", 0xFF8A66, low = 0xE05F40)
        oval(x, y - 10 * s, 2.6f * s, 2.6f * s, 0x43648A); oval(x, y - 10 * s, 1.8f * s, 1.8f * s, 0x8CC8F0); oval(x - .6f * s, y - 10.7f * s, .6f * s, .5f * s, 0xFFFFFF); fade(.8f)
        path("M ${x - 3.7f * s} ${y - 4.4f * s} Q $x ${y - 3.4f * s} ${x + 3.7f * s} ${y - 4.4f * s}", 0xFF8A66, .9f * s)
    }
}
