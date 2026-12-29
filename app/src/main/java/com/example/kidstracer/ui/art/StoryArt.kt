package com.example.kidstracer.ui.art

import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.Segment
import com.example.kidstracer.features.worksheet.data.StrokePath
import kotlin.math.min
import kotlin.math.sqrt

/** One line of a story as a picture, 100 wide and 60 high like [Scenery]. [who] is the one the line is about, so it can move. */
class StoryPicture(
    val back: List<Mark>, val who: List<Mark>, val front: List<Mark>, val runs: Boolean,
    /** What is in front is a heart, drops or the letters of sleep, not a thing: it may float. */
    val floats: Boolean = false,
    /** [who] with closed eyes, for a blink. */
    val blink: List<Mark> = who,
)

/**
 * Draws the lines of the stories: who it is, where they are and what they do, in the same style as Tutu.
 * It understands the few kinds of lines the stories are made of. For any other line it gives null, never a wrong picture.
 */
object StoryArt {
    private enum class Mood { HAPPY, SAD, ASLEEP }

    /** Set only while the closed eyes of a picture are drawn. */
    private var shut = false

    /** A drawing in a square of 100 by 100 that stands on the line y = 95. */
    private class Sprite(
        /** How big it is in the scene. */
        val size: Float,
        /** Where somebody stands who is on it. */
        val top: Pt,
        /** The edge that somebody who is in it looks over, how much smaller they are, and what then covers them. */
        val seat: Pt? = null, val seatSize: Float = 1f, val front: List<Mark> = emptyList(),
        /** The part of them that is below that edge. */
        val hidden: Float = .42f,
        /** People and animals. */
        val alive: Boolean = false,
        val draw: (Mood) -> List<Mark>,
    )

    private const val DARK = 0x2B3850
    private const val WHITE = 0xFFFFFF
    private const val CREAM = 0xFFF0DC
    private const val RED = 0xE8503A
    private const val GROUND = 55f

    private fun art(block: Drawing.() -> Unit) = Drawing().apply(block).marks.toList()

    private fun Drawing.box(x: Float, y: Float, w: Float, h: Float, color: Int) = path("M $x $y L ${x + w} $y L ${x + w} ${y + h} L $x ${y + h} L $x $y", color)

    // ---- people and animals ----

    private fun Drawing.eyes(mood: Mood, y: Float, apart: Float = 11f, r: Float = 4.6f) {
        for (x in listOf(50f - apart, 50f + apart)) when {
            mood == Mood.ASLEEP || shut -> path("M ${x - r} $y Q $x ${y + r} ${x + r} $y", DARK, 2.4f)
            else -> { oval(x, y, r, r * 1.12f, DARK); oval(x + r * .34f, y - r * .4f, r * .36f, r * .38f, WHITE) }
        }
        if (mood == Mood.SAD) {
            path("M ${50 - apart - r - 1} ${y - r - 2} L ${50 - apart + r} ${y - r - 6}", DARK, 2.2f); path("M ${50 + apart + r + 1} ${y - r - 2} L ${50 + apart - r} ${y - r - 6}", DARK, 2.2f)
            path("M ${50 + apart + 2} ${y + r + 2} Q ${50 + apart + 7} ${y + r + 10} ${50 + apart + 2} ${y + r + 11} Q ${50 + apart - 3} ${y + r + 10} ${50 + apart + 2} ${y + r + 2}", 0x6FB7E9)
        }
    }

    private fun Drawing.mouth(mood: Mood, y: Float, w: Float = 6f) = when (mood) {
        Mood.HAPPY -> path("M ${50 - w} $y Q 50 ${y + w} ${50 + w} $y", DARK, 2f)
        Mood.SAD -> path("M ${50 - w} ${y + 3.5f} Q 50 ${y - 2} ${50 + w} ${y + 3.5f}", DARK, 2f)
        Mood.ASLEEP -> oval(50f, y + 2f, 2f, 1.6f, DARK)
    }

    /** The sitting body that the furry animals share. */
    private fun Drawing.body(fur: Int, belly: Int) {
        oval(50f, 73f, 21f, 22f, fur); oval(50f, 77f, 12.5f, 15.5f, belly)
        oval(37f, 92f, 8.5f, 4.2f, fur); oval(63f, 92f, 8.5f, 4.2f, fur)
    }

    private val cat = Sprite(.31f, Pt(50f, 17f), alive = true) { m ->
        art {
            val fur = 0xF2A65A; val dark = 0xD98838
            path("M 68 86 C 90 88 92 68 82 60", fur, 7f)
            body(fur, CREAM)
            path("M 25 34 L 24 7 L 43 18 L 25 34", fur); path("M 75 34 L 76 7 L 57 18 L 75 34", fur)
            path("M 29 25 L 28.5 13 L 37 18 L 29 25", 0xF7B9A6); path("M 71 25 L 71.5 13 L 63 18 L 71 25", 0xF7B9A6)
            oval(50f, 37f, 28f, 23f, fur)
            for (x in listOf(43f, 50f, 57f)) path("M $x 16.5 L $x 23", dark, 2.6f)
            oval(50f, 47f, 12f, 8f, CREAM); eyes(m, 36f, 12.5f)
            path("M 46.5 42 L 53.5 42 L 50 46 L 46.5 42", 0xE0705F); mouth(m, 47.5f, 4.5f)
            for (s in listOf(-1f, 1f)) for (d in listOf(0f, 5f)) path("M ${50 + s * 20} ${43 + d} L ${50 + s * 34} ${41 + d * 1.6f}", dark, 1.3f)
        }
    }

    private val dog = Sprite(.33f, Pt(50f, 15f), alive = true) { m ->
        art {
            val fur = 0xC98F5E; val dark = 0x8E5A35
            path("M 68 84 C 82 84 88 74 86 64", fur, 6.5f)
            body(fur, CREAM); oval(50f, 36f, 26f, 23f, fur)
            oval(24f, 41f, 8.5f, 18f, dark, 10f); oval(76f, 41f, 8.5f, 18f, dark, -10f)
            oval(61f, 33f, 9f, 10f, dark)
            oval(50f, 47f, 13.5f, 10f, CREAM); eyes(m, 33f)
            if (m == Mood.HAPPY) path("M 46.5 53 Q 47 62 50 62 Q 53 62 53.5 53", 0xF07F7F)
            oval(50f, 43f, 5f, 3.6f, DARK); mouth(m, 50f, 6f)
            path("M 34 58 Q 50 66 66 58", RED, 4.5f); oval(50f, 65f, 3.4f, 3.4f, 0xFFD84D)
        }
    }

