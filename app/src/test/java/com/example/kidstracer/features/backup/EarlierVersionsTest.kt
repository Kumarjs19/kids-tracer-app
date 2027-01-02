package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ChildData
import com.example.kidstracer.features.accounts.Removals
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.RewardBook
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.TracePosition
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What earlier versions saved. The files in resources/saved were written by the code of those versions: each was checked out, compiled and
 * run with two invented children. They cover every version that changed how something is saved, from the first one with profiles on.
 */
class EarlierVersionsTest {
    private val folder = java.nio.file.Files.createTempDirectory("earlier").toFile()
    @After fun tidy() { folder.deleteRecursively() }
    private val removals = Removals(java.io.File(folder, "removing"))
    private val aside = SetAside(File(folder, "aside")); private var clock = 1L
    private val versions = listOf("f01f03d", "f1eaeeb", "4f1e649", "4abbde5", "be62eb2", "0693bae", "d671267", "12d5937")
    private val a = "aaaaaaaa"; private val b = "bbbbbbbb"

    private class Saved(val values: Map<String, Any>, val sheets: String)
    private fun saved(version: String) = JSONObject(File("src/test/resources/saved/$version.json").readText()).let { o -> Saved(o.getJSONObject("values").toMap(), o.getString("sheets")) }

    private inner class Phone { val main = FlakyStore(); val rest = FlakyStore(); val pages = FlakyStore(); val sheets = FlakyStore(); val sheets2 = FlakyStore()
        fun start(): KeptStore { listOf(main, rest, pages).forEach { it.startAgain() }; return KeptStore(main, SplitStore(rest, mapOf("class_submissions_v1" to pages, "saved_work_v1" to pages, "writing_v1" to pages)), aside) { clock++ } }
        fun startSheets(): KeptStore { listOf(sheets, sheets2).forEach { it.startAgain() }; return KeptStore(sheets, sheets2, aside) { clock++ } }
    }

    /** Everything that a parent, a teacher or a child would miss. */
    private fun check(at: String, s: KeptStore) {
        val repo = ProgressRepository(s); val desk = ClassRepository(s)
        assertEquals(at, listOf("Asha", "ರವಿ"), repo.students().map { it.name }); assertEquals(at, listOf("Grade 1", "Grade 2"), repo.students().map { it.grade }); assertEquals(at, "Test School", repo.students()[0].school)
        for (id in listOf(a, b)) {
            assertEquals(at, listOf(Activity.QUIZ to 3, Activity.TRACE to 1), repo.records(id).sortedBy { it.timestampMs }.map { it.activity to it.correct })
            val m = MasteryTracker(s).record(id, "letter:A")!!; assertEquals(at, 3, m.attempts); assertEquals(at, 2, m.correct)
            val spec = SavedWork(s).list(id).single().spec; assertEquals(at, "Week 3", spec.title)
            assertEquals(at, 3f, SavedWork(s).loadPaper(id, spec)!!.single().single().points[1].x, 0f); assertEquals(at, TracePosition(1, 0, 0), SavedWork(s).loadPosition(id, spec))
            assertTrue(at, RewardBook(s).stickers(id).isNotEmpty())
        }
        assertEquals(at, listOf("well done", ""), desk.assignments().sortedBy { it.createdMs }.map { it.note }); assertEquals(at, 2, desk.submissions().size)
        desk.submissions().first { it.studentId == a }.let { assertEquals(at, "Good", it.comment); assertEquals(at, 80, it.finalScore); assertEquals(at, 88, it.items.single().chars.single().onLinePct); assertEquals(at, 2, it.items.single().chars.single().strokes.single().size) }
    }

    @Test fun everyEarlierVersionIsReadAndKept() {
        for (v in versions) for (copies in listOf("one file", "two files", "stopped between two files")) {
            val old = saved(v); val p = Phone(); val at = "$v, $copies"; aside.forgetAll()
            p.main.change(old.values); p.sheets.change(mapOf("assignments_v1" to old.sheets))
            if (copies != "one file") {
                // As the version of 29 December wrote it: a second copy without numbers.
                val (big, small) = old.values.toList().partition { (k, _) -> k == "class_submissions_v1" || k.startsWith("saved_work_v1") || k.startsWith("writing_v1") }
                p.main.change(mapOf("kept_twice" to 1)); p.rest.change(small.toMap() + ("kept_twice" to 1)); p.pages.change(big.toMap())
                p.sheets.change(mapOf("kept_twice" to 1)); p.sheets2.change(mapOf("kept_twice" to 1, "assignments_v1" to old.sheets))
                if (copies.startsWith("stopped")) p.main.change(mapOf("mastery_v1_$b" to null))
            }
            check(at, p.start()); assertEquals(at, old.values, p.start().all()); check("$at, second start", p.start())
            assertEquals(at, listOf("Week 3", "Names"), AssignmentStore(p.startSheets()).all().map { it.title }); assertEquals(at, old.sheets, p.sheets2.getString("assignments_v1"))
            assertTrue(at, aside.notes().isEmpty())
            // And the app goes on from there.
            ProgressRepository(p.start()).record(Activity.LESSON, "letter:B", 1, 1, a); assertEquals(at, 3, ProgressRepository(p.start()).records(a).size)
            p.main.change(mapOf("students_v1" to "[{")); assertEquals("$at: the new copy is used", listOf("Asha", "ರವಿ"), ProgressRepository(p.start()).students().map { it.name })
            ChildData(p.start(), CraftPhotos(File(folder, "crafts")), removals).delete(a)
            assertEquals(at, listOf("ರವಿ"), ProgressRepository(p.start()).students().map { it.name }); assertTrue(at, p.start().all().none { (k, x) -> a in k || a in "$x" })
        }
    }

    /** The upgrade itself is stopped before and after each of its writes, or finds no room. */
    @Test fun anUpgradeCanBeStoppedAnywhere() {
        for (v in versions) for (how in listOf(Write.STOPPED, Write.STOPPED_AFTER, Write.REFUSED)) for (stop in 1..4) {
            val old = saved(v); val p = Phone(); p.main.change(old.values); var n = 0
            val files = listOf(p.main, p.rest, p.pages); files.forEach { it.fate = { if (++n == stop) how else Write.DONE } }
            runCatching { p.start() }; files.forEach { it.fate = { Write.DONE } }
            check("$v, write $stop $how", p.start()); assertEquals(old.values, p.start().all())
        }
    }

    /** The version in this pull request before the numbers: its worksheets by name already had a second copy. */
    @Test fun goingBackToTheVersionOnMainStillReadsEverything() {
        val p = Phone(); val old = saved("12d5937"); p.main.change(old.values); p.start().putInt("n", 1)
        // The older app reads the same file and does not know the three extra names in it.
        assertEquals(old.values + ("n" to 1), p.main.all().filterKeys { !it.startsWith("kept_twice") })
        // It writes without numbers. Coming back to this version, the original decides.
        p.main.change(mapOf("n" to 2, "trace_dotted" to null)); p.rest.change(mapOf("n" to 2, "trace_dotted" to null))
        assertEquals(old.values - "trace_dotted" + ("n" to 2), p.start().all())
    }
}
