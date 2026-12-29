package com.example.kidstracer.features.accounts

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.Student

/** Where one assignment stands for one child. */
enum class WorkState(val label: String) { OVERDUE("Overdue"), TO_DO("To do"), WAITING("With the teacher"), CHECKED("Checked") }

data class WorkStep(val atMs: Long, val text: String)

/** One assignment of one child, with everything that has happened to it, oldest first. */
data class WorkLine(val assignment: ClassAssignment, val state: WorkState, val late: Boolean, val latest: Submission?, val steps: List<WorkStep>) {
    val sent get() = latest != null
}

/** What a parent sees: how much is done, how much is still to do, and when things happened. */
data class WorkBoard(val lines: List<WorkLine>) {
    fun count(s: WorkState) = lines.count { it.state == s }
    val sent get() = lines.count { it.sent }
    val pending get() = lines.size - sent

    companion object {
        fun of(student: Student, assignments: List<ClassAssignment>, submissions: List<Submission>, now: Long): WorkBoard {
            val mine = submissions.filter { it.studentId == student.id }.sortedBy { it.submittedMs }.groupBy { it.assignmentId }
            return WorkBoard(assignments.filter { it.appliesTo(student) }.map { line(it, mine[it.id].orEmpty(), now) }
                .sortedWith(compareBy<WorkLine> { it.state }.thenBy { if (it.sent || it.assignment.dueMs == 0L) Long.MAX_VALUE else it.assignment.dueMs }.thenByDescending { it.latest?.submittedMs ?: it.assignment.createdMs }))
        }

        private fun line(a: ClassAssignment, tries: List<Submission>, now: Long): WorkLine {
            val last = tries.lastOrNull()
            val state = when {
                last == null -> if (a.dueMs in 1 until now) WorkState.OVERDUE else WorkState.TO_DO
                last.reviewed -> WorkState.CHECKED
                else -> WorkState.WAITING
            }
            val steps = listOf(WorkStep(a.createdMs, "Given")) + tries.flatMapIndexed { n, s ->
                listOf(WorkStep(s.submittedMs, (if (n == 0) "Sent" else "Sent again") + if (s.isLate(a)) ", late" else "")) +
                    if (s.reviewed && s.reviewedMs > 0) listOf(WorkStep(s.reviewedMs, "Checked by the teacher")) else emptyList()
            }
            return WorkLine(a, state, last?.isLate(a) == true, last, steps.sortedBy { it.atMs })
        }
    }
}

/** How a class is doing with one assignment. */
data class AssignmentCount(val assignment: ClassAssignment, val given: Int, val sent: Int, val checked: Int, val overdue: Int, val missing: List<Student>)

/** The numbers at the top of the teacher's page. Every number counts one child with one assignment. */
data class ClassBoard(val students: Int, val given: Int, val sent: Int, val waiting: Int, val checked: Int, val overdue: Int, val late: Int, val assignments: List<AssignmentCount>) {
    val pending get() = given - sent

    companion object {
        fun of(students: List<Student>, assignments: List<ClassAssignment>, submissions: List<Submission>, now: Long, grade: String = ""): ClassBoard {
            val some = students.filter { grade.isBlank() || it.grade.equals(grade, ignoreCase = true) }
            val boards = some.associateWith { WorkBoard.of(it, assignments, submissions, now) }
            val lines = boards.values.flatMap { it.lines }
            fun n(s: WorkState) = lines.count { it.state == s }
            return ClassBoard(some.size, lines.size, lines.count { it.sent }, n(WorkState.WAITING), n(WorkState.CHECKED), n(WorkState.OVERDUE), lines.count { it.late },
                assignments.mapNotNull { a ->
                    val its = boards.mapNotNull { (s, b) -> b.lines.firstOrNull { it.assignment.id == a.id }?.let { s to it } }
                    if (its.isEmpty()) null else AssignmentCount(a, its.size, its.count { it.second.sent }, its.count { it.second.state == WorkState.CHECKED }, its.count { it.second.state == WorkState.OVERDUE }, its.filter { !it.second.sent }.map { it.first })
                })
        }
    }
}

/** One piece of news about an assignment. */
data class Notice(val atMs: Long, val text: String)

/** News for one reader, made from the assignments themselves, so nothing can go missing or be told twice. */
object Notices {
    private const val DAY = 24L * 60 * 60 * 1000
    const val MOST = 20

    fun forStudent(b: WorkBoard, now: Long): List<Notice> = tell(b, now, "You")

    fun forParent(name: String, b: WorkBoard, now: Long): List<Notice> = tell(b, now, name)

    private fun tell(b: WorkBoard, now: Long, who: String): List<Notice> = b.lines.flatMap { l ->
        val a = l.assignment; val t = "“${a.spec.title}”"
        l.steps.map { s ->
            Notice(s.atMs, when {
                s.text == "Given" -> "📚 New assignment: $t."
                s.text.startsWith("Checked") -> "✅ The teacher checked $t."
                else -> "📤 $who sent $t" + s.text.removePrefix("Sent") + "."
            })
        } + when {
            l.state == WorkState.OVERDUE -> listOf(Notice(a.dueMs, "⏰ $t is overdue."))
            l.state == WorkState.TO_DO && a.dueMs > 0 && a.dueMs - now < DAY -> listOf(Notice(maxOf(a.createdMs, a.dueMs - DAY), "⏰ $t is due soon."))
            else -> emptyList()
        }
    }.newest()

    fun forTeacher(students: List<Student>, assignments: List<ClassAssignment>, submissions: List<Submission>, now: Long): List<Notice> = students.flatMap { s ->
        WorkBoard.of(s, assignments, submissions, now).lines.flatMap { l ->
            val t = "“${l.assignment.spec.title}”"
            l.steps.filter { it.text.startsWith("Sent") }.map { Notice(it.atMs, "📤 ${s.name} sent $t" + it.text.removePrefix("Sent") + ".") } +
                if (l.state == WorkState.OVERDUE) listOf(Notice(l.assignment.dueMs, "⏰ ${s.name} has not sent $t.")) else emptyList()
        }
    }.newest()

    private fun List<Notice>.newest() = sortedByDescending { it.atMs }.take(MOST)
}

/** Remembers for each reader up to when they have seen the news. */
class NoticeBook(private val store: KeyValueStore) {
    fun seen(reader: String): Long = store.getString(KEY + reader)?.toLongOrNull() ?: 0L
    fun saw(reader: String, news: List<Notice>) { news.maxOfOrNull { it.atMs }?.let { if (it > seen(reader)) store.putString(KEY + reader, it.toString()) } }
    fun fresh(reader: String, news: List<Notice>): Int = seen(reader).let { t -> news.count { it.atMs > t } }

    fun forget(studentId: String) { store.remove(KEY + student(studentId)); store.remove(KEY + parent(studentId)) }

    companion object {
        const val KEY = "notices_seen_v1_"
        const val TEACHER = "teacher"
        fun student(id: String) = "student_$id"
        fun parent(id: String) = "parent_$id"
    }
}