    private val pig = Sprite(.31f, Pt(50f, 16f), alive = true) { m ->
        art {
            val skin = 0xF7A9BA; val dark = 0xE67F97
            path("M 69 78 C 80 74 76 66 72 70 C 70 74 82 76 86 68", dark, 2.6f)
            body(skin, 0xFBC7D2)
            path("M 26 30 L 22 8 L 45 17 L 26 30", dark); path("M 74 30 L 78 8 L 55 17 L 74 30", dark)
            oval(50f, 38f, 28f, 23.5f, skin); eyes(m, 33f, 13f)
            oval(50f, 45f, 11f, 7.6f, dark); oval(46f, 45f, 2f, 3f, 0xA64560); oval(54f, 45f, 2f, 3f, 0xA64560)
            mouth(m, 54.5f, 5f)
        }
    }

    private val fox = Sprite(.32f, Pt(50f, 17f), alive = true) { m ->
        art {
            val fur = 0xE9773C
            path("M 64 88 C 92 96 98 66 84 52 C 82 66 74 72 64 76", fur); path("M 84 52 C 90 58 92 66 90.5 72 C 86 70 82 66 82.5 60", WHITE)
            body(fur, WHITE)
            path("M 24 34 L 22 5 L 44 18 L 24 34", fur); path("M 76 34 L 78 5 L 56 18 L 76 34", fur)
            path("M 22.4 14 L 22 5 L 30 10 L 22.4 14", DARK); path("M 77.6 14 L 78 5 L 70 10 L 77.6 14", DARK)
            path("M 22 32 C 24 16 38 14 50 14 C 62 14 76 16 78 32 C 78 44 62 58 50 60 C 38 58 22 44 22 32", fur)
            path("M 22.5 36 C 32 36 44 42 50 60 C 38 58 24 48 22.5 36", WHITE); path("M 77.5 36 C 68 36 56 42 50 60 C 62 58 76 48 77.5 36", WHITE)
            eyes(m, 34f, 11.5f); oval(50f, 57f, 4.2f, 3.4f, DARK)
            if (m == Mood.SAD) mouth(m, 63f, 4f)
        }
    }

    private val hen = Sprite(.29f, Pt(50f, 14f), alive = true) { m ->
        art {
            for (x in listOf(42f, 58f)) { path("M $x 82 L $x 93", 0xF59331, 3f); path("M ${x - 5} 95 L $x 92 L ${x + 5} 95", 0xF59331, 2.6f) }
            path("M 72 70 C 88 66 92 50 88 40 C 82 46 76 48 68 50", 0xE9D9BF)
            for (x in listOf(43f, 50f, 57f)) oval(x, if (x == 50f) 13f else 16f, 5f, 6f, RED)
            path("M 50 15 C 68 15 70 34 72 46 C 82 62 76 86 50 87 C 24 86 18 62 28 46 C 30 34 32 15 50 15", 0xFFFAF0)
            oval(30f, 64f, 8f, 13f, 0xE9D9BF, 12f); oval(70f, 64f, 8f, 13f, 0xE9D9BF, -12f)
            eyes(m, 32f, 9f, 3.8f); path("M 44 38 Q 50 34 56 38 L 50 46 L 44 38", 0xF59331); oval(50f, 49f, 3f, 4f, RED)
        }
    }

    private val man = Sprite(.36f, Pt(50f, 9f), alive = true) { m ->
        art {
            val skin = 0xC98F65; val shirt = 0x4F8FC4
            box(39f, 78f, 9f, 14f, 0x4A5670); box(52f, 78f, 9f, 14f, 0x4A5670); oval(42f, 93f, 7f, 3f, DARK); oval(58f, 93f, 7f, 3f, DARK)
            path("M 34 60 C 26 64 24 72 25 78", shirt, 8f); path("M 66 60 C 74 64 76 72 75 78", shirt, 8f)
            oval(25f, 81f, 4.4f, 4.4f, skin); oval(75f, 81f, 4.4f, 4.4f, skin)
            path("M 34 56 Q 50 50 66 56 L 66 82 L 34 82 L 34 56", shirt)
            oval(28f, 37f, 4.5f, 5.5f, skin); oval(72f, 37f, 4.5f, 5.5f, skin); oval(50f, 35f, 22f, 22f, skin)
            path("M 28 33 C 26 14 38 8 50 8 C 62 8 74 14 72 33 C 68 24 60 20 50 21 C 40 20 32 24 28 33", 0x33261F)
            eyes(m, 35f, 9f, 3.8f); path("M 42 46 Q 46 42 50 45 Q 54 42 58 46 Q 54 48.5 50 47 Q 46 48.5 42 46", 0x33261F); mouth(m, 50f, 4.5f)
        }
    }

    private val bug = Sprite(.18f, Pt(50f, 26f), alive = true) { m ->
        art {
            path("M 42 26 Q 36 12 28 12", DARK, 3f); path("M 58 26 Q 64 12 72 12", DARK, 3f); oval(27f, 12f, 4f, 4f, DARK); oval(73f, 12f, 4f, 4f, DARK)
            for (x in listOf(28f, 50f, 72f)) oval(x, 92f, 6f, 4f, DARK)
            oval(50f, 68f, 38f, 26f, RED); path("M 50 44 L 50 93", DARK, 3f)
            for ((x, y) in listOf(28f to 66f, 38f to 82f, 72f to 66f, 62f to 82f)) oval(x, y, 5.5f, 5.5f, DARK)
            oval(50f, 42f, 23f, 19f, 0xFBD9B5); eyes(m, 40f, 9f, 5f); mouth(m, 49f, 5f)
        }
    }

    private val bat = Sprite(.33f, Pt(50f, 20f), alive = true) { m ->
        art {
            val fur = 0x7E6AA8; val wing = 0x5E4C85
            for (s in listOf(-1f, 1f)) path("M ${50 + s * 14} 58 C ${50 + s * 24} 36 ${50 + s * 40} 36 ${50 + s * 48} 44 C ${50 + s * 42} 50 ${50 + s * 42} 56 ${50 + s * 43} 64 C ${50 + s * 36} 60 ${50 + s * 32} 64 ${50 + s * 30} 72 C ${50 + s * 26} 68 ${50 + s * 20} 70 ${50 + s * 14} 78", wing)
            oval(43f, 92f, 4f, 3f, wing); oval(57f, 92f, 4f, 3f, wing); oval(50f, 72f, 16f, 20f, fur); oval(50f, 76f, 9f, 13f, 0xC9BBE4)
            path("M 32 38 L 28 12 L 47 24 L 32 38", fur); path("M 68 38 L 72 12 L 53 24 L 68 38", fur)
            path("M 34.5 30 L 32.5 19 L 42 25 L 34.5 30", 0xE7B9D6); path("M 65.5 30 L 67.5 19 L 58 25 L 65.5 30", 0xE7B9D6)
            oval(50f, 41f, 21f, 19f, fur); eyes(m, 39f, 8.5f, 4.8f); mouth(m, 48f, 5.5f)
            if (m == Mood.HAPPY) { path("M 45.5 50 L 48 50 L 46.8 54 L 45.5 50", WHITE); path("M 52 50 L 54.5 50 L 53.2 54 L 52 50", WHITE) }
        }
    }

