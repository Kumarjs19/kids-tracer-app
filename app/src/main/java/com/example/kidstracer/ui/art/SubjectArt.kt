package com.example.kidstracer.ui.art

import kotlin.math.cos
import kotlin.math.sin

/** One picture for each way into the app, on a square of 100 by 100. Drawn, because emoji look different on every phone. */
object SubjectArt {
    enum class Topic { READING, MATHS, SCIENCE, SHAPES, WRITING, CREATIVITY }

    private const val INK = 0x35445D
    private const val WHITE = 0xFFFFFF
    private const val CORAL = 0xFF7B5A
    private const val CORAL_DARK = 0xE05F40
    private const val SUN = 0xFFD84D
    private const val SUN_DARK = 0xF2B632
    private const val SKY = 0x7CC4F2
    private const val SKY_DARK = 0x4A9FD8
    private const val LEAF = 0x7CCB7C
    private const val LEAF_DARK = 0x55AD5C
    private const val PLUM = 0xB98AE8
    private const val PLUM_DARK = 0x9462C9
    private const val PAGE_SHADE = 0xF1E4CC

    fun draw(topic: Topic): List<Mark> = Drawing().apply {
        oval(50f, 92f, 34f, 4.5f, 0xE9DFCC)
        when (topic) {
            Topic.READING -> {
                // An open book with a letter and a picture rising from it.
                path("M 50 88 Q 30 76 8 82 L 8 40 Q 30 34 50 46 Q 70 34 92 40 L 92 82 Q 70 76 50 88", CORAL_DARK)
                path("M 50 82 Q 32 70 12 76 L 12 36 Q 32 30 50 42 L 50 82", WHITE); path("M 50 82 Q 68 70 88 76 L 88 36 Q 68 30 50 42 L 50 82", WHITE)
                path("M 50 82 Q 46 78 42 76.5 L 42 38 Q 46 39.6 50 42 L 50 82", PAGE_SHADE); path("M 50 82 Q 54 78 58 76.5 L 58 38 Q 54 39.6 50 42 L 50 82", PAGE_SHADE)
                path("M 20 64 L 28 42 L 36 65 M 23 56.5 L 33 57.5", CORAL, 4.6f)
                for (k in 0..2) path("M 65 ${48 + 9 * k} Q 73 ${45 + 9 * k} 82 ${46 + 9 * k}", 0xD8C7A6, 3f)
                star(50f, 20f, 13f, SUN, SUN_DARK); oval(24f, 18f, 3.4f, 3.4f, SKY); oval(77f, 17f, 4f, 4f, LEAF); oval(66f, 27f, 2f, 2f, PLUM)
            }
            Topic.MATHS -> {
                block(10f, 52f, 36f, SKY, SKY_DARK); block(50f, 52f, 36f, LEAF, LEAF_DARK); block(30f, 13f, 36f, CORAL, CORAL_DARK)
                path("M 42 26 L 49 21.5 L 49 42", WHITE, 5f)
                path("M 20.5 65 Q 22 59 28 60 Q 35 62 32 69 Q 29 75 20.5 81 L 35 81", WHITE, 4.8f)
                path("M 61 62 Q 71 57 74 64 Q 74 70 66.5 70.5 Q 76 71 75 77.5 Q 72 85 60.5 80", WHITE, 4.8f)
                path("M 80 22 L 80 36 M 73 29 L 87 29", PLUM, 5f)
            }
            Topic.SCIENCE -> {
                path("M 40 14 L 40 40 L 17 78 Q 12 90 25 90 L 75 90 Q 88 90 83 78 L 60 40 L 60 14", 0xDDF1FC)
                path("M 30 58 Q 40 53 50 58 Q 60 63 70 58 L 82 78.5 Q 86 88 75 88 L 25 88 Q 14 88 18 78.5 L 30 58", LEAF); path("M 24 70 L 18 79 Q 14 88 25 88 L 40 88 Q 27 82 24 70", LEAF_DARK)
                path("M 40 14 L 40 40 L 17 78 Q 12 90 25 90 L 75 90 Q 88 90 83 78 L 60 40 L 60 14", INK, 4f); path("M 35 13 L 65 13", INK, 6f)
                oval(43f, 73f, 5f, 5f, WHITE); oval(58f, 68f, 3.4f, 3.4f, WHITE); oval(62f, 80f, 4.2f, 4.2f, SUN); oval(50f, 48f, 2.6f, 2.6f, LEAF); oval(53f, 33f, 2f, 2f, LEAF_DARK)
                star(84f, 24f, 10f, SUN, SUN_DARK); oval(18f, 28f, 5f, 5f, PLUM); path("M 8 31 Q 18 35 28 24", PLUM_DARK, 2.4f)
            }
            Topic.SHAPES -> {
                path("M 14 88 L 14 48 L 54 48 L 54 88 L 14 88", SKY); path("M 14 88 L 14 80 L 54 80 L 54 88 L 14 88", SKY_DARK)
                path("M 34 10 L 58 46 L 10 46 L 34 10", CORAL); path("M 34 10 L 58 46 L 44 46 L 34 10", CORAL_DARK)
                oval(74f, 68f, 20f, 20f, SUN); path("M 60 82 Q 80 88 90 66 Q 98 72 90 81 Q 78 94 60 82", SUN_DARK)
                val a = List(6) { Math.toRadians(60.0 * it) }.joinToString(" L ") { "${76 + 15 * cos(it).toFloat()} ${27 + 15 * sin(it).toFloat()}" }
                path("M $a L 91 27", PLUM)
                oval(27f, 62f, 2.6f, 3f, INK); oval(41f, 62f, 2.6f, 3f, INK); path("M 29 69 Q 34 74 39 69", INK, 2.6f)
            }
            Topic.WRITING -> {
                path("M 12 20 L 70 20 L 70 90 L 12 90 L 12 20", WHITE); path("M 12 90 L 12 84 L 70 84 L 70 90 L 12 90", PAGE_SHADE)
                for (y in listOf(38, 56, 74)) path("M 19 $y L 63 $y", 0xCFE4F5, 2.4f)
                path("M 21 55 C 26 40 36 38 35 48 C 34 57 25 57 28 52 C 32 45 38 46 39 55 C 41 58 45 52 48 47", CORAL, 4f)
                path("M 44 66 L 80 14 L 92 22 L 57 75", SUN); path("M 50.5 70.5 L 86 18 L 92 22 L 57 75", SUN_DARK)
                path("M 80 14 L 84 8 Q 91 6 95 12 Q 98 15 96 17 L 92 22 L 80 14", CORAL)
                path("M 44 66 L 57 75 L 43 82 L 44 66", 0xF4D3A8); path("M 43.4 75.5 L 48.5 79.2 L 43 82 L 43.4 75.5", INK)
            }
            Topic.CREATIVITY -> {
                path("M 50 14 C 78 12 94 32 90 54 C 88 68 74 66 67 66 C 58 66 58 74 62 80 C 65 87 58 90 48 89 C 22 88 8 70 10 48 C 12 28 28 15 50 14", 0xE7C295)
                path("M 10 50 C 11 72 26 88 48 89 C 58 90 65 87 62 80 C 60 84 54 84 48 83 C 28 82 14 70 10 50", 0xC99A67)
                oval(32f, 38f, 8f, 8f, CORAL); oval(54f, 28f, 8f, 8f, SUN); oval(75f, 39f, 7.5f, 7.5f, LEAF); oval(26f, 58f, 7.5f, 7.5f, SKY); oval(39f, 74f, 6.5f, 6.5f, PLUM)
                for ((x, y) in listOf(29.5f to 35f, 51.5f to 25f, 72.5f to 36f, 23.5f to 55f, 37f to 72f)) oval(x, y, 2.2f, 1.8f, WHITE)
                path("M 57 60 L 86 88", 0x9A6B45, 6f); path("M 52 55 L 60 63", 0xB9C2CC, 8f); path("M 42 44 Q 52 44 57 54 L 52 60 Q 42 56 42 44", CORAL_DARK)
            }
        }
    }.marks

    private fun Drawing.star(x: Float, y: Float, r: Float, color: Int, shade: Int) {
        fun corners(cx: Float, cy: Float) = List(10) { i -> Math.toRadians(36.0 * i - 90).let { a -> (if (i % 2 == 0) r else r * .5f).let { "${cx + it * cos(a).toFloat()} ${cy + it * sin(a).toFloat()}" } } }
        fun star(cx: Float, cy: Float, c: Int) = corners(cx, cy).let { path("M ${it.joinToString(" L ")} L ${it[0]}", c) }
        star(x, y + r * .16f, shade); star(x, y, color)
    }

    /** A toy block with a darker lower edge. */
    private fun Drawing.block(x: Float, y: Float, s: Float, color: Int, dark: Int) {
        fun face(h: Float, c: Int) = path("M ${x + 5} $y L ${x + s - 5} $y Q ${x + s} $y ${x + s} ${y + 5} L ${x + s} ${y + h - 5} Q ${x + s} ${y + h} ${x + s - 5} ${y + h} L ${x + 5} ${y + h} Q $x ${y + h} $x ${y + h - 5} L $x ${y + 5} Q $x $y ${x + 5} $y", c)
        face(s + 2.5f, dark); face(s - 2f, color)
    }
}
