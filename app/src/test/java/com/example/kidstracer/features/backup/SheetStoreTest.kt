package com.example.kidstracer.features.backup

import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import com.example.kidstracer.features.worksheet.engine.CaseMode
import com.example.kidstracer.features.worksheet.engine.Ruling
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The worksheets that a grown-up has saved by name. All names in here are invented. */
class SheetStoreTest {
    private val folder = java.nio.file.Files.createTempDirectory("sheets").toFile()
    @After fun tidy() { folder.deleteRecursively() }
    private val aside = SetAside(File(folder, "aside"))
    private val main = MemoryStore(); private val copy = MemoryStore()
    private var clock = 1000L
    /** The app starts anew, with what the two files hold. */
    private fun kept(copy: MemoryStore = this.copy) = KeptStore(main, copy, aside) { clock++ }
    private fun spec(title: String) = AssignmentSpec(title = title, input = "cat, dog ಅ {[\"", workId = "w-$title")
    private val three = listOf(spec("Week 1"), spec("Week {2"), spec("ವಾರ 3"))
    private val key = AssignmentStore.KEY
    /** The second of the three entries has lost its words. */
    private val hurt = AssignmentStore.encode(three).replace("\"title\":\"Week {2\"", "\"tit\":\"Week {2\"")
    private fun AssignmentStore.titles() = all().map { it.title }

    @Test fun worksheetsOfAnEarlierVersionOpenUnchangedAndGetASecondCopy() {
        val before = AssignmentStore.encode(three); main.m[key] = before
        assertEquals(three, AssignmentStore(kept()).all())
        assertEquals("the file stays as an older version reads it", before, main.m[key]); assertEquals(before, copy.m[key])
        assertTrue(aside.notes().isEmpty())
    }

    @Test fun oneBrokenEntryDoesNotTakeTheOthersWithIt() {
        assertEquals(listOf(three[0], three[2]), AssignmentStore.decode(hurt))
        // No second copy yet, as on the day of the update.
        main.m[key] = hurt
        val sheets = AssignmentStore(kept())
        assertEquals(listOf("Week 1", "ವಾರ 3"), sheets.titles())
        sheets.save(spec("Week 4")); assertEquals(listOf("Week 1", "ವಾರ 3", "Week 4"), sheets.titles())
        sheets.delete("week 1"); assertEquals(listOf("ವಾರ 3", "Week 4"), AssignmentStore(kept()).titles())
        val note = aside.notes().single()
        assertEquals(hurt, note.file.readText()); assertEquals(Repair.PART, note.repair)
        assertTrue(RepairWords.of(note), RepairWords.of(note).startsWith("The list of worksheets saved by name was damaged. What could still be read was kept."))
    }

    @Test fun aListCutAnywhereComesBackWholeFromTheSecondCopy() {
        AssignmentStore(kept()).run { three.forEach(::save) }
        val whole = main.m[key] as String
        for (cut in 1 until whole.length) {
            main.m[key] = whole.take(cut)
            assertEquals("cut at $cut", three, AssignmentStore(kept()).all()); assertEquals(whole, main.m[key])
        }
        main.m[key] = hurt; assertEquals(three, AssignmentStore(kept()).all())
        main.m.clear(); assertEquals("the whole file is lost", three, AssignmentStore(kept()).all())
    }

    @Test fun aDeletedWorksheetStaysDeleted() {
        val sheets = AssignmentStore(kept()); three.forEach(sheets::save)
        three.forEach { sheets.delete(it.title) }
        assertEquals(emptyList<String>(), AssignmentStore(kept()).titles())
        main.m[key] = "[{"; assertEquals(emptyList<String>(), AssignmentStore(kept()).titles())
    }

    /** The second copy is written first. As long as the original can be read, it decides what the app shows. */
    @Test fun aSaveThatStopsBeforeTheOriginalShowsTheOldListAndKeepsTheNewOneInTheSecondCopy() {
        val sheets = AssignmentStore(kept()); sheets.save(three[0])
        main.stop = true; assertTrue(runCatching { sheets.save(three[1]) }.isFailure); main.stop = false
        assertEquals(three.take(1), AssignmentStore.decode(main.m[key] as String)); assertEquals(three.take(2), AssignmentStore.decode(copy.m[key] as String))
        assertEquals("after a new start", three.take(1), AssignmentStore(kept()).all())
        // Only when the original is damaged does the second copy take its place, and then the unfinished save is there after all.
        main.m[key] = (main.m[key] as String).dropLast(3)
        assertEquals(three.take(2), AssignmentStore(kept()).all())
    }

