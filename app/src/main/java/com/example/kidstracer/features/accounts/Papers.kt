package com.example.kidstracer.features.accounts

import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.worksheet.engine.SheetOwner

/** Which papers of an assignment a teacher takes out to share. */
enum class PaperPick(val label: String) {
    FIRST("First try"), LATEST("Newest try"), ALL("Every try"), EMPTY("Empty worksheet");

    /** The papers of one child, oldest first. An empty worksheet needs none. */
    fun of(subs: List<Submission>, assignmentId: String, studentId: String): List<Submission> {
        val mine = subs.filter { it.assignmentId == assignmentId && it.studentId == studentId }.sortedBy { it.submittedMs }
        return when (this) { FIRST -> mine.take(1); LATEST -> mine.takeLast(1); ALL -> mine; EMPTY -> emptyList() }
    }
}

object Papers {
    /** What stands at the top of a child's sheet. Whatever is missing in the profile stays an empty line to write on. */
    fun owner(s: Student, date: String = "") = SheetOwner(s.name, s.grade, s.school, date)

    /** A file name that every phone and mail program takes: "Cursive words - Asha.pdf". */
    fun fileName(title: String, who: String): String {
        fun clean(t: String) = t.map { if (it.isLetterOrDigit() || Character.getType(it).let { k -> k == Character.NON_SPACING_MARK.toInt() || k == Character.COMBINING_SPACING_MARK.toInt() }) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ").take(40).trim()
        return listOf(clean(title).ifEmpty { "Worksheet" }, clean(who)).filter { it.isNotEmpty() }.joinToString(" - ") + ".pdf"
    }

    /** The words of a mail to a parent. It is only about this one child. */
    fun mail(title: String, s: Student, pick: PaperPick): String =
        if (pick == PaperPick.EMPTY) "Hello,\n\nhere is the worksheet \"$title\" for ${s.name}." else "Hello,\n\nhere is what ${s.name} wrote for \"$title\"."
}