    /** A child: the same friendly shape for the kid and the girl, with their own hair and clothes. */
    private fun child(skin: Int, hair: Int, top: Int, girl: Boolean) = Sprite(.31f, Pt(50f, 10f), alive = true) { m ->
        art {
            if (girl) for (s in listOf(-1f, 1f)) { path("M ${50 + s * 20} 30 C ${50 + s * 36} 34 ${50 + s * 34} 50 ${50 + s * 28} 58", hair, 9f); oval(50 + s * 25, 33f, 4f, 4f, 0xFFD84D) }
            for (x in listOf(43f, 57f)) { path("M $x 80 L $x 91", if (girl) skin else 0x4A5670, 7f); oval(x, 93f, 6.5f, 3f, RED) }
            path("M 37 62 C 30 66 27 71 26 76", top, 7f); path("M 63 62 C 70 66 73 71 74 76", top, 7f); oval(26f, 79f, 4f, 4f, skin); oval(74f, 79f, 4f, 4f, skin)
            path(if (girl) "M 38 58 Q 50 54 62 58 L 70 84 Q 50 89 30 84 L 38 58" else "M 36 58 Q 50 53 64 58 L 64 83 L 36 83 L 36 58", top); oval(50f, 70f, 4.5f, 4.5f, 0xFFD84D)
            oval(26f, 38f, 4.5f, 5.5f, skin); oval(74f, 38f, 4.5f, 5.5f, skin); oval(50f, 36f, 24f, 23f, skin)
            path(if (girl) "M 26 36 C 24 16 36 10 50 10 C 64 10 76 16 74 36 C 70 28 62 22 54 20 C 46 28 34 32 26 36" else "M 26 34 C 22 18 34 12 44 13 C 46 7 54 8 56 12 C 68 12 78 20 74 34 C 68 28 62 26 56 27 C 48 22 36 26 26 34", hair)
            oval(34f, 45f, 4f, 2.6f, 0xF09A84); oval(66f, 45f, 4f, 2.6f, 0xF09A84); eyes(m, 38f, 9.5f, 4.4f); mouth(m, 48f, 5f)
        }
    }
    private val kid = child(0xD9A178, 0x3A2A20, 0x58A868, false)
    private val girl = child(0xB97F58, 0x2B1F1A, 0x9A6BC8, true)

    private val king = Sprite(.36f, Pt(50f, 4f), alive = true) { m ->
        art {
            val skin = 0xE0AE88
            path("M 30 58 L 16 92 Q 50 98 84 92 L 70 58", 0xB93A4B); path("M 16 92 Q 50 98 84 92 L 83 86 Q 50 92 17 86 L 16 92", WHITE)
            path("M 38 58 Q 50 54 62 58 L 66 89 Q 50 92 34 89 L 38 58", 0x6A58B0); path("M 36 74 Q 50 78 64 74", 0xFFD84D, 4f)
            oval(50f, 38f, 21f, 21f, skin); path("M 29 40 C 28 62 40 68 50 68 C 60 68 72 62 71 40 C 66 50 58 48 50 48 C 42 48 34 50 29 40", 0xF3EEE4)
            path("M 28 24 L 26 4 L 38 14 L 50 1 L 62 14 L 74 4 L 72 24 Q 50 30 28 24", 0xFFC93C); oval(50f, 18f, 3.4f, 3.4f, RED); oval(37f, 19f, 2.4f, 2.4f, 0x4F8FC4); oval(63f, 19f, 2.4f, 2.4f, 0x4F8FC4)
            eyes(m, 38f, 8.5f, 3.8f); mouth(m, 53f, 4.5f)
        }
    }

    private val cub = Sprite(.29f, Pt(50f, 15f), alive = true) { m ->
        art {
            val fur = 0xA9744A
            body(fur, 0xE8C79E)
            for (x in listOf(27f, 73f)) { oval(x, 20f, 10f, 10f, fur); oval(x, 20.5f, 5.5f, 5.5f, 0xE8C79E) }
            oval(50f, 38f, 28f, 24f, fur); oval(50f, 47f, 12f, 9f, 0xE8C79E); eyes(m, 34f, 12.5f); oval(50f, 42.5f, 4.6f, 3.2f, DARK); mouth(m, 48.5f, 4.5f)
        }
    }

    private val goat = Sprite(.33f, Pt(50f, 16f), alive = true) { m ->
        art {
            val fur = 0xF1EBDD; val dark = 0xCDBFA3
            path("M 40 18 C 36 8 28 5 22 8", dark, 6f); path("M 60 18 C 64 8 72 5 78 8", dark, 6f)
            body(fur, WHITE); oval(22f, 34f, 10f, 5f, dark, 18f); oval(78f, 34f, 10f, 5f, dark, -18f)
            path("M 30 32 C 30 16 40 13 50 13 C 60 13 70 16 70 32 C 70 46 62 62 50 62 C 38 62 30 46 30 32", fur); path("M 44 60 Q 50 78 56 60", dark)
            oval(50f, 52f, 11f, 9f, 0xF6D3C6); oval(46f, 49f, 1.6f, 2f, 0xA97C6C); oval(54f, 49f, 1.6f, 2f, 0xA97C6C); eyes(m, 33f, 10f, 4.2f); mouth(m, 54.5f, 4.5f)
            oval(37f, 91f, 6f, 4f, 0x7E6A55); oval(63f, 91f, 6f, 4f, 0x7E6A55)
        }
    }

    private val bird = Sprite(.20f, Pt(50f, 22f), alive = true) { m ->
        art {
            for (x in listOf(43f, 57f)) path("M $x 84 L $x 94", 0xF59331, 3.4f)
            path("M 50 24 Q 44 8 54 10 Q 50 14 56 22", 0x3F8FCB); oval(50f, 56f, 33f, 32f, 0x5BB0E8); oval(50f, 66f, 20f, 20f, 0xE3F3FD)
            oval(18f, 58f, 8f, 18f, 0x3F8FCB, 14f); oval(82f, 58f, 8f, 18f, 0x3F8FCB, -14f); eyes(m, 46f, 12f, 5.6f); path("M 42 53 Q 50 49 58 53 L 50 63 L 42 53", 0xF59331)
        }
    }

