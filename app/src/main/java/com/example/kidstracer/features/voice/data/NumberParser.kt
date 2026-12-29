package com.example.kidstracer.features.voice.data

/**
 * Turns what the recogniser heard into a whole number 0..9999, or null.
 *
 * Handles ASCII digits, Kannada digits, English words ("twenty one", "one hundred and five"),
 * Kannada number words (including colloquial and English-loanword spellings seen in the pilot
 * log, e.g. ಎಲ್ಡು, ನಾಲಕ್ಕು, ನಾಕು, ಫೈವ್, ಸೆವೆನ್) and Kannada tens with a unit (ಇಪ್ಪತ್ತೈದು).
 * Kannada spellings vary, so unknown forms fall back to prefix matching. A native speaker
 * should review the Kannada tables before release.
 */
object NumberParser {

    private val enUnits = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "to" to 2, "too" to 2, "three" to 3,
        "four" to 4, "for" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8,
        "ate" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
        "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
    )
    private val enTens = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )
    private const val HUNDRED = "hundred"

    /** Whole-word forms: colloquial spellings and English words written in Kannada script. */
    private val knExact = mapOf(
        "ಜೀರೋ" to 0, "ಝೀರೋ" to 0,
        "ಒನ್" to 1, "ವನ್" to 1, "ವನ" to 1, "ಒಂದ್" to 1,
        "ಟೂ" to 2, "ಟು" to 2, "ಎಲ್ಡು" to 2, "ಎಲ್ದು" to 2, "ಎರ್ಡು" to 2, "ಎರಡ್" to 2, "ಎರಡೂ" to 2,
        "ಥ್ರೀ" to 3, "ತ್ರೀ" to 3, "ಮೂರ್" to 3,
        "ಫೋರ್" to 4, "ಫಾರ್" to 4, "ನಾಲಕ್ಕು" to 4, "ನಾಲಕು" to 4, "ನಾಕು" to 4, "ನಾಲ್ಕ್" to 4, "ನಲಕ್ಕೂ" to 4, "ನಾಲ್ಕೂ" to 4,
        "ಫೈವ್" to 5, "ಅಯ್ದು" to 5, "ಐದ್" to 5, "ಐದೂ" to 5,
        "ಸಿಕ್ಸ್" to 6, "ಆರ್" to 6, "ಆರೂ" to 6,
        "ಸೆವೆನ್" to 7, "ಯೋಳು" to 7, "ಏಳೂ" to 7,
        "ಎಯ್ಟ್" to 8, "ಏಟ್" to 8, "ಎಂಟೂ" to 8,
        "ನೈನ್" to 9, "ಒಂಬತ್ತೂ" to 9,
        "ಟೆನ್" to 10, "ಹತ್ತೂ" to 10,
        "ಹನ್ನೊಂದು" to 11, "ಹನ್ನೆರಡು" to 12, "ಹದಿಮೂರು" to 13, "ಹದಿಮೂರ" to 13,
        "ಹದಿನಾಲ್ಕು" to 14, "ಹದಿನಾಲ್ಕ" to 14, "ಹದಿನೈದು" to 15, "ಹದಿನಾರು" to 16,
        "ಹದಿನೇಳು" to 17, "ಹದಿನೆಂಟು" to 18, "ಹತ್ತೊಂಬತ್ತು" to 19, "ಹತ್ತೊಂಭತ್ತು" to 19,
        "ನೂರು" to 100, "ನೂರ" to 100,
    )

    /** Tens stems (the word minus its final vowel sign) so "ಇಪ್ಪತ್ತ" + "ೈದು" = 25. */
    private val knTens = listOf(
        "ಇಪ್ಪತ್ತ" to 20, "ಮೂವತ್ತ" to 30, "ನಲವತ್ತ" to 40, "ನಲ್ವತ್ತ" to 40, "ಐವತ್ತ" to 50,
        "ಅರವತ್ತ" to 60, "ಎಪ್ಪತ್ತ" to 70, "ಎಂಬತ್ತ" to 80, "ಎಂಭತ್ತ" to 80, "ತೊಂಬತ್ತ" to 90,
    )
    private val knUnitTails = listOf(
        "ೊಂದು" to 1, "ೊಂದ" to 1, "ೆರಡು" to 2, "ೆರಡ" to 2, "ಮೂರು" to 3,
        "ನಾಲ್ಕು" to 4, "ನಾಲಕ್ಕು" to 4, "ೈದು" to 5, "ಾರು" to 6, "ೇಳು" to 7,
        "ೆಂಟು" to 8, "ೊಂಬತ್ತು" to 9,
    )

    /** Legacy prefix forms (ಒಂದು / ಒಂದ್ / ಒಂದಾ ...). Longer, more specific prefixes first. */
    private val knPrefix = listOf(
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

        // Kannada digits -> ASCII, then the first run of digits is the answer.
        val ascii = buildString {
            t.forEach { ch ->
                val i = knDigits.indexOf(ch)
                append(if (i >= 0) ('0' + i) else ch)
            }
        }
        Regex("\\d+").find(ascii)?.value?.let { run ->
            if (run.length <= 4) return run.toInt()
        }

        val tokens = t.split(Regex("[\\s,.!?\\-]+")).filter { it.isNotEmpty() }
        englishRun(tokens)?.let { return it }
        for (tok in tokens) kannadaToken(tok)?.let { return it }
        return null
    }

    // ── English ────────────────────────────────────────────────────────────────────

    private fun isEnglishNumberWord(w: String) =
        w in enUnits || w in enTens || w == HUNDRED || w == "and"

    /** First run of number words: composed ("twenty one") when valid, else its first word. */
    private fun englishRun(tokens: List<String>): Int? {
        val start = tokens.indexOfFirst { it in enUnits || it in enTens || it == HUNDRED }
        if (start < 0) return null
        var end = start
        while (end < tokens.size && isEnglishNumberWord(tokens[end])) end++
        val run = tokens.subList(start, end).filter { it != "and" }
        return composeEnglish(run) ?: first(run[0])
    }

    private fun first(w: String): Int? = enUnits[w] ?: enTens[w] ?: if (w == HUNDRED) 100 else null

    private fun composeEnglish(run: List<String>): Int? {
        if (run.size == 1) return first(run[0])
        val h = run.indexOf(HUNDRED)
        var hundreds = 0
        var rest = run
        if (h >= 0) {
            if (h != 1) return null
            val m = enUnits[run[0]] ?: return null
            if (m !in 1..9) return null
            hundreds = m * 100
            rest = run.subList(2, run.size)
            if (rest.isEmpty()) return hundreds
        }
        return composeUnderHundred(rest)?.let { hundreds + it }
    }

    private fun composeUnderHundred(r: List<String>): Int? = when (r.size) {
        1 -> first(r[0])
        2 -> {
            val t = enTens[r[0]]
            val u = enUnits[r[1]]
            if (t != null && u != null && u in 1..9) t + u else null
        }
        else -> null
    }

    // ── Kannada ────────────────────────────────────────────────────────────────────

    private fun kannadaToken(tok: String): Int? {
        knExact[tok]?.let { return it }
        for ((stem, value) in knTens) {
            if (!tok.startsWith(stem)) continue
            val rest = tok.removePrefix(stem)
            if (rest == "ು" || rest.isEmpty()) return value
            knUnitTails.firstOrNull { (tail, _) -> rest.startsWith(tail) }?.let { return value + it.second }
            return value // tens word with an ending we do not recognise
        }
        return knPrefix.firstOrNull { (w, _) -> tok.startsWith(w) }?.second
    }
}
