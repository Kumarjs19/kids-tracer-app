package com.example.kidstracer.features.accounts

import com.example.kidstracer.features.progress.Student
import kotlin.math.roundToInt

data class LetterStat(val ch: Char, val attempts: Int, val avgScore: Int)

/** What a teacher or parent can learn about one child from their submitted assignments. */
data class StudentInsight(
    val studentId: String,
    val assigned: Int,
    val submitted: Int,
    val waitingForReview: Int,
    val late: Int,
    /** Average of the marks that count; -1 when nothing is submitted. */
    val avgScore: Int,
    val latestScore: Int,
    /** Later half's average minus the earlier half's, or 0 with fewer than two submissions. */
    val trend: Int,
    /** Letters averaging under [WEAK_BELOW], weakest first (at most 6). */
    val weakLetters: List<LetterStat>,
    /** The tips that come up most often, up to three. */
    val topTips: List<String>,
    val lastActiveMs: Long,
)

object Analytics {
    const val WEAK_BELOW = 70

    fun forStudent(student: Student, assignments: List<ClassAssignment>, submissions: List<Submission>): StudentInsight {
        val mine = assignments.filter { it.appliesTo(student) }
        val subs = submissions.filter { it.studentId == student.id }.sortedBy { it.submittedMs }
        // Only the latest submission per assignment counts towards averages.
        val latest = subs.groupBy { it.assignmentId }.values.map { it.last() }.sortedBy { it.submittedMs }
        val scores = latest.filter { it.marked }.map { it.finalScore }
        val half = scores.size / 2
        val trend = if (scores.size < 2) 0 else
            (scores.drop(half).average() - scores.take(half).average()).roundToInt()

        val letters = latest.flatMap { it.items }.flatMap { it.chars }.groupBy { it.ch }
            .map { (ch, list) -> LetterStat(ch, list.size, list.map { it.score }.average().roundToInt()) }
            .filter { it.avgScore < WEAK_BELOW }.sortedBy { it.avgScore }.take(6)

        val tips = latest.flatMap { it.items }.flatMap { it.chars }.flatMap { it.tips }
            .filter { it != "Lovely tracing!" }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(3).map { it.key }

        val byId = mine.associateBy { it.id }
        return StudentInsight(
            studentId = student.id,
            assigned = mine.size,
            submitted = latest.count { it.assignmentId in byId },
            waitingForReview = latest.count { !it.reviewed },
            late = latest.count { s -> byId[s.assignmentId]?.let { s.isLate(it) } == true },
            avgScore = if (scores.isEmpty()) -1 else scores.average().roundToInt(),
            latestScore = scores.lastOrNull() ?: -1,
            trend = trend,
            weakLetters = letters,
            topTips = tips,
            lastActiveMs = subs.lastOrNull()?.submittedMs ?: 0L,
        )
    }

    /** One line per student for a class overview. [grade] blank means everyone. */
    fun classRows(students: List<Student>, assignments: List<ClassAssignment>, submissions: List<Submission>, grade: String = ""): List<Pair<Student, StudentInsight>> =
        students.filter { grade.isBlank() || it.grade.equals(grade, ignoreCase = true) }
            .map { it to forStudent(it, assignments, submissions) }
            .sortedWith(compareBy({ it.second.avgScore < 0 }, { it.second.avgScore }))   // needing most help first
}
