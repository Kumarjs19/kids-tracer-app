package com.example.kidstracer.features

import com.example.kidstracer.features.accounts.*
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.ui.AnswerRows
import com.example.kidstracer.ui.Fitter
import org.junit.Assert.*
import org.junit.Test

private class MapStore : KeyValueStore {
    val m = HashMap<String, Any>()
    override fun getString(key: String) = m[key] as? String
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = m[key] as? Int ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = m[key] as? Long ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class WorkBoardTest {
    private val day = 86_400_000L
    private val asha = Student("a", "Asha", "Grade 1"); private val ben = Student("b", "Ben", "Grade 1"); private val chitra = Student("c", "Chitra", "Grade 2")
    private val store = MapStore(); private var clock = day; private var ids = 0
    private val classes = ClassRepository(store, { clock }, { "id${ids++}" })
    private fun give(title: String, due: Long = 0L) = classes.assign(AssignmentSpec(title = title, input = "abc"), "Grade 1", emptyList(), "", due)!!
    private fun board(s: Student, now: Long) = WorkBoard.of(s, classes.assignments(), classes.submissions(), now)

    @Test fun aParentSeesWhatIsDoneToDoLateAndWhen() {
        val one = give("One", due = 3 * day); val two = give("Two", due = 2 * day); give("Three")
        clock = 2 * day; val s = classes.submit(one.id, "a", emptyList())
        clock = 4 * day; classes.review(s.id, "Good", 3)
        clock = 5 * day; classes.submit(two.id, "a", emptyList())
        val b = board(asha, 6 * day)
        assertEquals(2, b.sent); assertEquals(1, b.pending)
        assertEquals(listOf("Three", "Two", "One"), b.lines.map { it.assignment.spec.title })
        assertEquals(listOf(WorkState.TO_DO, WorkState.WAITING, WorkState.CHECKED), b.lines.map { it.state })
        assertEquals(listOf(false, true, false), b.lines.map { it.late })
        assertEquals(listOf(day to "Given", 2 * day to "Sent", 4 * day to "Checked by the teacher"), b.lines[2].steps.map { it.atMs to it.text })
        assertEquals("Sent, late", b.lines[1].steps.last().text)
        clock = 7 * day; classes.submit(one.id, "a", emptyList())
        assertEquals("a new try goes back to the teacher", WorkState.WAITING, board(asha, 8 * day).lines.first { it.assignment.id == one.id }.state)
        assertTrue(board(chitra, day).lines.isEmpty())
    }

    @Test fun aTeacherSeesTheClassAndWhoHasNotSent() {
        val one = give("One", due = 2 * day)
        clock = 2 * day; val s = classes.submit(one.id, "a", emptyList())
        val all = listOf(asha, ben, chitra)
        fun b(now: Long, grade: String = "") = ClassBoard.of(all, classes.assignments(), classes.submissions(), now, grade)
        b(3 * day).let { assertEquals(listOf(3, 2, 1, 1, 0, 1, 1), listOf(it.students, it.given, it.sent, it.waiting, it.checked, it.overdue, it.pending)); assertEquals(listOf(ben), it.assignments.single().missing); assertEquals(1, it.assignments.single().overdue) }
        assertEquals("not overdue before the day", 0, b(day).overdue)
        classes.review(s.id, "", 2); assertEquals(1, b(3 * day).checked)
        assertEquals(0, b(3 * day, "Grade 2").given)
    }

    @Test fun everybodyGetsTheirOwnNewsOnce() {
        val one = give("One", due = 3 * day)
        val people = listOf(asha, ben)
        assertEquals(listOf("📚 New assignment: “One”."), Notices.forStudent(board(asha, day), day).map { it.text })
        assertTrue(Notices.forStudent(board(asha, 2 * day + 1), 2 * day + 1).first().text.endsWith("due soon."))
        clock = 2 * day; val s = classes.submit(one.id, "a", emptyList())
        clock = 2 * day + 5; classes.review(s.id, "", 1)
        assertEquals(listOf("✅ The teacher checked “One”.", "📤 Asha sent “One”.", "📚 New assignment: “One”."), Notices.forParent("Asha", board(asha, 4 * day), 4 * day).map { it.text })
        assertEquals("📤 You sent “One”.", Notices.forStudent(board(asha, 4 * day), 4 * day)[1].text)
        val t = Notices.forTeacher(people, classes.assignments(), classes.submissions(), 4 * day)
        assertEquals(listOf("⏰ Ben has not sent “One”.", "📤 Asha sent “One”."), t.map { it.text })
        val book = NoticeBook(store); val me = NoticeBook.parent("a")
        assertEquals(2, book.fresh(me, t)); book.saw(me, t); assertEquals(0, book.fresh(me, t)); assertEquals(2, book.fresh(NoticeBook.TEACHER, t))
        book.forget("a"); assertEquals(2, book.fresh(me, t)); assertTrue(store.m.keys.none { it.endsWith("_a") })
    }

    @Test fun aPageIsMadeSmallerUntilItFitsAndThenStays() {
        // A smaller page has wider lines, so it gets a little shorter as well.
        fun settle(height: Int, room: Int, smallest: Float = Fitter.SMALLEST): Float {
            val f = Fitter(smallest); var s = 1f
            repeat(12) { s = f.next((height * (0.9f + 0.1f * s)).toInt(), room, s) }
            assertEquals("it comes to rest", s, f.next((height * (0.9f + 0.1f * s)).toInt(), room, s), 0f)
            return s
        }
        assertEquals(1f, settle(500, 600), 0f)
        settle(700, 600).let { assertTrue("$it", it in .8f..0.999f && 700 * (0.9f + 0.1f * it) * it <= 601) }
        assertEquals("too long to fit: it scrolls", Fitter.SMALLEST, settle(2000, 600), 0f)
        val f = Fitter(); var s = 1f
        repeat(5) { s = f.next(800, 600, s) }; assertEquals(.75f, s, .01f)
        repeat(5) { s = f.next(500, 600, s) }; assertEquals("a shorter page is big again", 1f, s, 0f)
    }

    @Test fun shortAnswersStandNextToEachOther() {
        assertEquals(2, AnswerRows.columns(listOf("🐂", "☕", "🐕", "🐈")))
        assertEquals(3, AnswerRows.columns(listOf("e", "o", "u"))); assertEquals(3, AnswerRows.columns(listOf("✏️", "🐕", "☀️")))
        assertEquals(1, AnswerRows.columns(listOf("cat", "dog", "hen"))); assertEquals(1, AnswerRows.columns(listOf("It is a cat.", "It is a dog.")))
        assertEquals("large letters need room", 1, AnswerRows.columns(listOf("rabbit", "monkey"), 2f)); assertEquals(1, AnswerRows.columns(emptyList()))
    }
}
