package com.example.kidstracer.features.progress

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

enum class Activity(val label: String) { TRACE("Tracing"), QUIZ("Maths quiz"), ABACUS("Abacus"), LESSON("Lesson") }

data class Student(
    val id: String,
    val name: String,
    val grade: String = "",
    val school: String = "",
    /** Any well-formed address is accepted; it is not verified yet (sign-in comes with the server). */
    val email: String = "",
)

data class ProfileResult(val student: Student?, val error: String?)

/**
 * One finished piece of practice. For quizzes [key] is the operation (ADD, SUB, MUL, DIV);
 * for tracing it is the letter/word; for the abacus it is MAKE or READ; for a guided lesson it is the item id.
 */
data class Record(
    val timestampMs: Long,
    val studentId: String,
    val activity: Activity,
    val key: String,
    val correct: Int,
    val total: Int,
)

/** Everything stays on this phone, in SharedPreferences. No child data is sent anywhere. */
class ProgressRepository(
    private val store: KeyValueStore,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { java.util.UUID.randomUUID().toString().take(8) },
) {
    fun students(): List<Student> {
        val list = decodeStudents(store.getString(K_STUDENTS))
        if (list.isNotEmpty()) return list
        val first = Student(newId(), "Student 1")
        store.putString(K_STUDENTS, encodeStudents(listOf(first)))
        store.putString(K_CURRENT, first.id)
        return listOf(first)
    }

    fun current(): Student {
        val all = students()
        val id = store.getString(K_CURRENT)
        return all.firstOrNull { it.id == id } ?: all.first().also { store.putString(K_CURRENT, it.id) }
    }

    /** Sets the class/grade used by teachers to assign work (e.g. "Grade 1"). */
    fun setGrade(id: String, grade: String) {
        val clean = grade.trim().take(16)
        store.putString(K_STUDENTS, encodeStudents(students().map { if (it.id == id) it.copy(grade = clean) else it }))
    }

    fun select(id: String) {
        if (students().any { it.id == id }) store.putString(K_CURRENT, id)
    }

    fun addStudent(name: String): Student? {
        val clean = name.trim().take(24)
        if (clean.isEmpty() || students().size >= MAX_STUDENTS) return null
        if (students().any { it.name.equals(clean, ignoreCase = true) }) return null
        val s = Student(newId(), clean)
        store.putString(K_STUDENTS, encodeStudents(students() + s))
        store.putString(K_CURRENT, s.id)
        return s
    }

    /**
     * Creates ([id] null) or edits a full profile. Does not change who is practising.
     * Names are unique per phone; the email is optional but must look like an address.
     */
    fun saveProfile(id: String?, name: String, grade: String, school: String, email: String): ProfileResult {
        val n = name.trim().take(24)
        val e = email.trim().take(60)
        val all = students()
        if (n.isEmpty()) return ProfileResult(null, "Please enter a name.")
        if (all.any { it.id != id && it.name.equals(n, ignoreCase = true) }) return ProfileResult(null, "A student with this name already exists.")
        if (e.isNotEmpty() && !EMAIL.matches(e)) return ProfileResult(null, "That email address does not look right.")
        val clean = Student(id ?: newId(), n, grade.trim().take(16), school.trim().take(40), e)
        if (id == null) {
            if (all.size >= MAX_STUDENTS) return ProfileResult(null, "This phone holds up to $MAX_STUDENTS students.")
            store.putString(K_STUDENTS, encodeStudents(all + clean))
        } else {
            if (all.none { it.id == id }) return ProfileResult(null, "That student no longer exists.")
            store.putString(K_STUDENTS, encodeStudents(all.map { if (it.id == id) clean else it }))
        }
        return ProfileResult(clean, null)
    }

    /** Removes a student and their records. After the last one, the phone starts again with a new, empty student. */
    fun deleteStudent(id: String): Boolean {
        val all = students()
        if (all.none { it.id == id }) return false
        store.putString(K_STUDENTS, encodeStudents(all.filterNot { it.id == id }))
        store.putString(K_RECORDS, encodeRecords(records().filterNot { it.studentId == id }))
        if (store.getString(K_CURRENT) == id) store.putString(K_CURRENT, students().first().id)
        return true
    }

    fun record(activity: Activity, key: String, correct: Int, total: Int, studentId: String = current().id) {
        if (total <= 0) return
        val rec = Record(now(), studentId, activity, key, correct.coerceIn(0, total), total)
        val all = (records() + rec).takeLast(MAX_RECORDS)
        store.putString(K_RECORDS, encodeRecords(all))
    }

    fun records(studentId: String? = null): List<Record> =
        decodeRecords(store.getString(K_RECORDS)).filter { studentId == null || it.studentId == studentId }

    fun clearRecords(studentId: String) {
        store.putString(K_RECORDS, encodeRecords(records().filterNot { it.studentId == studentId }))
    }

    companion object {
        const val MAX_STUDENTS = 40
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        const val MAX_RECORDS = 5000
        internal const val K_STUDENTS = "students_v1"
        internal const val K_CURRENT = "current_student"
        internal const val K_RECORDS = "records_v1"

        fun encodeStudents(l: List<Student>): String = JSONArray().also { a ->
            l.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("g", it.grade).put("sc", it.school).put("em", it.email)) }
        }.toString()

        fun decodeStudents(json: String?): List<Student> = safeArray(json, ::student)

        /** Fails when the entry is broken. */
        internal fun student(o: JSONObject) = Student(o.getString("id"), o.getString("name"), o.optString("g", ""), o.optString("sc", ""), o.optString("em", ""))

        fun encodeRecords(l: List<Record>): String = JSONArray().also { a ->
            l.forEach {
                a.put(JSONObject().put("t", it.timestampMs).put("s", it.studentId).put("a", it.activity.name)
                    .put("k", it.key).put("c", it.correct).put("n", it.total))
            }
        }.toString()

        fun decodeRecords(json: String?): List<Record> = safeArray(json, ::readRecord)

        /** Fails when the entry is broken. */
        internal fun readRecord(o: JSONObject) = Record(
            timestampMs = o.getLong("t"), studentId = o.getString("s"),
            activity = Activity.valueOf(o.getString("a")), key = o.getString("k"),
            correct = o.getInt("c"), total = o.getInt("n"),
        )

        private fun <T> safeArray(json: String?, f: (JSONObject) -> T): List<T> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val a = JSONArray(json)
                (0 until a.length()).mapNotNull { runCatching { f(a.getJSONObject(it)) }.getOrNull() }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
}
