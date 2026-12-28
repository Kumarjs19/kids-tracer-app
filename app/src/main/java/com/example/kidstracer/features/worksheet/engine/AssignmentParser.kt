package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.PatternGlyphs

/**
 * Turns free text into practice items.
 *
 *   "A-Z" / "a-z"   letter ranges            "1-10"  number ranges (up to 100)
 *   "CAT DOG, sun"  words (separate by space, comma, semicolon or new line)
 *   "#cursive-words:cat+sun"  words in joined cursive
 *
 * Only characters the stroke data can draw (A-Z, a-z, 0-9) are accepted. Anything else
 * is reported in [ParseResult.warnings] instead of silently dropped.
 */
object AssignmentParser {
    const val MAX_ITEMS = 60
    const val MAX_WORD_LENGTH = 12

    private val SPLIT = Regex("[\\s,;]+")
    private val LETTER_RANGE = Regex("^([A-Za-z])-([A-Za-z])$")
    private val NUMBER_RANGE = Regex("^(\\d{1,3})-(\\d{1,3})$")
    private val DRAWABLE = Regex("^[A-Za-z0-9]+$")

    fun parse(input: String, caseMode: CaseMode = CaseMode.AS_TYPED): ParseResult {
        val items = ArrayList<String>()
        val warnings = ArrayList<String>()

        fun add(s: String) {
            if (items.size >= MAX_ITEMS) return
            items += s
        }

        for (token in input.trim().split(SPLIT).filter { it.isNotEmpty() }) {
            val lr = LETTER_RANGE.matchEntire(token)
            val nr = NUMBER_RANGE.matchEntire(token)
            when {
                token.startsWith("#cursive:", ignoreCase = true) -> {
                    val (chars, w) = CursiveGlyphs.pick(token.substring("#cursive:".length))
                    chars.forEach { add(it.toString()) }
                    warnings += w
                    if (chars.isEmpty() && w.isEmpty()) warnings += "'$token' has no letters after the colon."
                }
                token.startsWith(CursiveGlyphs.WORDS, ignoreCase = true) ->
                    for (word in CursiveGlyphs.words(token.substring(CursiveGlyphs.WORDS.length))) {
                        val letters = applyCase(word, caseMode).map { CursiveGlyphs.charFor(it) }
                        when {
                            null in letters -> warnings += "'$word' has characters that cannot be written in cursive (only A-Z and a-z)."
                            word.length > MAX_WORD_LENGTH -> warnings += tooLong(word)
                            else -> add(letters.joinToString(""))
                        }
                    }
                token.startsWith("#") -> {
                    val chars = PatternGlyphs.expand(token.drop(1).lowercase()) ?: CursiveGlyphs.expand(token.drop(1).lowercase())
                    if (chars == null) {
                        warnings += "'$token' is not a pattern. Try #lines, #curves, #shapes, #cursive or one of: " +
                            PatternGlyphs.names.joinToString(", ") { "#$it" } + "."
                    } else chars.forEach { add(it.toString()) }
                }
                lr != null -> {
                    val a = lr.groupValues[1][0]
                    val b = lr.groupValues[2][0]
                    if (a.isUpperCase() != b.isUpperCase()) {
                        warnings += "'$token': use both capitals (A-Z) or both small letters (a-z)."
                    } else if (a > b) {
                        warnings += "'$token': the range goes backwards."
                    } else {
                        for (c in a..b) add(c.toString())
                    }
                }
                nr != null -> {
                    val a = nr.groupValues[1].toInt()
                    val b = nr.groupValues[2].toInt()
                    when {
                        a > b -> warnings += "'$token': the range goes backwards."
                        b > 100 -> warnings += "'$token': numbers above 100 are not supported."
                        else -> for (n in a..b) add(n.toString())
                    }
                }
                DRAWABLE.matches(token) ->
                    if (token.length > MAX_WORD_LENGTH) {
                        warnings += tooLong(token)
                    } else add(token)
                else -> warnings += unsupported(token)
            }
        }
        if (items.size >= MAX_ITEMS) warnings += "Only the first $MAX_ITEMS items are used."
        return ParseResult(items.map { applyCase(it, caseMode) }, warnings)
    }

    private fun tooLong(word: String) = "'$word' is longer than $MAX_WORD_LENGTH letters and was skipped."

    private fun unsupported(token: String): String {
        val kannada = token.any { it in '\u0C80'..'\u0CFF' }
        return if (kannada) {
            "'$token': Kannada tracing arrives after the teacher review of stroke order."
        } else {
            "'$token' has characters that cannot be traced yet (only A-Z, a-z and 0-9)."
        }
    }

    fun applyCase(item: String, mode: CaseMode): String = when (mode) {
        CaseMode.AS_TYPED -> item
        CaseMode.UPPER -> item.uppercase()
        CaseMode.LOWER -> item.lowercase()
        CaseMode.TITLE -> title(item)
        CaseMode.PAIR -> if (item.length == 1 && item[0].isLetter()) item.uppercase() + item.lowercase() else title(item)
    }

    private fun title(s: String) =
        if (s.isEmpty() || !s[0].isLetter()) s else s[0].uppercaseChar() + s.substring(1).lowercase()
}
