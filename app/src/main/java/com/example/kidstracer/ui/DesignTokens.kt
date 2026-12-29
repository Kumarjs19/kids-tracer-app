package com.example.kidstracer.ui

import kotlin.math.pow

/**
 * Design tokens as plain numbers (0xRRGGBB), so contrast can be unit-tested without a phone.
 * Palette follows the product review: warm ivory, coral actions, deep slate text, and one colour per subject.
 * Coral is #FF9570, a little lighter than the suggested #FF8B62, because slate text on #FF8B62 measures 4.27:1
 * and WCAG asks for 4.5:1; white text on coral would be only about 2:1, so buttons use slate text.
 */
object DesignTokens {
    const val IVORY = 0xFFF8EC
    const val SLATE = 0x35445D
    const val CORAL = 0xFF9570
    const val WHITE = 0xFFFFFF

    const val READING = 0xFFD84D   // sunshine yellow
    const val MATHS = 0x8FD18F     // fresh green
    const val SCIENCE = 0x8CC8F0   // sky blue
    const val CREATIVITY = 0xC9A6F0 // playful purple
    const val SUCCESS = 0x2E7D32
    const val ENCOURAGE = 0xB45309 // warm amber for "let's look again"; never red

    /** Stars for what a child can do, and those still to come. Dark enough on every colour a letter's tile can have. */
    const val STAR = 0x643500
    const val STAR_TO_COME = 0x5F5747
    val TILES = listOf(0xEEEEEE, 0xE3F2FD, 0xFFF3E0, 0xFFF59D, 0xC8E6C9, 0x81C784)
    const val WARNING = 0xA63A00

    /** Smallest comfortable touch target for a child's primary action, in dp. */
    const val MIN_TOUCH_DP = 56

    /** Opacity of a subject colour on a card that is not available yet. */
    const val COMING_SOON_ALPHA = 0.35

    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(rgb: Int): Double =
        0.2126 * channel((rgb shr 16) and 0xFF) + 0.7152 * channel((rgb shr 8) and 0xFF) + 0.0722 * channel(rgb and 0xFF)

    /** Colour of [fg] drawn at [alpha] over [bg], as 0xRRGGBB. Used to test faded ("coming soon") cards. */
    fun blend(fg: Int, bg: Int, alpha: Double): Int {
        fun mix(shift: Int): Int {
            val f = (fg shr shift) and 0xFF; val b = (bg shr shift) and 0xFF
            return Math.round(f * alpha + b * (1 - alpha)).toInt()
        }
        return (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** WCAG contrast ratio between two colours, 1.0 to 21.0. */
    fun contrast(a: Int, b: Int): Double {
        val (hi, lo) = luminance(a).let { x -> luminance(b).let { y -> if (x >= y) x to y else y to x } }
        return (hi + 0.05) / (lo + 0.05)
    }
}