    private val duck = Sprite(.29f, Pt(50f, 13f), alive = true) { m ->
        art {
            for (x in listOf(40f, 60f)) oval(x, 93f, 9f, 3.4f, 0xF59331)
            path("M 72 74 Q 92 70 90 56 Q 78 58 70 64", 0xF2C230); oval(50f, 71f, 27f, 21f, 0xFFDA57); oval(27f, 71f, 7f, 14f, 0xF2C230, 12f); oval(73f, 71f, 7f, 14f, 0xF2C230, -12f)
            path("M 50 15 Q 46 4 55 6", 0xF2C230, 4f); oval(50f, 34f, 23f, 21f, 0xFFDA57); eyes(m, 30f, 10f, 4.4f)
            path("M 35 41 Q 50 33 65 41 Q 64 52 50 52 Q 36 52 35 41", 0xF59331); path("M 37 43 Q 50 47 63 43", 0xC9701E, 2f)
        }
    }

    private val fish = Sprite(.36f, Pt(46f, 42f), alive = true) { m ->
        art {
            path("M 70 68 L 95 48 Q 88 68 95 88 L 70 68", 0xE86A3C); path("M 34 46 Q 48 28 62 47", 0xE86A3C)
            path("M 8 68 C 14 40 58 34 78 68 C 58 100 14 96 8 68", 0xFF9A5C); path("M 38 45 Q 48 68 38 92 L 48 92 Q 58 68 48 44 L 38 45", WHITE)
            oval(56f, 72f, 7f, 5f, 0xE86A3C, 20f)
            if (m == Mood.ASLEEP || shut) path("M 19 62 Q 24 67 29 62", DARK, 2.4f) else { oval(24f, 62f, 5f, 5.6f, DARK); oval(25.6f, 60f, 1.8f, 1.9f, WHITE) }
            if (m == Mood.SAD) path("M 13 79 Q 18 74 24 78", DARK, 2f) else path("M 13 75 Q 18 81 24 77", DARK, 2f)
        }
    }

    /** Two friends side by side, who then do everything together. */
    private fun pair(a: Sprite, b: Sprite) = Sprite((a.size + b.size) / 2 * .92f, Pt(50f, min(a.top.y, b.top.y)), alive = true) { m ->
        fun List<Mark>.aside(x: Float) = map { k -> k.copy(path = k.path.map { it.each { p -> Pt(p.x + x, p.y) } }) }
        a.draw(m).aside(-29f) + b.draw(m).aside(29f)
    }

    // ---- things and places ----

    private val hatBrim = art { oval(50f, 88f, 44f, 7f, 0x3C4A6B); path("M 26 87 L 23 42 Q 50 34 77 42 L 74 87 Q 50 93 26 87", 0x4B5C85); path("M 25.4 74 Q 50 81 74.6 74 L 74 86 Q 50 93 26 86 L 25.4 74", RED); oval(50f, 42f, 27f, 5f, 0x5F72A0) }
    private val capMarks = art { path("M 20 84 C 18 50 34 42 50 42 C 66 42 82 50 80 84 Q 50 92 20 84", 0x3FA08F); path("M 50 42 L 50 86", 0x328577, 2f); path("M 34 46 Q 28 62 30 86", 0x328577, 2f); path("M 66 46 Q 72 62 70 86", 0x328577, 2f); oval(50f, 42f, 5f, 3.4f, 0x328577); path("M 24 82 Q 50 76 76 82 Q 92 90 84 94 Q 50 86 16 94 Q 8 90 24 82", 0x2C7568) }

    private fun List<Mark>.upsideDown() = map { m -> m.copy(path = m.path.map { it.each { p -> Pt(p.x, 136f - p.y) } }) }

    private val hat = Sprite(.27f, Pt(50f, 41f)) { hatBrim }
    private val cap = Sprite(.25f, Pt(50f, 42f)) { capMarks }

    /** Turned over, so that somebody can be in it. */
    private val openHat = Sprite(.36f, Pt(50f, 46f), Pt(50f, 49f), 1.15f, hatBrim.dropLast(1).upsideDown()) { art { oval(50f, 48f, 42f, 7f, 0x2B3652) } }
    private val openCap = Sprite(.36f, Pt(50f, 46f), Pt(50f, 56f), 1.1f, art { path("M 18 52 C 16 84 34 95 50 95 C 66 95 84 84 82 52 Q 50 62 18 52", 0x3FA08F); path("M 50 57 L 50 95", 0x328577, 2f); path("M 34 56 Q 32 80 42 94", 0x328577, 2f); path("M 66 56 Q 68 80 58 94", 0x328577, 2f) }) { art { oval(50f, 52f, 32f, 7f, 0x2C7568) } }

    private val map = Sprite(.42f, Pt(50f, 84f)) {
        art {
            path("M 8 92 L 22 70 L 41 74 L 60 70 L 79 74 L 92 92 L 71 95 L 50 91 L 29 95 L 8 92", 0xF7E6B8)
            path("M 41 74 L 29 95", 0xE0C98B, 1.6f); path("M 60 70 L 50 91", 0xE0C98B, 1.6f); path("M 79 74 L 71 95", 0xE0C98B, 1.6f)
            path("M 18 88 Q 30 78 40 84 Q 52 90 62 80", 0x6FB7E9, 2.6f); oval(27f, 78f, 4f, 2f, 0x8FD18F); path("M 71 80 L 77 87", RED, 2.4f); path("M 77 80 L 71 87", RED, 2.4f)
        }
    }
    private val mug = Sprite(.17f, Pt(50f, 32f)) { art { path("M 74 48 C 98 46 98 80 72 78", 0x4F8FC4, 8f); path("M 20 34 L 24 92 Q 50 98 74 92 L 78 34", 0x4F8FC4); oval(49f, 34f, 29f, 7f, 0xBFE0F5); path("M 26 60 L 75 60", WHITE, 5f) } }
    private val nut = Sprite(.13f, Pt(50f, 32f)) { art { oval(50f, 68f, 28f, 27f, 0xB9763F); oval(42f, 72f, 7f, 12f, 0xD0935C); path("M 18 56 C 18 36 34 32 50 32 C 66 32 82 36 82 56 Q 50 66 18 56", 0x7A4A26); path("M 50 33 L 52 22", 0x7A4A26, 6f) } }

    private val pin = Sprite(.17f, Pt(50f, 20f)) { art { path("M 50 34 L 50 92", 0x8FA3B8, 6f); oval(50f, 26f, 17f, 17f, RED); oval(44f, 20f, 5f, 5f, 0xF9A99C) } }

