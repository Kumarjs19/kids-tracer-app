package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.worksheet.data.CursiveGlyphs

enum class CaseMode(val label: String) {
    AS_TYPED("As typed"),
    UPPER("ABC"),
    LOWER("abc"),
    TITLE("Abc"),
    /** Single letters become a pair such as "Aa"; words use Title case. */
    PAIR("Aa pairs"),
}

/** Which guide lines a sheet shows. [grid] draws squares between the top and base lines. */
enum class Ruling(
    val label: String,
    val top: Boolean, val mid: Boolean, val base: Boolean, val descender: Boolean, val grid: Boolean = false,
) {
    FOUR_LINE("4-line", top = true, mid = true, base = true, descender = true),
    THREE_LINE("3-line", top = true, mid = true, base = true, descender = false),
    TWO_LINE("2-line", top = true, mid = false, base = true, descender = false),
    SINGLE_LINE("1-line", top = false, mid = false, base = true, descender = false),
    GRID("Grid", top = true, mid = false, base = true, descender = false, grid = true),
    PLAIN("Plain", top = false, mid = false, base = false, descender = false),
}

/** What the teacher/parent chose. Everything the sheet generator needs, nothing more. */
data class AssignmentSpec(
    val title: String = "Practice sheet",
    /** Raw text typed by the user, e.g. "A-Z", "CAT, DOG", "1-10". */
    val input: String = "",
    val caseMode: CaseMode = CaseMode.AS_TYPED,
    val ruling: Ruling = Ruling.FOUR_LINE,
    /** Rows of grey letters to trace after the model row. */
    val traceRows: Int = 2,
    /** Empty ruled rows to write on without help. */
    val blankRows: Int = 1,
    /** How many times a child traces each item on screen (set by parent/teacher). */
    val repeats: Int = 3,
    val showWordCue: Boolean = true,
    val showNameLine: Boolean = true,
    /** Letters to trace are dots to join instead of a grey line, on paper and on screen. */
    val dotted: Boolean = false,
    /** The assignment that this sheet belongs to. Unfinished work is kept for each one, also when two sheets look the same. */
    val workId: String = "",
) {
    /** What there is to write, in plain words: the codes for cursive are only for the app. */
    val readable: String get() = input.replace(CursiveGlyphs.WORDS, "").replace("#cursive:", "").replace("#cursive-", "cursive ").replace("#", "").replace('+', ' ') + if (caseMode == CaseMode.PAIR && input.startsWith("#cursive")) ", each as Aa" else ""
}

enum class RowKind { MODEL, TRACE, BLANK }

data class ParseResult(val items: List<String>, val warnings: List<String>)
