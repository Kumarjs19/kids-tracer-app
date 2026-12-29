package com.example.kidstracer.features.accounts

import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * All six roles the product needs. Only the first three work on a single phone;
 * School, Admin and Super user need the cloud server (sign-in, many devices) which is not built yet.
 */
enum class Role(val label: String, val onThisPhone: Boolean) {
    STUDENT("Student", true),
    PARENT("Parent", true),
    TEACHER("Teacher", true),
    SCHOOL("School", false),
    ADMIN("Admin", false),
    SUPER_USER("Super user", false);

    val isAdult: Boolean get() = this != STUDENT
}

/** When a student may see the score and tips for a submitted assignment. */
enum class RevealMode(val label: String) {
    INSTANT("Right after submitting"),
    AFTER_REVIEW("Only after I review it"),
}

/** Work set by a teacher, for a whole grade and/or chosen students. */
data class ClassAssignment(
    val id: String,
    val spec: AssignmentSpec,
    val grade: String,
    val studentIds: List<String>,
    val createdMs: Long,
    val note: String,
    /** 0 means no due date. */
    val dueMs: Long = 0L,
    val reveal: RevealMode = RevealMode.INSTANT,
) {
    fun appliesTo(s: Student): Boolean =
        s.id in studentIds || (grade.isNotBlank() && grade.equals(s.grade, ignoreCase = true))

    fun targetLabel(students: List<Student>): String {
        val parts = mutableListOf<String>()
        if (grade.isNotBlank()) parts += grade
        studentIds.mapNotNull { id -> students.firstOrNull { it.id == id }?.name }.forEach { parts += it }
        return parts.joinToString(", ").ifEmpty { "nobody" }
    }
}

/** One traced letter, kept small: the rule-based result and a thinned copy of the child's strokes. */
data class CharResult(
    val ch: Char,
    val completed: Boolean,
    val score: Int,
    val onLinePct: Int,
    val coveragePct: Int,
    val tips: List<String>,
    val strokes: List<List<Pt>>,
)

data class ItemResult(val item: String, val chars: List<CharResult>) {
    val score: Int get() = if (chars.isEmpty()) 0 else Math.round(chars.map { it.score }.average().toFloat())
}

enum class ReviewStatus { NOT_STARTED, SUBMITTED, REVIEWED }

data class Submission(
    val id: String,
    val assignmentId: String,
    val studentId: String,
    val submittedMs: Long,
    val items: List<ItemResult>,
    val reviewed: Boolean = false,
    val comment: String = "",
    val teacherStars: Int = 0,
    /** The teacher's own mark 0..100, or -1 when they kept the automatic score. */
    val teacherScore: Int = -1,
    /** What was written on the worksheet pages, when the child chose the page. It has no automatic score. */
    val paper: List<List<SketchStroke>> = emptyList(),
    /** When the teacher last checked it. 0 when nobody has, or when it was checked before the app kept this. */
    val reviewedMs: Long = 0L,
) {
    /** False until somebody has marked a worksheet page. */
    val marked: Boolean get() = paper.isEmpty() || teacherScore >= 0

    /** The mark that counts: the teacher's if given, otherwise the automatic one. */
    val finalScore: Int get() = if (teacherScore >= 0) teacherScore else score

    fun isLate(a: ClassAssignment): Boolean = a.dueMs > 0 && submittedMs > a.dueMs

    /** Whether the student may see score, tips and the teacher's mark yet. */
    fun visibleToStudent(a: ClassAssignment): Boolean = a.reveal == RevealMode.INSTANT || reviewed

    val score: Int get() = if (items.isEmpty()) 0 else Math.round(items.map { it.score }.average().toFloat())

    /** Up to three tips, taken from the weakest letters first. */
    fun tips(): List<String> {
        val t = items.flatMap { it.chars }.sortedBy { it.score }.flatMap { it.tips }.filter { it != "Lovely tracing!" }.distinct().take(3)
        val missed = items.any { i -> i.chars.none { it.completed } }
        return t.ifEmpty { listOf(if (missed) "Some of the sheet is still to be traced." else "Lovely tracing!") }
    }
}

