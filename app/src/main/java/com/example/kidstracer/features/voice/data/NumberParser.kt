package com.example.kidstracer.features.voice.data

/**
 * Turns what the recogniser heard into a number 0..20, or null.
 * Handles ASCII digits, Kannada digits, English words and Kannada words.
 * Kannada word forms vary (ಒಂದು/ಒಂದ್, ಎರಡು/ಎರಡ್), so we match on prefixes.
 */
object NumberParser {

    private val english = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "to" to 2, "too" to 2, "three" to 3,
        "four" to 4, "for" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8,
        "ate" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
    )

    /** Ordered so longer / more specific prefixes are tried first. */
    private val kannada = listOf(
        "ಒಂಬತ್ತು" to 9, "ಒಂಭತ್ತು" to 9, "ಒಂಬತ್ತ" to 9,
        "ಸೊನ್ನೆ" to 0,
        "ಒಂದು" to 1, "ಒಂದ" to 1,
        "ಎರಡು" to 2, "ಎರಡ" to 2,
        "ಮೂರು" to 3, "ಮೂರ" to 3,
        "ನಾಲ್ಕು" to 4, "ನಾಲ್ಕ" to 4, "ನಾಲ್" to 4,
        "ಐದು" to 5, "ಐದ" to 5,
        "ಆರು" to 6, "ಆರ" to 6,
        "ಏಳು" to 7, "ಏಳ" to 7,
        "ಎಂಟು" to 8, "ಎಂಟ" to 8,
        "ಹತ್ತು" to 10, "ಹತ್ತ" to 10,
    )

    private val knDigits = "೦೧೨೩೪೫೬೭೮೯"

    fun parse(text: String): Int? {
        val t = text.trim().lowercase()
        if (t.isEmpty()) return null

        // Normalise Kannada digits to ASCII, then look for a digit run.
        val ascii = buildString {
            t.forEach { ch ->
                val i = knDigits.indexOf(ch)
                append(if (i >= 0) ('0' + i) else ch)
            }
        }
        Regex("\\d{1,2}").find(ascii)?.value?.toIntOrNull()?.let { return it }

        val tokens = t.split(Regex("[\\s,.!?]+")).filter { it.isNotEmpty() }
        tokens.forEach { tok -> english[tok]?.let { return it } }
        tokens.forEach { tok ->
            kannada.firstOrNull { (w, _) -> tok.startsWith(w) }?.let { return it.second }
        }
        return null
    }
}