    private fun sack(color: Int, dark: Int) = Sprite(
        .33f, Pt(50f, 40f), Pt(50f, 46f), .9f,
        art { path("M 18 42 Q 50 52 82 42 L 88 90 Q 50 99 12 90 L 18 42", color); path("M 18 42 Q 50 52 82 42 L 83 50 Q 50 60 17 50 L 18 42", dark); path("M 34 50 C 34 74 66 74 66 50", dark, 4f) },
    ) { art { path("M 34 42 C 32 14 68 14 66 42", dark, 5f); oval(50f, 43f, 32f, 6f, 0x5B2A20) } }
    private val bag = sack(0x5BAF8A, 0x3F8F6C)
    private val redBag = sack(0xE8604A, 0xB93F2D)

    private val bin = Sprite(
        .40f, Pt(50f, 40f), Pt(50f, 48f), .78f,
        art { path("M 16 44 Q 50 54 84 44 L 77 91 Q 50 98 23 91 L 16 44", 0x8FA3B8); for (x in listOf(33f, 50f, 67f)) path("M $x 56 L ${50 + (x - 50) * .85f} 89", 0x6E8298, 3f); path("M 15 44 Q 50 55 85 44", 0x6E8298, 5f) },
    ) { art { oval(50f, 44f, 34.5f, 6.5f, 0x4A5670) } }

    private val net = Sprite(
        .46f, Pt(50f, 20f), Pt(46f, 78f), .62f, hidden = 0f, front =
        art {
            for (d in listOf(-22f, -7.5f, 7.5f, 22f)) { val half = sqrt(32f * 32f - d * d); path("M ${45 + d} ${54 - half} L ${45 + d} ${54 + half}", WHITE, 1.2f); path("M ${45 - half} ${54 + d} L ${45 + half} ${54 + d}", WHITE, 1.2f) }
            path("M 45 20 C 88 20 88 88 45 88 C 2 88 2 20 45 20", 0x9A6B45, 4f); path("M 75 74 L 95 94", 0x9A6B45, 6f)
        },
    ) { art { path("M 45 20 C 88 20 88 88 45 88 C 2 88 2 20 45 20", 0xDCEFF7) } }

    private val bed = Sprite(
        .50f, Pt(50f, 63f), Pt(50f, 65f), .8f,
        art { path("M 12 66 Q 50 58 88 66 L 88 88 L 12 88 L 12 66", 0x6FA8DC); path("M 12 66 Q 50 58 88 66 L 88 72 Q 50 64 12 72 L 12 66", WHITE); for ((x, y) in listOf(26f to 79f, 50f to 76f, 74f to 79f)) oval(x, y, 3f, 3f, 0xFFD84D); box(8f, 86f, 84f, 5f, 0x9A6B45); box(8f, 88f, 6f, 7f, 0x7E5433); box(86f, 88f, 6f, 7f, 0x7E5433) },
    ) { art { path("M 10 88 L 10 36 Q 50 20 90 36 L 90 88 L 10 88", 0xB17F55); path("M 18 60 L 18 41 Q 50 28 82 41 L 82 60", 0xC99869); oval(50f, 58f, 30f, 12f, WHITE); oval(50f, 60f, 26f, 8f, 0xEAF3FA) } }

    private val bus = Sprite(
        .56f, Pt(50f, 41f), Pt(50f, 67f), .62f,
        art {
            path("M 3 48 Q 3 40 11 40 L 89 40 Q 97 40 97 48 L 97 50 L 3 50 L 3 48", 0xF4B32F); box(3f, 66f, 94f, 20f, 0xF4B32F)
            for (x in listOf(3f, 33f, 63f, 93f)) box(x, 48f, 4f, 20f, 0xF4B32F)
            box(3f, 72f, 94f, 3.4f, RED); box(92f, 77f, 5f, 4.5f, 0xFFF3C4)
            for (x in listOf(24f, 76f)) { oval(x, 86f, 9f, 9f, DARK); oval(x, 86f, 4f, 4f, 0xC7D0DC) }
        },
    ) { art { box(5f, 48f, 90f, 20f, 0xCDEBFA) } }

    private fun car(color: Int, dark: Int) = Sprite(
        .54f, Pt(48f, 37f), Pt(48f, 65f), .62f,
        art {
            path("M 20 66 L 27 42 Q 28 38 33 38 L 63 38 Q 68 38 70 42 L 80 66 L 74 66 L 65 44 L 33 44 L 26 66 L 20 66", color)
            path("M 4 70 Q 4 63 12 63 L 84 63 Q 96 65 96 74 L 96 86 L 4 86 L 4 70", color); path("M 4 76 L 96 76", dark, 2.4f); box(40f, 33f, 16f, 5f, 0xFFD84D); oval(92f, 71f, 3f, 3f, 0xFFF3C4)
            for (x in listOf(25f, 75f)) { oval(x, 86f, 9f, 9f, DARK); oval(x, 86f, 4f, 4f, 0xC7D0DC) }
        },
    ) { art { path("M 24 66 L 31 41 L 67 41 L 77 66 L 24 66", 0xCDEBFA) } }
    private val cab = car(0x4FA58E, 0x3B8371)
    private val redCab = car(0xE8604A, 0xB93F2D)