/** Teacher assignments and student submissions, kept on this phone. */
class ClassRepository(
    private val store: KeyValueStore,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { java.util.UUID.randomUUID().toString().take(8) },
) {
    fun assignments(): List<ClassAssignment> = decodeAssignments(store.getString(K_ASSIGN)).sortedByDescending { it.createdMs }

    /** Returns null when nobody is chosen (needs a grade or at least one student). */
    fun assign(
        spec: AssignmentSpec, grade: String, studentIds: List<String>, note: String,
        dueMs: Long = 0L, reveal: RevealMode = RevealMode.INSTANT,
    ): ClassAssignment? {
        val g = grade.trim().take(16)
        if (g.isEmpty() && studentIds.isEmpty()) return null
        if (spec.input.isBlank()) return null
        val a = ClassAssignment(newId(), spec, g, studentIds.distinct(), now(), note.trim().take(120), dueMs.coerceAtLeast(0L), reveal)
        store.putString(K_ASSIGN, encodeAssignments((assignments() + a).sortedBy { it.createdMs }.takeLast(MAX_ASSIGNMENTS)))
        return a
    }

    fun deleteAssignment(id: String) {
        store.putString(K_ASSIGN, encodeAssignments(assignments().filterNot { it.id == id }))
        store.putString(K_SUBS, encodeSubmissions(submissions().filterNot { it.assignmentId == id }))
    }

    fun forStudent(s: Student): List<ClassAssignment> = assignments().filter { it.appliesTo(s) }

    fun submissions(): List<Submission> = decodeSubmissions(store.getString(K_SUBS))

    fun submissionsFor(assignmentId: String, studentId: String): List<Submission> =
        submissions().filter { it.assignmentId == assignmentId && it.studentId == studentId }.sortedBy { it.submittedMs }

    fun status(assignmentId: String, studentId: String): ReviewStatus {
        val latest = submissionsFor(assignmentId, studentId).lastOrNull() ?: return ReviewStatus.NOT_STARTED
        return if (latest.reviewed) ReviewStatus.REVIEWED else ReviewStatus.SUBMITTED
    }

    fun submit(assignmentId: String, studentId: String, items: List<ItemResult>, paper: List<List<SketchStroke>> = emptyList()): Submission {
        val sub = Submission(newId(), assignmentId, studentId, now(), items, paper = paper.map { p -> p.map { it.copy(points = thin(listOf(it.points), 60).single()) } })
        store.putString(K_SUBS, encodeSubmissions(fit(submissions() + sub)))
        return sub
    }

    /** [score] is the teacher's own mark 0..100, or -1 to keep the automatic score. */
    fun review(submissionId: String, comment: String, stars: Int, score: Int = -1) {
        store.putString(K_SUBS, encodeSubmissions(submissions().map {
            if (it.id == submissionId) it.copy(
                reviewed = true, comment = comment.trim().take(COMMENT_MAX), teacherStars = stars.coerceIn(0, 3),
                teacherScore = if (score < 0) -1 else score.coerceAtMost(100), reviewedMs = now(),
            ) else it
        }))
    }

    fun pendingReviews(): List<Submission> = submissions().filter { !it.reviewed }.sortedBy { it.submittedMs }

    /** Removes a student's submissions (used when a student is removed). */
    fun removeStudent(studentId: String) {
        store.putString(K_SUBS, encodeSubmissions(submissions().filterNot { it.studentId == studentId }))
        store.putString(K_ASSIGN, encodeAssignments(assignments().map { it.copy(studentIds = it.studentIds - studentId) }))
    }

    companion object {
        const val MAX_ASSIGNMENTS = 100
        const val MAX_SUBMISSIONS = 120
        /** Letters in one comment. The PDF shows all of them. */
        const val COMMENT_MAX = 2000
        internal const val K_ASSIGN = "class_assignments_v1"
        internal const val K_SUBS = "class_submissions_v1"

        /**
         * Makes room by dropping the oldest work that was checked, then older tries that the same child has sent again since. The newest try
         * of a child is never dropped while it waits for the teacher, so what is kept can only grow to one page for each child and assignment.
         */
        internal fun fit(all: List<Submission>): List<Submission> {
            val newest = all.groupBy { it.assignmentId to it.studentId }.values.map { it.last().id }.toSet()
            val old = (all.filter { it.reviewed }.sortedBy { it.submittedMs } + all.filter { !it.reviewed && it.id !in newest }.sortedBy { it.submittedMs })
                .take((all.size - MAX_SUBMISSIONS).coerceAtLeast(0)).map { it.id }.toSet()
            return all.filter { it.id !in old }
        }

        /** Turns the rule-based result and the child's finger paths into the compact form stored with a submission. */
        /** [letters] is more than one for a joined word, whose long line needs more points to keep its shape. */
        fun charResult(fb: com.example.kidstracer.features.feedback.CharFeedback, drags: List<List<Pt>>, letters: Int = 1) =
            CharResult(fb.ch, fb.completed, fb.score, fb.onLinePct, fb.coveragePct, fb.tips, thin(drags, 40 * letters))

        /** Keeps at most [max] points per stroke, rounded to 0.1 stroke unit. */
        fun thin(strokes: List<List<Pt>>, max: Int = 40): List<List<Pt>> = strokes.map { s ->
            val step = if (s.size <= max) 1 else (s.size + max - 1) / max
            val kept = s.filterIndexed { i, _ -> i % step == 0 }.toMutableList()
            if (kept.last() != s.last()) kept += s.last()
            kept.map { Pt(Math.round(it.x * 10) / 10f, Math.round(it.y * 10) / 10f) }
        }

        fun encodeAssignments(l: List<ClassAssignment>): String = JSONArray().also { a ->
            l.forEach {
                a.put(JSONObject().put("id", it.id).put("spec", AssignmentStore.encode(listOf(it.spec)))
                    .put("grade", it.grade).put("students", JSONArray(it.studentIds))
                    .put("t", it.createdMs).put("note", it.note).put("due", it.dueMs).put("rv", it.reveal.name))
            }
        }.toString()

        fun decodeAssignments(json: String?): List<ClassAssignment> = safe(json, ::assignment)

        /** Fails when the entry is broken. */
        internal fun assignment(o: JSONObject): ClassAssignment {
            val ids = o.getJSONArray("students").let { arr -> (0 until arr.length()).map { arr.getString(it) } }
            return ClassAssignment(
                o.getString("id"), AssignmentStore.decode(o.getString("spec")).first(),
                o.optString("grade", ""), ids, o.getLong("t"), o.optString("note", ""),
                o.optLong("due", 0L), runCatching { RevealMode.valueOf(o.optString("rv", "INSTANT")) }.getOrDefault(RevealMode.INSTANT),
            )
        }

        fun encodeSubmissions(l: List<Submission>): String = JSONArray().also { a ->
            l.forEach { s ->
                a.put(JSONObject().put("id", s.id).put("a", s.assignmentId).put("s", s.studentId).put("t", s.submittedMs)
                    .put("r", s.reviewed).put("c", s.comment).put("ts", s.teacherStars).put("tm", s.teacherScore).put("rt", s.reviewedMs)
                    .put("paper", SavedWork.encodePages(s.paper))
                    .put("items", JSONArray().also { ia -> s.items.forEach { ia.put(encodeItem(it)) } }))
            }
        }.toString()

        fun decodeSubmissions(json: String?): List<Submission> = safe(json, ::submission)

        /** Fails when the entry is broken. */
        internal fun submission(o: JSONObject): Submission {
            val ia = o.getJSONArray("items")
            return Submission(
                o.getString("id"), o.getString("a"), o.getString("s"), o.getLong("t"),
                (0 until ia.length()).map { decodeItem(ia.getJSONObject(it)) },
                o.optBoolean("r", false), o.optString("c", ""), o.optInt("ts", 0), o.optInt("tm", -1),
                o.optJSONArray("paper")?.let(SavedWork::decodePages).orEmpty(), o.optLong("rt", 0L),
            )
        }

        /** The letters traced so far, by "item:letter", for a child who stops half way. */
        fun encodeResults(r: Map<String, CharResult>): String = JSONArray().also { a -> r.forEach { (k, c) -> a.put(encodeItem(ItemResult(k, listOf(c)))) } }.toString()
        fun decodeResults(s: String): Map<String, CharResult> = safe(s) { o -> decodeItem(o).let { it.item to it.chars.single() } }.toMap()

        fun encodeItem(i: ItemResult): JSONObject = JSONObject().put("item", i.item).put("chars", JSONArray().also { ca ->
            i.chars.forEach { c ->
                ca.put(JSONObject().put("ch", c.ch.toString()).put("ok", c.completed).put("sc", c.score)
                    .put("ol", c.onLinePct).put("cv", c.coveragePct).put("tips", JSONArray(c.tips))
                    .put("st", JSONArray().also { sa ->
                        c.strokes.forEach { s ->
                            sa.put(JSONArray().also { pa -> s.forEach { p -> pa.put(Math.round(p.x * 10)); pa.put(Math.round(p.y * 10)) } })
                        }
                    }))
            }
        })

        fun decodeItem(o: JSONObject): ItemResult {
            val ca = o.getJSONArray("chars")
            return ItemResult(o.getString("item"), (0 until ca.length()).map { ci ->
                val c = ca.getJSONObject(ci)
                val ta = c.getJSONArray("tips"); val sa = c.getJSONArray("st")
                CharResult(
                    c.getString("ch").first(), c.optBoolean("ok", true), c.getInt("sc"), c.optInt("ol", 0), c.optInt("cv", 0),
                    (0 until ta.length()).map { ta.getString(it) },
                    (0 until sa.length()).map { si ->
                        val pa = sa.getJSONArray(si)
                        (0 until pa.length() / 2).map { Pt(pa.getInt(2 * it) / 10f, pa.getInt(2 * it + 1) / 10f) }
                    },
                )
            })
        }

        /** Strings of items/chars may be edited by others; bad rows are skipped instead of crashing. */
        private fun <T> safe(json: String?, f: (JSONObject) -> T): List<T> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(json)
                (0 until a.length()).mapNotNull { runCatching { f(a.getJSONObject(it)) }.getOrNull() }
            } catch (e: Exception) { emptyList() }
        }
    }
}
