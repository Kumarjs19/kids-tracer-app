package com.example.kidstracer.features.feedback

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where a letter stands and how big it is, next to the grey one. It is told to grown-ups only and does not change the score:
 * how much of it matters has not been compared with what teachers say.
 */
object Neatness {
    /** Smaller differences than this, in stroke units of 100 for the whole line, are not worth a word. */
    private const val SHIFT = 5f
    private const val SIZE = .12f

    /** Null when nothing was written. */
    fun of(glyph: Glyph, drags: List<List<Pt>>): String? {
        val ink = drags.filter { it.size > 1 }.flatten(); val grey = glyph.strokes.flatMap { it.polyline }
        if (ink.size < 2 || grey.isEmpty()) return null
        fun high(p: List<Pt>) = p.maxOf { it.y } - p.minOf { it.y }
        fun wide(p: List<Pt>) = p.maxOf { it.x } - p.minOf { it.x }
        val up = grey.maxOf { it.y } - ink.maxOf { it.y }
        val right = (ink.maxOf { it.x } + ink.minOf { it.x } - grey.maxOf { it.x } - grey.minOf { it.x }) / 2
        val said = buildList {
            if (abs(up) >= SHIFT) add("ends ${abs(up).roundToInt()}% of the line height too ${if (up > 0) "high" else "low"}")
            if (abs(right) >= SHIFT) add("stands too far to the ${if (right > 0) "right" else "left"}")
            // A flat or a very thin letter has no height or width to compare.
            val tall = if (high(grey) > 15f) high(ink) / high(grey) - 1 else 0f
            val broad = if (wide(grey) > 15f) wide(ink) / wide(grey) - 1 else 0f
            if (abs(tall) >= SIZE) add("${(abs(tall) * 100).roundToInt()}% too ${if (tall > 0) "tall" else "short"}")
            if (abs(broad) >= SIZE) add("${(abs(broad) * 100).roundToInt()}% too ${if (broad > 0) "wide" else "narrow"}")
        }
        return if (said.isEmpty()) "Place and size: like the grey letter" else "Place and size: " + said.joinToString(", ")
    }
}
