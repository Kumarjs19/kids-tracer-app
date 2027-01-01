package com.example.kidstracer.features.backup

import com.example.kidstracer.features.accounts.ChildData
import com.example.kidstracer.features.accounts.Removal
import com.example.kidstracer.features.accounts.Removals
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.learning.CraftPhotos
import com.example.kidstracer.features.learning.LessonOutcome
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.WritingBook
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A file in memory. [stop] ends the app at the next write, as when the battery runs out. */
internal class MemoryStore(val m: MutableMap<String, Any> = linkedMapOf()) : WholeStore {
    var stop = false
    var file: String? = null
    private fun write(f: () -> Unit) { check(!stop) { "the app stopped" }; f() }
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) = write { m[key] = value }
    override fun getInt(key: String, default: Int) = m[key] as Int? ?: default
    override fun putInt(key: String, value: Int) = write { m[key] = value }
    override fun getLong(key: String, default: Long) = m[key] as Long? ?: default
    override fun putLong(key: String, value: Long) = write { m[key] = value }
    override fun remove(key: String) = write { m.remove(key) }
    override fun all() = m.toMap()
    override fun change(changes: Map<String, Any?>, wait: Boolean): Boolean { write { changes.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v } }; return true }
    override fun raw() = file
}

/** All children in here are invented. */
class KeptStoreTest {
    private val folder = java.nio.file.Files.createTempDirectory("kept").toFile()
    @After fun tidy() { folder.deleteRecursively() }
    private val removals = Removals(java.io.File(folder, "removing"))
    private val aside = SetAside(java.io.File(folder, "aside"))
    private val main = MemoryStore(); private val copy = MemoryStore()
    private var clock = 1000L
    /** The app starts anew, with what the two files hold. */
    private fun start(copy: MemoryStore = this.copy) = KeptStore(main, copy, aside) { clock++ }
    private val spec = AssignmentSpec(title = "A-Z", input = "A-Z")

    /** Two children with some of everything, saved as the app saves it. */
    private fun fill(store: com.example.kidstracer.features.mathteacher.data.KeyValueStore): List<String> {
        val repo = ProgressRepository(store)
        val a = repo.saveProfile(repo.current().id, "Asha", "Grade 1", "", "").student!!.id
        val b = repo.saveProfile(null, "Ravi {\"x\": [", "Grade 2", "", "").student!!.id
        for (id in listOf(a, b)) {
            repeat(3) { repo.record(Activity.LESSON, "letter:A", 2, 3, id) }
            MasteryTracker(store).apply(id, LessonOutcome("letter:A", listOf(true, true, false), 1, true))
            SavedWork(store).savePaper(id, spec, listOf(listOf(SketchStroke(listOf(Pt(1f, 2f), Pt(3f, 4f)), 1L, 2f))))
            SavedWork(store).list(id) // waits until the page is written
            WritingBook(store).add(id, 'a', 90, 0)
        }
        val set = ClassRepository(store).assign(spec, "", listOf(a, b), "well done")!!
        ClassRepository(store).submit(set.id, a, emptyList()); ClassRepository(store).submit(set.id, b, emptyList())
        return listOf(a, b)
    }

    @Test fun dataOfAnEarlierVersionLoadsUnchangedAndGetsASecondCopy() {
        fill(main)
        val before = main.m.toMap()
        val store = start()
        assertEquals(listOf("Asha", "Ravi {\"x\": ["), ProgressRepository(store).students().map { it.name })
        assertEquals(before, store.all()); assertEquals(before, main.m - KeptStore.MARK - KeptStore.LOG); assertEquals(main.m, copy.m)
        assertTrue("nothing to tell", aside.notes().isEmpty())
    }

    @Test fun aNewPhoneStillStartsWithOneEmptyChild() {
        assertEquals(listOf("Student 1"), ProgressRepository(start()).students().map { it.name })
        assertTrue(aside.notes().isEmpty())
    }

    @Test fun aListCutAtAnyPlaceComesBackFromTheCopyAndTheBrokenTextIsKept() {
        val fillIds = fill(start())
        for (key in listOf("students_v1", "records_v1", "class_assignments_v1", "class_submissions_v1", "saved_work_v1_${fillIds[0]}", "writing_v1_${fillIds[0]}", main.m.keys.first { it.startsWith("mastery_v1_") })) {
            val good = main.m[key] as String
            for (cut in 1 until good.length) {
                val broken = good.take(cut)
                main.m[key] = broken; aside.forgetAll()
                assertEquals("$key cut at $cut", good, start().getString(key))
                assertEquals(good, main.m[key])
                assertEquals(broken, aside.unseen().single().file.readText()); assertEquals(Repair.COPY, aside.unseen().single().repair)
            }
        }
    }

    @Test fun withoutACopyWholeEntriesAndEveryChildsWorkStay() {
        val ids = fill(main)
        val good = main.m["students_v1"] as String
        val rest = main.m.toMap()
        for (cut in 1 until good.length) {
            main.m.clear(); main.m += rest; main.m["students_v1"] = good.take(cut); aside.forgetAll()
            val children = ProgressRepository(start(MemoryStore())).students()
            assertEquals("cut at $cut", ids.toSet(), children.map { it.id }.toSet())
            assertFalse(children.any { it.name == "Student 1" })
            // A name whose entry is whole is never lost.
            if (cut > good.indexOf("},{")) assertEquals("Asha", children.first { it.id == ids[0] }.name)
            assertEquals(good.take(cut), aside.unseen().single().file.readText()); assertEquals(Repair.PART, aside.unseen().single().repair)
        }
    }