    private val ham = Sprite(.24f, Pt(50f, 40f)) { art { path("M 70 62 L 90 46", 0xF6EFE2, 9f); oval(91f, 42f, 5.5f, 5.5f, 0xF6EFE2); oval(94f, 48f, 5f, 5f, 0xF6EFE2); path("M 12 72 C 10 48 34 40 54 46 C 72 50 80 62 72 76 C 62 96 16 100 12 72", 0xD9736A); oval(34f, 72f, 18f, 17f, 0xF2A6A0, -10f); oval(34f, 72f, 5f, 5f, 0xF6EFE2) } }
    private val redCap = Sprite(.25f, Pt(50f, 42f)) { capMarks.map { it.copy(color = when (it.color) { 0x3FA08F -> 0xE8604A; 0x328577 -> 0xB93F2D; else -> 0xA33524 }) } }
    private val dot = Sprite(.09f, Pt(50f, 50f)) { art { oval(50f, 70f, 25f, 25f, RED) } }
    private val tin = Sprite(
        .22f, Pt(50f, 40f), Pt(50f, 50f), .9f,
        art { path("M 20 44 L 20 88 Q 50 100 80 88 L 80 44 Q 50 56 20 44", 0x9FB2C6); path("M 20 56 L 20 78 Q 50 90 80 78 L 80 56 Q 50 68 20 56", 0xF4B32F) },
    ) { art { oval(50f, 44f, 30f, 7f, 0x5A6B82) } }
    private val openMug = Sprite(.36f, Pt(50f, 32f), Pt(49f, 40f), .9f, art { path("M 74 48 C 98 46 98 80 72 78", 0x4F8FC4, 8f); path("M 20 34 L 24 92 Q 50 98 74 92 L 78 34 Q 50 48 20 34", 0x4F8FC4); path("M 26 62 Q 50 68 75 62", WHITE, 5f) }) { art { oval(49f, 34f, 29f, 7f, 0x2F628F) } }
    private val bell = Sprite(.22f, Pt(50f, 30f)) { art { oval(50f, 91f, 7f, 5f, 0xB97F1E); path("M 18 86 C 32 78 24 42 50 40 C 76 42 68 78 82 86 Q 50 93 18 86", 0xFFC93C); path("M 36 72 Q 34 54 44 47", 0xFFE9A0, 4f); path("M 44 40 Q 50 26 56 40", 0xB97F1E, 5f) } }
    private val boot = Sprite(.24f, Pt(50f, 30f)) { art { path("M 28 30 L 58 30 L 60 64 Q 90 68 90 88 L 28 88 L 28 30", 0x8E5A35); box(26f, 26f, 34f, 9f, 0xC98F5E); path("M 27 91 L 91 91", DARK, 6f) } }
    private val redSock = Sprite(
        .40f, Pt(50f, 24f), Pt(42f, 30f), 1f, hidden = .22f, front =
        art { path("M 22 26 L 62 26 L 62 62 Q 92 66 88 84 Q 82 97 58 94 L 34 92 Q 22 88 22 74 L 22 26", 0xE8604A); path("M 22 26 L 62 26 L 62 38 L 22 38 L 22 26", WHITE); path("M 22 50 L 62 50", 0xFFC93C, 4f); path("M 66 63 Q 64 82 74 94 Q 90 92 88 80 Q 84 66 66 63", 0xB93F2D) },
    ) { art { oval(42f, 26f, 20f, 4f, 0x8E2A1C) } }
    private val hill = Sprite(1.0f, Pt(50f, 72f)) { art { path("M 2 95 C 22 92 30 72 50 72 C 70 72 78 92 98 95 L 2 95", 0x5FA868); for ((x, y) in listOf(36f to 84f, 58f to 80f, 70f to 89f)) path("M $x $y L ${x + 1} ${y - 3} M ${x + 1} $y L ${x + 3} ${y - 2.6f}", 0x3F8650, .8f) } }
    private val tree = Sprite(.62f, Pt(50f, 20f)) { art { path("M 45 95 L 47 60 L 53 60 L 55 95", 0x9A6B45); oval(50f, 40f, 27f, 26f, 0x4F9A5B); oval(42f, 34f, 13f, 12f, 0x66B26F) } }

    private fun vessel(big: Boolean) = Sprite(
        if (big) .60f else .50f, Pt(if (big) 34f else 50f, 68f), Pt(if (big) 32f else 34f, 72f), .8f,
        art { path("M 6 68 L 94 68 Q 88 92 76 92 L 24 92 Q 12 92 6 68", if (big) 0x4F6F9F else 0xB4703F); path("M 6 68 L 94 68 L 92.6 75 L 7.4 75 L 6 68", if (big) WHITE else 0xD99A62); if (big) for (x in listOf(30f, 50f, 70f)) oval(x, 82f, 3.6f, 3.6f, 0xCDEBFA)
            path("M 0 92 Q 8 86 17 92 Q 25 98 33 92 Q 42 86 50 92 Q 58 98 67 92 Q 75 86 83 92 Q 92 98 100 92 L 100 98 L 0 98 L 0 92", 0x6FB7E9) },
    ) { art { path("M 56 68 L 56 14", 0x8E5A35, 3f); path("M 59 18 C 78 28 86 46 88 60 L 59 60 L 59 18", if (big) 0xE8604A else 0xFFF3DC); if (big) path("M 56 14 L 42 19 L 56 24", 0xFFC93C) } }
    private val boat = vessel(false)
    private val ship = vessel(true)

    /** Water on a road, and the moon in it as in a mirror. */
    private fun road(moon: Boolean) = Sprite(.62f, Pt(50f, 86f)) { art { path("M 4 95 L 20 78 L 80 78 L 96 95 L 4 95", 0x7C8798); oval(50f, 87f, 27f, 5.6f, 0x8CCBF2); if (moon) { oval(50f, 87f, 9f, 3.8f, 0xFFF0B0); oval(53.5f, 86.4f, 7f, 3f, 0x8CCBF2) } } }
    private val wetRoad = road(false)
    private val moonRoad = road(true)
    private val moon = Sprite(.45f, Pt(50f, 40f)) { art { path("M 60 6 C 34 2 24 40 52 46 C 62 48 70 44 74 38 C 50 40 44 18 60 6", 0xFFE48A) } }
    private val star = Sprite(.45f, Pt(50f, 40f)) { art { path("M 50 4 L 55.5 18 L 70 19 L 59 28.5 L 62.5 43 L 50 35 L 37.5 43 L 41 28.5 L 30 19 L 44.5 18 L 50 4", 0xFFD84D); oval(88f, 14f, 9f, 6f, WHITE); oval(98f, 11f, 10f, 8f, WHITE); oval(109f, 15f, 9f, 6f, WHITE) } }

    /** Water over the grass, from [x] to the right edge, for whoever swims or sails. */
    private fun lake(x: Float) = art {
        path(if (x <= 0f) "M 0 49 L 100 49 L 100 60 L 0 60 L 0 49" else "M $x 60 C ${x + 1} 53 ${x + 6} 49 ${x + 14} 49 L 100 49 L 100 60 L $x 60", 0x5DB3E6)
        for ((wx, wy) in listOf(8f to 57f, 26f to 52f, 58f to 58f, 76f to 52f, 92f to 57f)) if (wx > x + 8) path("M ${wx - 4} $wy Q ${wx - 2} ${wy - 1.6f} $wx $wy Q ${wx + 2} ${wy + 1.6f} ${wx + 4} $wy", 0xBFE4F8, .8f)
    }

    /** The same place in the dark: it covers the day behind it. */
    private fun night() = art {
        box(0f, 0f, 100f, 60f, 0x2B3A67); for ((x, y) in listOf(8f to 9f, 21f to 5f, 34f to 13f, 47f to 6f, 92f to 22f, 14f to 21f)) oval(x, y, .7f, .7f, 0xFFF3C4)
        path("M 0 38 Q 22 22 46 38 Q 72 20 100 36 L 100 60 L 0 60 L 0 38", 0x35557A); path("M 0 48 Q 50 40 100 48 L 100 60 L 0 60 L 0 48", 0x2F6B62)
    }

