package com.example.kidstracer.features

import com.example.kidstracer.features.accounts.Analytics
import com.example.kidstracer.features.accounts.CharResult
import com.example.kidstracer.features.accounts.RevealMode
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.accounts.ItemResult
import com.example.kidstracer.features.accounts.PaperPick
import com.example.kidstracer.features.accounts.Papers
import com.example.kidstracer.features.accounts.ReviewStatus
import com.example.kidstracer.features.accounts.Role
import com.example.kidstracer.features.feedback.AttemptRecorder
import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.feedback.TraceAttempt
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.sketch.Sketch
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.TracePosition
import com.example.kidstracer.features.worksheet.engine.StrokeProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private class AStore : KeyValueStore {
    val m = mutableMapOf<String, Any>()
    override fun getString(key: String) = m[key] as? String
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = m[key] as? Int ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = m[key] as? Long ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class AccountsFeedbackTest {
    private val library: StrokeLibrary by lazy {
        val f = listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json")
            .map(::File).first { it.exists() }
        StrokeLibrary.parse(f.readText())
    }
    private fun glyph(c: Char): Glyph = library.glyph(c)!!
    private fun guideDrags(g: Glyph, dx: Float = 0f, reverse: Boolean = false, splitInto: Int = 1): List<List<Pt>> =
        g.strokes.flatMap { st ->
            val pts = StrokePath.resample(st.polyline, 2f).map { Pt(it.x + dx, it.y) }.let { if (reverse) it.reversed() else it }
            val n = pts.size / splitInto
            (0 until splitInto).map { i -> pts.subList(i * n, if (i == splitInto - 1) pts.size else (i + 1) * n) }
        }
    private fun attempt(g: Glyph, drags: List<List<Pt>>, ok: Boolean = true) = TraceAttempt(g.ch, drags, ok, 3000)

    // ---- analyzer ----

    @Test fun perfectTraceGetsThreeStars() {
        val g = glyph('A'); val f = StrokeAnalyzer.analyze(g, attempt(g, guideDrags(g)))
        assertEquals(3, f.stars); assertTrue(f.score >= 90); assertEquals(listOf("Lovely tracing!"), f.tips)
    }

    @Test fun offTheLineTraceIsFlagged() {
        val g = glyph('L'); val f = StrokeAnalyzer.analyze(g, attempt(g, guideDrags(g, dx = 25f)))
        assertTrue(f.score < 70); assertTrue(f.tips.any { it.contains("closer") })
    }

    @Test fun skippedLetterScoresZeroWithTip() {
        val g = glyph('B'); val f = StrokeAnalyzer.analyze(g, attempt(g, emptyList(), ok = false))
        assertEquals(0, f.score); assertEquals(0, f.stars); assertFalse(f.completed)
    }

    @Test fun wrongDirectionIsDetected() {
        val g = glyph('L'); val f = StrokeAnalyzer.analyze(g, attempt(g, guideDrags(g, reverse = true)))
        assertTrue(f.wrongDirection > 0); assertTrue(f.tips.any { it.contains("red dot") })
    }

    @Test fun liftingTooOftenIsDetected() {
        val g = glyph('O'); val f = StrokeAnalyzer.analyze(g, attempt(g, guideDrags(g, splitInto = 4)))
        assertTrue(f.drags > f.expectedStrokes); assertTrue(f.tips.any { it.contains("without lifting") })
    }

    @Test fun incompleteCoverageIsDetected() {
        val g = glyph('L'); val d = guideDrags(g).map { it.take(it.size / 3) }
        val f = StrokeAnalyzer.analyze(g, attempt(g, d)); assertTrue(f.coveragePct < 70); assertTrue(f.stars < 3); assertTrue(f.score < 80); assertTrue(f.tips.any { it.contains("end of each stroke") })
    }

    @Test fun combineSortsWeakestFirst() {
        val a = glyph('A'); val l = glyph('L')
        val good = StrokeAnalyzer.analyze(a, attempt(a, guideDrags(a)))
        val bad = StrokeAnalyzer.analyze(l, attempt(l, guideDrags(l, dx = 25f)))
        val (avg, tips) = StrokeAnalyzer.combine(listOf(good, bad))
        assertEquals(Math.round((good.score + bad.score) / 2f), avg); assertTrue(tips.first().contains("closer"))
    }

    @Test fun recorderKeepsDragsAndUndoDropsLast() {
        var t = 1000L; val r = AttemptRecorder { t }
        r.begin(); r.add(0f, 0f); r.add(5f, 5f); r.end()
        t += 500; r.begin(); r.add(1f, 1f); r.add(9f, 9f); r.end()
        assertEquals(2, r.drags().size); assertEquals(500L, r.elapsedMs())
        r.discardLast(); assertEquals(1, r.drags().size)
        r.begin(); r.add(1f, 1f); r.end(); assertEquals(1, r.drags().size) // a tap is ignored
        r.clear(); assertEquals(0, r.drags().size)
    }

    // ---- undo on the guided tracer ----

    @Test fun undoStepsBackOneStrokeAndCanBeRetraced() {
        val g = glyph('A'); val p = StrokeProgress(g)
        fun trace(i: Int) { p.beginDrag(); StrokePath.resample(g.strokes[i].polyline, 2f).forEach { p.drag(it.x, it.y) } }
        trace(0); assertEquals(1, p.strokeIndex)
        assertTrue(p.undo()); assertEquals(0, p.strokeIndex)
        for (i in g.strokes.indices) trace(i)
        assertTrue(p.isComplete); assertTrue(p.undo()); assertFalse(p.isComplete)
        val fresh = StrokeProgress(g); assertFalse(fresh.undo())
    }

    @Test fun undoClearsAPartiallyTracedStrokeFirst() {
        val g = glyph('A'); val p = StrokeProgress(g)
        val pts = StrokePath.resample(g.strokes[0].polyline, 2f)
        p.beginDrag(); pts.take(pts.size / 3).forEach { p.drag(it.x, it.y) }
        assertTrue(p.currentFraction > 0f); assertTrue(p.undo()); assertEquals(0f, p.currentFraction, 0f); assertEquals(0, p.strokeIndex)
    }

    // ---- sketch ----

    @Test fun sketchUndoAndEraser() {
        val s = Sketch()
        s.beginStroke(0f, 0f, 0xFF000000, 4f); s.extend(10f, 0f); s.extend(20f, 0f); s.endStroke()
        s.beginStroke(0f, 50f, 0xFF000000, 4f); s.extend(20f, 50f); s.endStroke()
        assertEquals(2, s.strokes.size)
        s.beginErase(); assertTrue(s.erase(10f, 2f, 3f)); assertFalse(s.erase(200f, 200f, 3f)); assertEquals(1, s.strokes.size)
        assertTrue(s.undo()); assertEquals(2, s.strokes.size)       // eraser drag is one step
        assertTrue(s.undo()); assertEquals(1, s.strokes.size)
        s.clear(); assertEquals(0, s.strokes.size); assertTrue(s.undo()); assertEquals(1, s.strokes.size)
    }

    @Test fun sketchTapMakesNoMarkAndUndoLimitHolds() {
        val s = Sketch(maxUndo = 3)
        s.beginStroke(1f, 1f, 0, 4f); s.endStroke(); assertTrue(s.strokes.isEmpty()); assertFalse(s.canUndo)
        repeat(6) { s.beginStroke(0f, it * 10f, 0, 4f); s.extend(5f, it * 10f); s.endStroke() }
        var n = 0; while (s.undo()) n++; assertEquals(3, n)
    }

    // ---- accounts ----

    private fun item(score: Int) = ItemResult("A", listOf(CharResult('A', true, score, 80, 90, listOf("Lovely tracing!"),
        listOf(listOf(Pt(1.04f, 2f), Pt(50f, 60.3f))))))

    @Test fun rolesCoverAllSixAndOnlyThreeWorkOnThePhone() {
        assertEquals(6, Role.values().size); assertEquals(3, Role.values().count { it.onThisPhone })
        assertFalse(Role.STUDENT.isAdult); assertTrue(Role.TEACHER.isAdult)
    }

    @Test fun assignToGradeOrSelectedStudents() {
        var t = 100L; var n = 0
        val c = ClassRepository(AStore(), { t++ }, { "id${n++}" })
        val spec = AssignmentSpec(title = "Vowels", input = "A E I O U")
        val anu = Student("s1", "Anu", "Grade 1"); val ravi = Student("s2", "Ravi", "Grade 2"); val mia = Student("s3", "Mia", "")
        assertNull(c.assign(spec, "", emptyList(), ""))                       // nobody chosen
        assertNull(c.assign(spec.copy(input = " "), "Grade 1", emptyList(), "")) // nothing to trace
        val g1 = c.assign(spec, "grade 1", emptyList(), "Neat please")!!
        val mine = c.assign(spec.copy(title = "Extra"), "", listOf("s3"), "")!!
        assertTrue(g1.appliesTo(anu)); assertFalse(g1.appliesTo(ravi)); assertFalse(g1.appliesTo(mia))
        assertTrue(mine.appliesTo(mia)); assertFalse(mine.appliesTo(anu))
        assertEquals(listOf(g1.id), c.forStudent(anu).map { it.id })
        assertEquals("grade 1", g1.targetLabel(listOf(anu))); assertEquals("Mia", mine.targetLabel(listOf(anu, mia)))
        assertEquals(spec.input, g1.spec.input); assertEquals("Neat please", g1.note)
    }

    @Test fun submitReviewAndStatusFlow() {
        var t = 100L; var n = 0
        val st = AStore(); val c = ClassRepository(st, { t++ }, { "id${n++}" })
        val a = c.assign(AssignmentSpec(title = "T", input = "A"), "Grade 1", emptyList(), "")!!
        assertEquals(ReviewStatus.NOT_STARTED, c.status(a.id, "s1"))
        val sub = c.submit(a.id, "s1", listOf(item(70), item(90)))
        assertEquals(80, sub.score); assertEquals(ReviewStatus.SUBMITTED, c.status(a.id, "s1")); assertEquals(1, c.pendingReviews().size)
        c.review(sub.id, "Good work", 3)
        assertEquals(ReviewStatus.REVIEWED, c.status(a.id, "s1")); assertTrue(c.pendingReviews().isEmpty())
        val back = ClassRepository(st).submissions().single()                // survives a restart
        assertEquals("Good work", back.comment); assertEquals(3, back.teacherStars)
        val ch = back.items[0].chars[0]; assertEquals(1.0f, ch.strokes[0][0].x, 0.01f); assertEquals(60.3f, ch.strokes[0][1].y, 0.01f)
        assertEquals(listOf("Lovely tracing!"), ch.tips)
        c.submit(a.id, "s1", listOf(item(95)))                                // resubmitting reopens review
        assertEquals(ReviewStatus.SUBMITTED, c.status(a.id, "s1"))
    }

    @Test fun submissionTipsComeFromWeakestLettersAndDefaultToPraise() {
        fun ch(score: Int, tip: String) = CharResult('A', true, score, 80, 80, listOf(tip), emptyList())
        val sub = com.example.kidstracer.features.accounts.Submission("i", "a", "s", 1L,
            listOf(ItemResult("AB", listOf(ch(90, "Lovely tracing!"), ch(40, "Try to stay closer to the grey letter.")))))
        assertEquals(listOf("Try to stay closer to the grey letter."), sub.tips())
        val good = sub.copy(items = listOf(ItemResult("A", listOf(ch(95, "Lovely tracing!")))))
        assertEquals(listOf("Lovely tracing!"), good.tips())
    }

    @Test fun deletingAssignmentOrStudentRemovesTheirWork() {
        var n = 0; val c = ClassRepository(AStore(), { 1L }, { "id${n++}" })
        val a = c.assign(AssignmentSpec(title = "T", input = "A"), "G", listOf("s1"), "")!!
        c.submit(a.id, "s1", listOf(item(50))); c.submit(a.id, "s2", listOf(item(60)))
        c.removeStudent("s1"); assertEquals(listOf("s2"), c.submissions().map { it.studentId }); assertEquals(emptyList<String>(), c.assignments()[0].studentIds)
        c.deleteAssignment(a.id); assertTrue(c.assignments().isEmpty()); assertTrue(c.submissions().isEmpty())
    }

    @Test fun thinKeepsEndpointsAndCapsPoints() {
        val s = (0..200).map { Pt(it.toFloat(), it * 0.5f) }
        val t = ClassRepository.thin(listOf(s), 40)[0]
        assertTrue(t.size <= 41); assertEquals(0f, t.first().x, 0f); assertEquals(200f, t.last().x, 0f)
    }

    @Test fun gradeIsStoredOnStudents() {
        val r = ProgressRepository(AStore(), { 1L }, { "sid" })
        val s = r.current(); r.setGrade(s.id, "  Grade 3  ")
        assertEquals("Grade 3", r.current().grade); assertNotNull(r.students().first())
    }

    @Test fun corruptStoredDataIsIgnored() {
        val st = AStore(); st.putString("class_submissions_v1", "oops"); st.putString("class_assignments_v1", "[{\"id\":1}]")
        val c = ClassRepository(st); assertTrue(c.submissions().isEmpty()); assertTrue(c.assignments().isEmpty())
    }
}

class ProfileAndLifecycleTest {
    private fun repo() = ProgressRepository(AStore(), { 1L }, run { var n = 0; { "id${n++}" } })
    private fun char(ch: Char, score: Int, tip: String = "Try to stay closer to the grey letter.") =
        CharResult(ch, true, score, 50, 80, listOf(tip), emptyList())

    @Test fun profileCreateEditAndValidation() {
        val r = repo()
        val ok = r.saveProfile(null, "  Anu  ", " Grade 1 ", "Sunrise School", "anu.parent@example.com")
        assertNull(ok.error); val s = ok.student!!
        assertEquals("Grade 1", s.grade); assertEquals("Sunrise School", s.school); assertEquals("anu.parent@example.com", s.email)
        assertEquals("Please enter a name.", r.saveProfile(null, " ", "", "", "").error)
        assertTrue(r.saveProfile(null, "anu", "", "", "").error!!.contains("already exists"))
        assertTrue(r.saveProfile(null, "Ravi", "", "", "not-an-email").error!!.contains("email"))
        assertNull(r.saveProfile(null, "Ravi", "", "", "").error)                         // email is optional
        val edited = r.saveProfile(s.id, "Anu K", "Grade 2", "", "anu@mail.in")
        assertEquals("Grade 2", edited.student!!.grade); assertEquals("", edited.student!!.school)
        assertEquals("Anu K", r.students().first { it.id == s.id }.name)
        assertNull(r.saveProfile(s.id, "Ravi", "", "", "").student)                       // name taken by someone else
        assertEquals(s.id.length > 0, true)
    }

    @Test fun oldStudentsWithoutNewFieldsStillLoad() {
        val st = AStore(); st.putString("students_v1", "[{\"id\":\"a\",\"name\":\"Old\",\"g\":\"G1\"}]")
        val s = ProgressRepository(st).students().single()
        assertEquals("", s.school); assertEquals("", s.email); assertEquals("G1", s.grade)
    }

    @Test fun dueDateRevealAndTeacherScoreRoundTrip() {
        var n = 0; val st = AStore(); val c = ClassRepository(st, { 1000L }, { "id${n++}" })
        val a = c.assign(AssignmentSpec(title = "T", input = "A"), "G1", emptyList(), "", dueMs = 5000L, reveal = RevealMode.AFTER_REVIEW)!!
        val back = ClassRepository(st).assignments().single()
        assertEquals(5000L, back.dueMs); assertEquals(RevealMode.AFTER_REVIEW, back.reveal)
        val sub = c.submit(a.id, "s1", listOf(ItemResult("A", listOf(char('A', 60)))))
        assertFalse(sub.visibleToStudent(back)); assertFalse(sub.isLate(back))
        c.review(sub.id, "ok", 2, score = 85)
        val rev = ClassRepository(st).submissions().single()
        assertTrue(rev.visibleToStudent(back)); assertEquals(85, rev.finalScore); assertEquals(60, rev.score)
        c.review(sub.id, "ok", 2)                                                         // keep the automatic score
        assertEquals(60, ClassRepository(st).submissions().single().finalScore)
        assertTrue(rev.copy(submittedMs = 9000L).isLate(back))
        assertTrue(rev.isLate(back.copy(dueMs = 500L)))
    }

    @Test fun insightsFindWeakLettersTrendAndPending() {
        var n = 0; val c = ClassRepository(AStore(), { 100L + n }, { "id${n++}" })
        val anu = Student("s1", "Anu", "G1"); val ravi = Student("s2", "Ravi", "G1")
        val a1 = c.assign(AssignmentSpec(title = "One", input = "AB"), "G1", emptyList(), "")!!
        val a2 = c.assign(AssignmentSpec(title = "Two", input = "AB"), "G1", emptyList(), "")!!
        c.submit(a1.id, "s1", listOf(ItemResult("AB", listOf(char('A', 90, "Lovely tracing!"), char('B', 40)))))
        val s2 = c.submit(a2.id, "s1", listOf(ItemResult("AB", listOf(char('A', 95, "Lovely tracing!"), char('B', 50)))))
        c.review(s2.id, "", 3, score = 100)
        val ins = Analytics.forStudent(anu, c.assignments(), c.submissions())
        assertEquals(2, ins.assigned); assertEquals(2, ins.submitted); assertEquals(1, ins.waitingForReview)
        assertEquals(Math.round((65 + 100) / 2f), ins.avgScore); assertEquals(100, ins.latestScore); assertEquals(35, ins.trend)
        assertEquals('B', ins.weakLetters.single().ch); assertEquals(45, ins.weakLetters.single().avgScore)
        assertEquals(listOf("Try to stay closer to the grey letter."), ins.topTips)
        val rows = Analytics.classRows(listOf(anu, ravi), c.assignments(), c.submissions(), "g1")
        assertEquals("Anu", rows.first().first.name); assertEquals(-1, rows.last().second.avgScore)   // nothing submitted sorts last
        assertTrue(Analytics.classRows(listOf(anu, ravi), c.assignments(), c.submissions(), "G9").isEmpty())
    }

    @Test fun aWorksheetPageIsHandedInAsWrittenAndHasNoMarkUntilTheTeacherGivesOne() {
        var n = 0; val st = AStore(); val c = ClassRepository(st, { 1L }, { "id${n++}" })
        val a = c.assign(AssignmentSpec(title = "T", input = "A", dotted = true), "G1", emptyList(), "")!!
        assertTrue(ClassRepository(st).assignments().single().spec.dotted)
        val line = SketchStroke(listOf(Pt(1f, 2f), Pt(30f, 40f)), 0xFF1565C0L, 2.4f)
        val sub = c.submit(a.id, "s1", emptyList(), listOf(listOf(line), emptyList()))
        val back = ClassRepository(st).submissions().single()
        assertEquals(2, back.paper.size); assertEquals(line.color, back.paper[0].single().color); assertEquals(30f, back.paper[0][0].points[1].x, .06f)
        assertFalse(back.marked)
        val anu = Student("s1", "Anu", "G1")
        assertEquals(-1, Analytics.forStudent(anu, c.assignments(), c.submissions()).avgScore)
        c.review(sub.id, "Neat", 3, score = 80)
        assertTrue(c.submissions().single().marked); assertEquals(80, c.submissions().single().finalScore)
        assertEquals(80, Analytics.forStudent(anu, c.assignments(), c.submissions()).avgScore)
        assertTrue(c.submit(a.id, "s1", listOf(ItemResult("A", listOf(char('A', 60))))).marked)
    }

    @Test fun handingInAndCheckingBothKeepTheirTime() {
        var t = 1000L; var n = 0; val st = AStore(); val c = ClassRepository(st, { t }, { "id${n++}" })
        val a = c.assign(AssignmentSpec(title = "T", input = "A"), "G1", emptyList(), "")!!
        t = 2000L; val sub = c.submit(a.id, "s1", listOf(ItemResult("A", listOf(char('A', 60)))))
        assertEquals(0L, ClassRepository(st).submissions().single().reviewedMs)
        t = 3000L; c.review(sub.id, "Good", 2)
        val back = ClassRepository(st).submissions().single(); assertEquals(2000L, back.submittedMs); assertEquals(3000L, back.reviewedMs)
        // Work that was checked by an older version has no time of checking, and still loads.
        assertEquals(0L, ClassRepository.decodeSubmissions(ClassRepository.encodeSubmissions(listOf(back)).replace("\"rt\":3000,", "").replace(",\"rt\":3000", "")).single().reviewedMs)
    }

    @Test fun lettersTracedBeforeStoppingAreKept() {
        val w = SavedWork(AStore()); val spec = AssignmentSpec(title = "T", input = "cat sun")
        val done = mapOf("0:0" to char('c', 70), "0:1" to char('a', 80))
        w.savePosition("kid", spec, TracePosition(0, 1, 2), ClassRepository.encodeResults(done))
        assertEquals(done, ClassRepository.decodeResults(w.loadDone("kid", spec)))
        // Two assignments may look the same. Each one keeps its own work, and so does the sheet by itself.
        for (id in listOf("a1", "a2")) { assertEquals("", w.loadDone("kid", spec.copy(workId = id))); w.savePosition("kid", spec.copy(workId = id), TracePosition(1, 1, 0), id) }
        assertEquals("a1", w.loadDone("kid", spec.copy(workId = "a1"))); assertEquals("a2", w.loadDone("kid", spec.copy(workId = "a2")))
        assertEquals(setOf("", "a1", "a2"), w.list("kid").map { it.spec.workId }.toSet())
        assertEquals("", w.loadDone("other", spec)); assertTrue(ClassRepository.decodeResults("").isEmpty())
    }

    @Test fun codesForCursiveAreNeverShown() {
        assertEquals("cat sun", AssignmentSpec(title = "", input = "#cursive-words:cat+sun").readable)
        assertEquals("Cat", AssignmentSpec(title = "", input = "#cursive:Cat").readable)
        assertEquals("cursive caps", AssignmentSpec(title = "", input = "#cursive-caps").readable)
        assertEquals("cat dog", AssignmentSpec(title = "", input = "cat dog").readable)
    }

    @Test fun aFullPhoneKeepsTheNewestAndNeverLosesUncheckedWork() {
        var t = 0L; var n = 0; val c = ClassRepository(AStore(), { ++t }, { "id${n++}" })
        repeat(ClassRepository.MAX_ASSIGNMENTS + 3) { c.assign(AssignmentSpec(title = "T$it", input = "A"), "G1", emptyList(), "") }
        assertEquals("T${ClassRepository.MAX_ASSIGNMENTS + 2}", c.assignments().first().spec.title); assertEquals("T3", c.assignments().last().spec.title)
        val a = c.assignments()[0].id; val waiting = c.submit(a, "s1", emptyList()); val checked = c.submit(a, "s1", emptyList()); c.review(checked.id, "", 2)
        repeat(ClassRepository.MAX_SUBMISSIONS - 1) { c.submit(a, "s2", emptyList()) }
        assertEquals(ClassRepository.MAX_SUBMISSIONS, c.submissions().size); assertTrue(c.submissions().any { it.id == waiting.id }); assertTrue(c.submissions().none { it.id == checked.id })
        c.submit(a, "s2", emptyList()); assertEquals("an older try makes room", ClassRepository.MAX_SUBMISSIONS, c.submissions().size); assertTrue(c.submissions().any { it.id == waiting.id })
        repeat(ClassRepository.MAX_SUBMISSIONS + 5) { c.submit(a, "child$it", emptyList()) }
        assertEquals("the newest try of every child waits", ClassRepository.MAX_SUBMISSIONS + 7, c.submissions().size); assertTrue(c.submissions().any { it.id == waiting.id })
    }

    @Test fun oneBrokenEntryDoesNotTakeTheOthersWithIt() {
        val st = AStore(); val w = SavedWork(st); val good = AssignmentSpec(title = "T", input = "cat"); val bad = AssignmentSpec(title = "T", input = "sun")
        w.savePosition("kid", good, TracePosition(0, 1, 2)); w.savePosition("kid", bad, TracePosition(0, 0, 1))
        st.putString("saved_work_v1_kid", st.getString("saved_work_v1_kid")!!.replace("\"pos\":[0,0,1]", "\"pos\":\"?\""))
        assertEquals(TracePosition(0, 1, 2), w.loadPosition("kid", good)); assertEquals(null, w.loadPosition("kid", bad))
    }

    @Test fun aTeacherTakesOutTheFirstTryOfEachChild() {
        var t = 0L; var n = 0
        val c = ClassRepository(AStore(), { ++t }, { "s${++n}" })
        val a = c.assign(AssignmentSpec(input = "A"), "Grade 1", emptyList(), "")!!; val b = c.assign(AssignmentSpec(input = "B"), "Grade 1", emptyList(), "")!!
        val first = c.submit(a.id, "x", emptyList()); c.submit(b.id, "x", emptyList()); val second = c.submit(a.id, "x", emptyList()); c.submit(a.id, "y", emptyList())
        fun ids(p: PaperPick, who: String) = p.of(c.submissions(), a.id, who).map { it.id }
        assertEquals(listOf(first.id), ids(PaperPick.FIRST, "x")); assertEquals(listOf(second.id), ids(PaperPick.LATEST, "x"))
        assertEquals(listOf(first.id, second.id), ids(PaperPick.ALL, "x")); assertEquals(emptyList<String>(), ids(PaperPick.FIRST, "z")); assertEquals(emptyList<String>(), ids(PaperPick.EMPTY, "x"))
        assertEquals("Cursive words - Asha R.pdf", Papers.fileName("Cursive  words/", "Asha: R")); assertEquals("Worksheet.pdf", Papers.fileName("?", ""))
        assertEquals("ಕನ್ನಡ.pdf", Papers.fileName("ಕನ್ನಡ", "")); assertTrue(Papers.mail("Cat", Student("x", "Asha"), PaperPick.FIRST).contains("Asha"))
    }

    @Test fun oldCopiesGoAndNewOnesStay() {
        val dir = java.nio.file.Files.createTempDirectory("papers").toFile(); val day = 24 * 60 * 60 * 1000L; val now = 1_800_000_000_000L
        fun copy(name: String, age: Long) = java.io.File(dir, name).also { it.mkdirs(); java.io.File(it, "a.pdf").writeText("x"); it.setLastModified(now - age) }
        copy("older", day + 1000); copy("a day", day); copy("new", 1000); copy("clock put back", -day)
        Papers.clear(dir, now, day); assertEquals(setOf("a day", "new", "clock put back"), dir.list()!!.toSet()); assertTrue(java.io.File(dir, "new/a.pdf").exists())
        Papers.clear(dir, now, -1); assertEquals(0, dir.list()!!.size); dir.delete(); Papers.clear(dir, now, day)
    }
}