    @Test fun aChildWithoutPracticeIsFoundThroughTheAssignments() {
        val ids = fill(main); val new = ProgressRepository(main).saveProfile(null, "Meena", "Grade 1", "", "").student!!.id
        ClassRepository(main).assign(spec, "", listOf(new), "")
        ProgressRepository(main).select(ids[0]); main.m["students_v1"] = "[{"
        assertEquals((ids + new).toSet(), ProgressRepository(start(MemoryStore())).students().map { it.id }.toSet())
    }

    @Test fun oneBrokenEntryDoesNotDisappearUnnoticed() {
        val ids = fill(main)
        val rows = main.m["records_v1"] as String
        // Whole as text, but the app does not know this activity: it would skip the entry and lose it at the next save.
        val odd = rows.replaceFirst("LESSON", "FROM_A_LATER_VERSION")
        main.m["records_v1"] = odd
        val store = start(MemoryStore())
        assertEquals(5, ProgressRepository(store).records().size); assertEquals(2, ProgressRepository(store).records(ids[0]).size)
        assertEquals(odd, aside.unseen().single().file.readText())
        assertTrue("said once, not at every start", start().let { ProgressRepository(it).records(); aside.notes().size == 1 })
    }

    @Test fun aListThatIsOnlyRubbishIsPutAsideBeforeAnythingIsSaved() {
        main.m["students_v1"] = "\u0000\u0000"
        val store = start()
        val fresh = ProgressRepository(store).students().single()
        assertEquals("nothing is known about any child", "Student 1", fresh.name)
        assertEquals("\u0000\u0000", aside.unseen().single().file.readText()); assertEquals(Repair.LOST, aside.unseen().single().repair)
        assertTrue("The list of children was damaged" in RepairWords.of(aside.unseen().single()))
    }

    @Test fun aLostFileComesBackAsAWhole() {
        val first = start(); fill(first); first.putInt("rw_today_x", 3); first.putLong("parent_pin_reset_at", 5L)
        val before = main.m.toMap()
        main.m.clear(); main.file = "<map><string name=\"stud"
        val store = start()
        assertEquals(before, main.m); assertEquals(3, store.getInt("rw_today_x", 0))
        assertEquals("<map><string name=\"stud", aside.unseen().single().file.readText())
        // And the other way round: a lost copy is made again.
        copy.m.clear(); start(); assertEquals(before, copy.m)
    }

    @Test fun theAppMayStopBetweenTheTwoFiles() {
        val store = start(); val ids = fill(store); val repo = ProgressRepository(store)
        main.stop = true
        runCatching { repo.saveProfile(ids[0], "Asha K", "", "", "") }; runCatching { store.putString("new_key", "[1]") }; runCatching { MasteryTracker(store).forget(ids[1]) }
        main.stop = false
        val again = start()
        assertEquals("what reached the second copy is finished", "Asha K", ProgressRepository(again).students().first().name)
        assertEquals("[1]", again.getString("new_key"))
        assertEquals("and what was removed stays away", 0, MasteryTracker(again).all(ids[1]).size); assertEquals(1, MasteryTracker(again).all(ids[0]).size)
        assertTrue(aside.notes().isEmpty()); assertEquals(main.m, copy.m)
    }

    @Test fun aDeletedChildIsInNoCopyAndNoTextThatWasPutAside() {
        val store = start(); val (asha, ravi) = fill(store)
        main.m["records_v1"] = (main.m["records_v1"] as String).dropLast(3); start().getString("records_v1")
        assertEquals(1, aside.notes().size)
        assertEquals(Removal.DONE, ChildData(store, CraftPhotos(java.io.File(folder, "crafts")), removals).delete(asha))
        for (s in listOf(main, copy)) assertTrue(s.m.none { (k, v) -> asha in k || asha in "$v" || "Asha" in "$v" })
        assertTrue(aside.notes().isEmpty())
        assertEquals(listOf(ravi), ProgressRepository(start()).students().map { it.id })
    }

    @Test fun severalChangesAtOnceReachBothFiles() {
        val store = start()
        store.together { it.putString("a", "[1]"); it.putInt("b", 2); it.remove("c") }
        assertEquals("[1]", copy.m["a"]); assertEquals(main.m, copy.m)
    }

    @Test fun emptyingTheFileWhileTheAppRunsIsAFreshStart() {
        val store = start(); fill(store)
        main.m.clear() // as the screen tests do
        assertNull(store.getString("students_v1")); assertEquals("Student 1", ProgressRepository(store).current().name)
    }

    @Test fun aMessageThatWasReadIsNotShownAgainAndTheFolderStaysSmall() {
        repeat(SetAside.MOST + 5) { aside.keep("records_v1", "[$it", Repair.COPY, it.toLong()) }
        assertEquals(SetAside.MOST, aside.notes().size)
        aside.saw(aside.unseen().first())
        assertEquals(SetAside.MOST - 1, aside.unseen().size); assertEquals(SetAside.MOST, aside.notes().size)
    }
}
