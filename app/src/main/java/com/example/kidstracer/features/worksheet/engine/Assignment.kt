package com.example.kidstracer.features.worksheet.engine

enum class CaseMode(val label: String) {
    AS_TYPED("As typed"),
    UPPER("ABC"),
    LOWER("abc"),
    TITLE("Abc"),
    /** Single letters become a pair such as "Aa"; words use Title case. */
    PAIR("Aa pairs"),
}

enum class Ruling(val label: String) { FOUR_LINE("4-line"), THREE_LINE("3-line") }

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
)

enum class RowKind { MODEL, TRACE, BLANK }

data class ParseResult(val items: List<String>, val warnings: List<String>)