    private fun storm() = art {
        for (x in listOf(8f, 22f, 37f, 52f, 68f, 82f, 94f)) for (y in listOf(20f, 34f, 47f)) path("M ${x + (y % 7)} $y L ${x + (y % 7) - 2} ${y + 5}", 0x6FA6CF, .8f)
        for ((x, y, r) in listOf(Triple(18f, 9f, 13f), Triple(34f, 6f, 15f), Triple(52f, 9f, 14f), Triple(70f, 6f, 15f), Triple(85f, 9f, 13f))) oval(x, y, r, r * .55f, 0x78869C)
        path("M 60 13 L 54 23 L 59 23 L 55 32 L 66 20 L 60.5 20 L 64 13 L 60 13", 0xFFD84D)
    }

    private val sprites = mapOf(
        "cat" to cat, "dog" to dog, "pig" to pig, "fox" to fox, "hen" to hen, "man" to man, "bug" to bug, "bat" to bat,
        "hat" to hat, "cap" to cap, "map" to map, "mug" to mug, "nut" to nut, "pin" to pin, "bag" to bag, "bin" to bin, "net" to net, "bed" to bed, "bus" to bus, "cab" to cab,
        "kid" to kid, "girl" to girl, "king" to king, "cub" to cub, "goat" to goat, "bird" to bird, "duck" to duck, "fish" to fish,
        "ham" to ham, "tin" to tin, "bell" to bell, "boot" to boot, "sock" to redSock, "hill" to hill, "tree" to tree, "boat" to boat, "ship" to ship,
        "road" to wetRoad, "puddle" to moonRoad, "moon" to moon, "star" to star,
    )

    // ---- the lines ----

    private fun Segment.each(f: (Pt) -> Pt): Segment = when (this) {
        is Segment.MoveTo -> Segment.MoveTo(f(p))
        is Segment.LineTo -> Segment.LineTo(f(p))
        is Segment.CubicTo -> Segment.CubicTo(f(c1), f(c2), f(p))
    }

    /** Stands a drawing on the point ([x], [y]) of the scene. */
    private fun List<Mark>.at(x: Float, y: Float, size: Float) = map { m ->
        Mark(m.path.map { it.each { p -> Pt(x + (p.x - 50f) * size, y + (p.y - 95f) * size) } }, m.color, m.width * size)
    }

    private fun shine(x: Float) = art { path("M 84 12 L ${x + 17} $GROUND L ${x - 17} $GROUND L 80 9", 0xFFF1B0); oval(x, GROUND, 18f, 3.4f, 0xFFE680) }

    private fun sleepy(x: Float, y: Float) = art { for ((k, s) in listOf(2f, 2.8f, 3.6f).withIndex()) { val zx = x + k * 4.2f; val zy = y - k * 4.6f; path("M $zx $zy L ${zx + s} $zy L $zx ${zy + s} L ${zx + s} ${zy + s}", 0x5B7FA6, .9f) } }

    private fun drops(x: Float, y: Float) = art { for ((dx, dy) in listOf(-13f to 6f, -10f to -5f, 11f to -4f, 14f to 7f, -15f to 16f, 15f to 17f)) path("M ${x + dx} ${y + dy} Q ${x + dx + 2.4f} ${y + dy + 4} ${x + dx} ${y + dy + 4.4f} Q ${x + dx - 2.4f} ${y + dy + 4} ${x + dx} ${y + dy}", 0x4BA3E3) }

    private fun heart(x: Float, y: Float) = art { path("M $x ${y + 6} C ${x - 9} ${y - 1} ${x - 4} ${y - 5} $x ${y - 1} C ${x + 4} ${y - 5} ${x + 9} ${y - 1} $x ${y + 6}", 0xF0647A) }

    private const val STORM = " in a storm"
    private const val NIGHT = " at night"
    private val TOGETHER = Regex("the (\\w+) and the (\\w+) ((?:is|has|can) .+)")
    private val SEE = Regex("see (?:the|a) (red )?(\\w+)")
    private val LINE = Regex("(?:the|a) (red )?(\\w+) (is|has|can) (.+)")
    private val WHERE = Regex("(not )?(in|on) (?:the|a) (red )?(\\w+)")
    private val HAS = Regex("(?:the|a) (red )?(\\w+)")
    private val BOTH_NAP = Regex("the (\\w+) and the (\\w+) nap")

    /** The pictures of a whole story. What was red once stays red: after "a red cab" the next line only says "the cab". */
    fun of(lines: List<String>): List<StoryPicture?> {
        val red = HashSet<String>()
        return lines.map { line ->
            Regex("the (cap|bag) is red").find(line.lowercase())?.let { red += it.groupValues[1] }
            Regex("red (\\w+)").findAll(line.lowercase()).forEach { red += it.groupValues[1] }
            of(red.fold(line.lowercase()) { l, name -> l.replace(Regex("(?<!red )\\b$name\\b"), "red $name") })
        }
    }

    /** One line on its own, or null when it is a kind of line that cannot be drawn yet. */
    @Synchronized fun of(line: String): StoryPicture? {
        val open = make(line) ?: return null
        val closed = try { shut = true; make(line)!!.who } finally { shut = false }
        return StoryPicture(open.back, open.who, open.front, open.runs, open.floats, closed)
    }

    private fun make(line: String): StoryPicture? {
        val l = line.lowercase().replace(Regex("[^a-z ]"), "").trim()
        if (l.endsWith(STORM)) return make(l.removeSuffix(STORM))?.let { StoryPicture(it.back, it.who, it.front + storm(), it.runs, false, it.blink) }
        if (l.endsWith(NIGHT)) return make(l.removeSuffix(NIGHT))?.let { StoryPicture(night() + it.back, it.who, it.front, it.runs, it.floats, it.blink) }
        TOGETHER.matchEntire(l)?.let { m ->
            val (a, b, rest) = m.destructured
            val one = sprites[a]?.takeIf { it.alive } ?: return null; val two = sprites[b]?.takeIf { it.alive } ?: return null
            return act(pair(one, two), rest.substringBefore(' '), rest.substringAfter(' '))
        }
        BOTH_NAP.matchEntire(l)?.let { m ->
            val (a, b) = m.destructured
            val one = sprites[a]?.takeIf { it.alive } ?: return null; val two = sprites[b]?.takeIf { it.alive } ?: return null
            return StoryPicture(emptyList(), one.draw(Mood.ASLEEP).at(36f, GROUND, one.size) + two.draw(Mood.ASLEEP).at(63f, GROUND, two.size), sleepy(44f, 20f) + sleepy(71f, 20f), false, floats = true)
        }
        val (red, name, verb, rest) = LINE.matchEntire(l)?.destructured ?: return null
        if (name == "sun") return WHERE.matchEntire(rest)?.takeIf { it.groupValues[1].isEmpty() && it.groupValues[2] == "on" }?.let { sprites[it.groupValues[4]] }
            ?.let { StoryPicture(shine(50f), it.draw(Mood.HAPPY).at(50f, GROUND, it.size * 1.3f), emptyList(), false) }
        return act(named(name, red.isNotEmpty()) ?: return null, verb, rest)
    }

