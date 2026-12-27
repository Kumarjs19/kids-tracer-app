package com.example.kidstracer.features.progress

/** Plain-text progress report a parent or teacher can share (WhatsApp, email). Pure function. */
object ProgressReport {
    private val opNames = mapOf("ADD" to "Addition", "SUB" to "Subtraction", "MUL" to "Multiplication", "DIV" to "Division")

    fun text(studentName: String, s: StudentSummary): String = buildString {
        appendLine("Kids Tracer progress – $studentName")
        appendLine("Practice sessions: ${s.totalSessions}   Day streak: ${s.streakDays}")
        appendLine("Last 7 days (oldest to today): ${s.last7Days.joinToString(" ")}")
        if (s.traced.isNotEmpty()) {
            appendLine()
            appendLine("Tracing: " + s.traced.take(12).joinToString(", ") { "${it.first} ×${it.second}" })
        }
        if (s.quizOverall.total > 0) {
            appendLine()
            appendLine("Maths quiz: ${s.quizOverall.percent}% right first time (${s.quizOverall.correct}/${s.quizOverall.total})")
            s.quizByOp.toSortedMap().forEach { (op, sc) ->
                appendLine("  ${opNames[op] ?: op}: ${sc.percent}% (${sc.correct}/${sc.total})")
            }
        }
        if (s.abacus.total > 0) appendLine("Abacus: ${s.abacus.percent}% (${s.abacus.correct}/${s.abacus.total})")
        if (s.needsPractice.isNotEmpty()) {
            appendLine()
            appendLine("Needs more practice: " + s.needsPractice.joinToString(", ") { opNames[it] ?: it })
        }
    }.trimEnd()
}