    @Test fun theVeryFirstSaveSurvivesWhenItStopsBeforeTheOriginal() {
        val sheets = AssignmentStore(kept())
        main.stop = true; assertTrue(runCatching { sheets.save(three[0]) }.isFailure); main.stop = false
        assertNull(main.m[key])
        assertEquals("the original has no list yet, so the second copy fills it", three.take(1), AssignmentStore(kept()).all())
    }

    @Test fun aSaveThatStopsBeforeTheSecondCopyLeavesTheOldListInBoth() {
        val sheets = AssignmentStore(kept()); sheets.save(three[0])
        copy.stop = true; assertTrue(runCatching { sheets.save(three[1]) }.isFailure); copy.stop = false
        assertEquals(main.m[key], copy.m[key]); assertEquals(three.take(1), AssignmentStore(kept()).all())
    }

    /** The text is typed out here, so that a later change to the way of writing cannot hide a change to the way of reading. */
    @Test fun theTextOfInstalledVersionsStaysReadable() {
        val old = """[{"title":"Week 3 spellings","input":"cat, dog","case":"LOWER","ruling":"FOUR_LINE","trace":1,"blank":2,"repeats":4,"cue":false,"name":false},""" +
            """{"title":"ಸ್ವರ","input":"ಅ ಆ","case":"AS_TYPED","ruling":"FOUR_LINE","trace":2,"blank":1,"repeats":3,"cue":true,"name":true,"dots":true,"work":"w7"}]"""
        main.m[key] = old
        val expected = listOf(
            AssignmentSpec("Week 3 spellings", "cat, dog", caseMode = CaseMode.LOWER, ruling = Ruling.FOUR_LINE, traceRows = 1, blankRows = 2, repeats = 4, showWordCue = false, showNameLine = false),
            AssignmentSpec("ಸ್ವರ", "ಅ ಆ", caseMode = CaseMode.AS_TYPED, ruling = Ruling.FOUR_LINE, traceRows = 2, blankRows = 1, repeats = 3, showWordCue = true, showNameLine = true, dotted = true, workId = "w7"),
        )
        repeat(2) { assertEquals(expected, AssignmentStore(kept()).all()) }
        assertEquals("not rewritten", old, main.m[key]); assertTrue(aside.notes().isEmpty())
    }

    @Test fun aRestoreAddsToWhatCanStillBeRead() {
        val children = mapOf<String, Any>(ProgressRepository.K_STUDENTS to ProgressRepository.encodeStudents(listOf(Student("aaaaaaaa", "Asha"))))
        val backup = BackupContent(1L, children, AssignmentStore.encode(listOf(spec("week 1"), spec("Week 9"))))
        main.m[key] = hurt; val store = kept()
        val plan = Restore.plan(children, store.getString(key), backup)!!
        assertTrue(store.change(mapOf(key to plan.sheets), wait = true))
        assertEquals(listOf("Week 1", "ವಾರ 3", "Week 9"), AssignmentStore(kept()).titles())
        // A backup that already has a broken entry in it gives the others.
        assertEquals(listOf("Week 1", "ವಾರ 3"), AssignmentStore.decode(Restore.plan(children, null, backup.copy(sheets = hurt))!!.sheets).map { it.title })
    }

    @Test fun aGrownUpReadsWhatCouldNotBeSaved() {
        assertEquals("Restored: Asha.", Restore.done("Asha", 0, true))
        val said = Restore.done("Asha and Ravi", 2, false)
        assertTrue(said, said.startsWith("Restored: Asha and Ravi. 2 photos could not be saved. The worksheets saved by name could not be added."))
    }

    @Test fun theNameOfARemovedChildGoesFromTheTextPutAside() {
        main.m[key] = AssignmentStore.encode(listOf(spec("Asha's words"))).dropLast(3)
        assertNull(kept().getString(key)); assertEquals(1, aside.notes().size)
        kept().forgetSetAside(listOf("Asha")); assertFalse(aside.notes().any())
    }
}