    private fun act(who: Sprite, verb: String, rest: String): StoryPicture? {
        return when (verb) {
            "is" -> WHERE.matchEntire(rest)?.let { m -> place(who, m.groupValues[1].isNotEmpty(), m.groupValues[2] == "in", m.groupValues[3].isNotEmpty(), m.groupValues[4]) } ?: when {
                rest == "wet" && !who.alive -> StoryPicture(emptyList(), whole(who).at(50f, GROUND, who.size * 1.3f), drops(50f, 28f), false)
                rest == "red" -> (when (who) { cap, redCap -> redCap; bag, redBag -> redBag; else -> null })?.let { StoryPicture(emptyList(), whole(it).at(50f, GROUND, it.size * 1.3f), emptyList(), false) }
                rest == "hot" -> StoryPicture(shine(50f), whole(who).at(50f, GROUND, who.size * 1.1f), if (who.alive) drops(50f, 28f).take(2) else emptyList(), false)
                !who.alive -> null
                rest == "not hot" -> alone(who, Mood.HAPPY, heart(50f, 13f))
                rest == "sad" -> alone(who, Mood.SAD)
                rest == "not sad" -> alone(who, Mood.HAPPY, heart(50f, 13f))
                rest == "wet" -> alone(who, Mood.HAPPY, drops(50f, 28f))
                else -> null
            }
            "has" -> if (rest == "a nap") act(who, "can", "nap") else HAS.matchEntire(rest)?.takeIf { who.alive }?.let { m ->
                val thing = named(m.groupValues[2], m.groupValues[1].isNotEmpty())?.takeIf { !it.alive } ?: return null
                val size = thing.size * .82f
                StoryPicture(emptyList(), who.draw(Mood.HAPPY).at(42f, GROUND, who.size * 1.1f), whole(thing).at(64f, GROUND, size), false)
            }
            else -> when {
                rest == "hop" -> StoryPicture(emptyList(), whole(who).at(50f, GROUND, who.size * 1.15f), emptyList(), true)
                !who.alive -> null
                rest.startsWith("see ") -> SEE.matchEntire(rest)?.let { m ->
                    val it = named(m.groupValues[2], m.groupValues[1].isNotEmpty()) ?: return null
                    StoryPicture((if (who === fish) lake(0f) else if (it.sails) lake(42f) else emptyList()) + whole(it).at(70f, GROUND, it.size), who.draw(Mood.HAPPY).at(28f, GROUND, who.size), emptyList(), false)
                }
                rest.startsWith("nap in the ") -> WHERE.matchEntire(rest.removePrefix("nap "))?.let { m -> place(who, false, true, m.groupValues[3].isNotEmpty(), m.groupValues[4], Mood.ASLEEP) }
                rest == "run" || rest == "run and run" || rest == "run in the sun" -> StoryPicture(if ("sun" in rest) shine(50f) else emptyList(), who.draw(Mood.HAPPY).at(50f, GROUND, who.size * 1.1f), emptyList(), true)
                rest == "nap" -> alone(who, Mood.ASLEEP, sleepy(60f, 20f))
                rest == "not nap" -> place(who, false, true, false, "bed")
                rest.startsWith("hug the ") -> sprites[rest.removePrefix("hug the ")]?.takeIf { it.alive }?.let { other ->
                    StoryPicture(other.draw(Mood.HAPPY).at(60f, GROUND, other.size), who.draw(Mood.HAPPY).at(42f, GROUND, who.size), heart(51f, 12f), false, floats = true)
                }
                else -> null
            }
        }
    }

    private fun named(name: String, red: Boolean) = if (!red) sprites[name] else when (name) { "bag" -> redBag; "cab" -> redCab; "cap" -> redCap; "sock" -> redSock; "dot" -> dot; else -> null }
    private fun whole(s: Sprite, mood: Mood = Mood.HAPPY) = s.draw(mood) + s.front
    private fun alone(who: Sprite, mood: Mood, extra: List<Mark> = emptyList()) = StoryPicture(emptyList(), who.draw(mood).at(50f, GROUND, who.size * 1.15f), extra, false, floats = extra.isNotEmpty())

    private val Sprite.sails get() = this === fish || this === boat || this === ship

    /** [stand], on the water when somebody there swims or sails. */
    private fun place(who: Sprite, not: Boolean, within: Boolean, red: Boolean, name: String, mood: Mood = Mood.HAPPY): StoryPicture? = stand(who, not, within, red, name, mood)?.let {
        if (who.sails && name != "net" || sprites[name]?.sails == true) StoryPicture(lake(0f) + it.back, it.who, it.front, it.runs, it.floats) else it
    }

    private fun stand(who: Sprite, not: Boolean, within: Boolean, red: Boolean, name: String, mood: Mood): StoryPicture? {
        // A man on the bus rides in it. Nobody should learn to stand on the roof; the hen does it only as a joke.
        val inside = within || who === man && name in listOf("bus", "ship")
        val me = whole(who, mood)
        if (name == "sun") return if (!inside) null else if (not) StoryPicture(shine(68f), me.at(28f, GROUND, who.size), emptyList(), false) else StoryPicture(shine(50f), me.at(50f, GROUND, who.size * 1.1f), emptyList(), false)
        val where = named(name, red) ?: return null
        if (not) {
            val size = if (where.alive) where.size else where.size * .92f
            return StoryPicture(whole(where).at(64f, GROUND, size), me.at(25f, GROUND, who.size), emptyList(), false)
        }
        if (!inside) {
            val y = GROUND + (where.top.y - 95f) * where.size
            val size = who.size * if (where.alive && who.alive) .7f else if (where.alive) .72f else if (who.alive) .86f else 1f
            return StoryPicture(whole(where).at(50f, GROUND, where.size), me.at(50f + (where.top.x - 50f) * where.size, y + 1f, size), emptyList(), false)
        }
        val open = when (where) { hat -> openHat; cap -> openCap; mug -> openMug; else -> where }
        val seat = open.seat ?: return null
        val size = who.size * open.seatSize
        val tall = (95f - me.minOf { m -> StrokePath.flatten(m.path).minOf { it.y } }) * size
        return StoryPicture(open.draw(Mood.HAPPY).at(50f, GROUND, open.size), me.at(50f + (seat.x - 50f) * open.size, GROUND + (seat.y - 95f) * open.size + tall * (if (who.alive) open.hidden else open.hidden / 3), size), open.front.at(50f, GROUND, open.size), false)
    }
}
