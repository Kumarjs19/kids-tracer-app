package com.example.kidstracer.features.progress

import com.example.kidstracer.features.learning.LessonSummary

/** Plain-text progress report a parent or teacher can share (WhatsApp, email). Pure function. */
object ProgressReport {
    private val opNames = mapOf("ADD" to "Addition", "SUB" to "Subtraction", "MUL" to "Multiplication", "DIV" to "Division")

    fun text(studentName: String, s: StudentSummary, lessons: LessonSummary? = null): String = buildString {
        appendLine("Kids Tracer progress – $studentName")
        appendLine("Practice sessions: ${s.totalSessions}   Day streak: ${s.streakDays}")
        appendLine("Last 7 days (oldest to today): ${s.last7Days.joinToString(" ")}")
        if (lessons != null && lessons.started) {
            appendLine()
            appendLine("Lessons:")
            lessons.journeys.filter { it.met > 0 }.forEach { appendLine("  ${it.title}: ${it.met} of ${it.total} met, ${it.mastered} mastered, ${it.traced} traced") }
            if (lessons.answered > 0) appendLine("  Right first time: ${lessons.percent}% (${lessons.correct}/${lessons.answered}), hints used: ${lessons.hints}")
            lessons.skills.forEach { appendLine("  ${it.skill.label}: ${it.known} of ${it.practised} on their own, right first time ${it.correct}/${it.attempts}") }
            if (lessons.needsHelp.isNotEmpty()) appendLine("  Practise together: ${lessons.needsHelp.joinToString(", ")}")
        }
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
